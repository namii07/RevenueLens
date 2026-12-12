import json
import time
import uuid
from typing import Any, Optional

import httpx
from fastapi import HTTPException
from langchain_core.messages import AIMessage, BaseMessage, HumanMessage, SystemMessage, ToolMessage


def _schema_to_gemini(prop: dict[str, Any], defs: dict[str, Any]) -> dict[str, Any]:
    """Convert Pydantic JSON schema property into Gemini v1beta FunctionDeclaration Schema."""
    if "$ref" in prop:
        ref_name = prop["$ref"].split("/")[-1]
        return _schema_to_gemini(defs.get(ref_name, {}), defs)

    nullable = False
    if "anyOf" in prop:
        non_null = [item for item in prop["anyOf"] if item.get("type") != "null"]
        nullable = len(non_null) < len(prop["anyOf"])
        base = dict(non_null[0]) if non_null else {"type": "string"}
        if "description" in prop and "description" not in base:
            base["description"] = prop["description"]
        res = _schema_to_gemini(base, defs)
        if nullable:
            res["nullable"] = True
        return res

    type_map = {
        "string": "STRING",
        "integer": "INTEGER",
        "number": "NUMBER",
        "boolean": "BOOLEAN",
        "array": "ARRAY",
        "object": "OBJECT",
    }
    raw_type = prop.get("type", "string")
    out: dict[str, Any] = {"type": type_map.get(raw_type, "STRING")}
    if prop.get("description"):
        out["description"] = prop["description"]
    if prop.get("enum"):
        out["enum"] = prop["enum"]
    if raw_type == "array" and "items" in prop:
        out["items"] = _schema_to_gemini(prop["items"], defs)
    if raw_type == "object":
        props = prop.get("properties") or {}
        out["properties"] = {k: _schema_to_gemini(v, defs) for k, v in props.items()}
        if prop.get("required"):
            out["required"] = prop["required"]
    return out


def _tool_to_gemini_declaration(tool_obj: Any) -> dict[str, Any]:
    schema = tool_obj.args_schema.model_json_schema() if getattr(tool_obj, "args_schema", None) else {}
    defs = schema.get("$defs") or {}
    props = schema.get("properties") or {}
    gemini_props = {k: _schema_to_gemini(v, defs) for k, v in props.items()}
    required = [r for r in (schema.get("required") or []) if r in gemini_props]

    params: dict[str, Any] = {"type": "OBJECT", "properties": gemini_props}
    if required:
        params["required"] = required

    return {
        "name": tool_obj.name,
        "description": tool_obj.description or tool_obj.name,
        "parameters": params,
    }


class GeminiRestChatModel:
    """
    Lightweight Gemini REST v1beta client supporting `.invoke()` and `.bind_tools()`.
    Preserves raw `thoughtSignature` parts across multi-turn FunctionCall / FunctionResponse rounds
    required by Gemini 2.5 / 3.x models.
    """

    def __init__(
        self,
        *,
        api_key: str,
        model: str,
        temperature: float = 0.1,
        timeout: float = 45.0,
        bound_tools: Optional[list[Any]] = None,
    ):
        self.api_key = api_key
        self.model = model
        self.temperature = temperature
        self.timeout = timeout
        self.bound_tools = bound_tools or []

    def bind_tools(self, tools: list[Any]) -> "GeminiRestChatModel":
        return GeminiRestChatModel(
            api_key=self.api_key,
            model=self.model,
            temperature=self.temperature,
            timeout=self.timeout,
            bound_tools=list(tools),
        )

    def invoke(self, prompt_or_messages: Any) -> AIMessage:
        if isinstance(prompt_or_messages, str):
            messages: list[BaseMessage] = [HumanMessage(content=prompt_or_messages)]
        elif isinstance(prompt_or_messages, list):
            messages = list(prompt_or_messages)
        else:
            messages = [HumanMessage(content=str(prompt_or_messages))]

        system_parts: list[dict[str, str]] = []
        contents: list[dict[str, Any]] = []
        pending_tool_parts: list[dict[str, Any]] = []

        def flush_tool_parts() -> None:
            if pending_tool_parts:
                contents.append({"role": "user", "parts": list(pending_tool_parts)})
                pending_tool_parts.clear()

        for msg in messages:
            if isinstance(msg, SystemMessage):
                text = str(msg.content or "").strip()
                if text:
                    system_parts.append({"text": text})
                continue

            if isinstance(msg, ToolMessage):
                raw_content = msg.content
                parsed_resp: dict[str, Any]
                if isinstance(raw_content, str):
                    try:
                        decoded = json.loads(raw_content)
                        parsed_resp = decoded if isinstance(decoded, dict) else {"result": decoded}
                    except Exception:
                        parsed_resp = {"result": raw_content}
                elif isinstance(raw_content, dict):
                    parsed_resp = raw_content
                else:
                    parsed_resp = {"result": str(raw_content)}

                pending_tool_parts.append(
                    {
                        "functionResponse": {
                            "name": msg.name or "tool",
                            "response": parsed_resp,
                        }
                    }
                )
                continue

            flush_tool_parts()

            if isinstance(msg, AIMessage):
                raw_parts = (msg.additional_kwargs or {}).get("_gemini_raw_parts")
                if raw_parts:
                    contents.append({"role": "model", "parts": raw_parts})
                else:
                    contents.append({"role": "model", "parts": [{"text": str(msg.content or "")}]})
            else:
                contents.append({"role": "user", "parts": [{"text": str(msg.content or "")}]})

        flush_tool_parts()

        payload: dict[str, Any] = {
            "contents": contents,
            "generationConfig": {"temperature": self.temperature},
        }
        if system_parts:
            payload["systemInstruction"] = {"parts": system_parts}
        if self.bound_tools:
            payload["tools"] = [
                {"functionDeclarations": [_tool_to_gemini_declaration(t) for t in self.bound_tools]}
            ]

        url = f"https://generativelanguage.googleapis.com/v1beta/models/{self.model}:generateContent"
        resp = None
        for attempt in range(2):
            try:
                with httpx.Client(timeout=self.timeout) as client:
                    resp = client.post(
                        url,
                        headers={"x-goog-api-key": self.api_key},
                        json=payload,
                    )
            except httpx.TimeoutException as exc:
                raise HTTPException(
                    status_code=504,
                    detail="AI request timed out while waiting for Gemini response.",
                ) from exc
            except httpx.HTTPError as exc:
                raise HTTPException(
                    status_code=502,
                    detail="Unable to communicate with Gemini AI service.",
                ) from exc

            if resp.status_code == 429 and attempt == 0:
                time.sleep(3.0)
                continue
            break

        if resp.status_code == 429:
            raise HTTPException(
                status_code=429,
                detail="Gemini AI service rate limit reached. Please retry in a moment.",
            )
        if resp.status_code >= 400:
            try:
                err_msg = resp.json().get("error", {}).get("message") or "Upstream Gemini error"
            except Exception:
                err_msg = "Upstream Gemini error"
            raise HTTPException(
                status_code=502,
                detail=f"Gemini AI error ({resp.status_code}): {err_msg}",
            )

        data = resp.json()
        candidates = data.get("candidates") or []
        if not candidates:
            raise HTTPException(status_code=502, detail="Gemini returned no candidate responses")

        raw_parts = candidates[0].get("content", {}).get("parts") or []
        text_chunks: list[str] = []
        tool_calls: list[dict[str, Any]] = []

        for part in raw_parts:
            if "text" in part and not part.get("thought"):
                text_chunks.append(part["text"])
            if "functionCall" in part:
                fc = part["functionCall"]
                tool_calls.append(
                    {
                        "name": fc["name"],
                        "args": fc.get("args") or {},
                        "id": fc.get("id") or f"call_{uuid.uuid4().hex[:12]}",
                    }
                )

        return AIMessage(
            content="\n".join(text_chunks).strip(),
            tool_calls=tool_calls,
            additional_kwargs={"_gemini_raw_parts": raw_parts},
        )
