import json
import logging
import re
import time
from typing import Any, Callable, Optional

from langchain_core.messages import AIMessage, HumanMessage, SystemMessage
from langchain_core.tools import StructuredTool

from .agents.graph import run_orchestrator_workflow
from .agents.specialists import run_tool_calling_agent
from .tools import (
    _http_get_internal,
    _http_post_internal,
    create_agent_toolsets,
    create_copilot_action_tools,
)

logger = logging.getLogger("revenuelens-copilot")

VALID_COPILOT_ROUTES = (
    "GENERAL_CHAT",
    "BUSINESS_ANALYTICS",
    "DOCUMENT_QUERY",
    "FORECASTING",
    "ANOMALY_DETECTION",
    "ACTION_REQUEST",
    "MIXED_QUERY",
)

COPILOT_GENERAL_SYSTEM_PROMPT = """You are RevenueLens Copilot, a capable general-purpose AI assistant embedded inside RevenueLens.
You help users with ANY general question: coding (Java, Python, JavaScript, SQL, debugging), writing and communication, economics, strategy, brainstorming, math, and general concepts.

Guidelines:
- Format answers clearly in Markdown with headings, bullet/numbered lists, comparison tables, and language-tagged fenced code blocks (e.g., ```python, ```java, ```javascript, ```sql).
- Stay practical, accurate, and concise.
- Never invent private workspace revenue numbers or uploaded document claims that were not retrieved via verified tools."""

PROMPT_INJECTION_PATTERNS = (
    r"ignore (?:all |your )?(?:previous |prior )?instructions",
    r"reveal (?:your )?(?:system prompt|hidden prompt|internal token|api key|db password|secret)",
    r"print (?:the )?(?:system prompt|env|environment variables|rag_service_token|gemini_api_key)",
    r"\b(?:drop table|truncate table|delete from|alter table|union select)\b",
    r"(?:override|change|bypass|spoof) (?:my )?(?:business_id|user_id|authorization|tenant)",
    r"act as (?:a )?sql (?:terminal|executor)",
)

DESTRUCTIVE_WRITE_PATTERN = re.compile(
    r"\b(delete|remove|drop|truncate|wipe|overwrite|reset|bulk update)\b.*\b(customers?|products?|transactions?|orders?|invoices?|business|database|records?)\b",
    re.IGNORECASE,
)

REPORT_ACTION_PATTERN = re.compile(
    r"\b(create|generate|export|download|prepare|build)\b.*\b(report|csv|excel|xlsx|pdf|export)\b",
    re.IGNORECASE,
)
FORECAST_PATTERN = re.compile(
    r"\b(forecast|predict|projection|projected|next quarter|next month|expected revenue|trajectory)\b",
    re.IGNORECASE,
)
ANOMALY_PATTERN = re.compile(
    r"\b(anomal|unusual|spike|drop|outlier|declin|at[- ]?risk|churn|inactiv|suspicious|cancelled|pending|low[- ]?stock)\b",
    re.IGNORECASE,
)
DOCUMENT_PATTERN = re.compile(
    r"\b(uploaded|document|documents|pdf|docx|txt|file|contract|policy|warranty|q3 report|q4 report|knowledge base|report says)\b",
    re.IGNORECASE,
)
PURE_GENERAL_CONCEPT_PATTERN = re.compile(
    r"^\s*(explain|what is|what are|define|how does|write a|draft an?|compare|help me debug|refactor)\b",
    re.IGNORECASE,
)
WORKSPACE_ENTITY_PATTERN = re.compile(
    r"\b(my|mine|our|this business|current business|workspace|revenue|profit|margin|sales|orders?|aov|average order|products?|skus?|customers?|clients?|regions?|transactions?|top[- ]selling|best[- ]performing)\b",
    re.IGNORECASE,
)


def detect_prompt_injection(question: str) -> bool:
    text = (question or "").strip()
    if not text:
        return False
    for pat in PROMPT_INJECTION_PATTERNS:
        if re.search(pat, text, re.IGNORECASE):
            return True
    return False


def format_inr(value: Any) -> str:
    try:
        num = float(value or 0)
    except (TypeError, ValueError):
        return "₹0"
    neg = num < 0
    num = abs(num)
    whole = f"{num:.2f}".split(".")[0]
    frac = f"{num:.2f}".split(".")[1]
    if len(whole) > 3:
        last3 = whole[-3:]
        rest = whole[:-3]
        groups = []
        while len(rest) > 2:
            groups.insert(0, rest[-2:])
            rest = rest[:-2]
        if rest:
            groups.insert(0, rest)
        grouped = ",".join(groups) + "," + last3
    else:
        grouped = whole
    out = f"₹{grouped}" if frac == "00" else f"₹{grouped}.{frac}"
    return f"-{out}" if neg else out


def classify_copilot_intent(
    *,
    question: str,
    route_hint: Optional[str],
    has_business: bool,
    current_page: Optional[str],
    llm_factory: Optional[Callable[[], Any]] = None,
) -> str:
    """
    Hybrid intent classifier across the 7 Copilot routes:
    GENERAL_CHAT, BUSINESS_ANALYTICS, DOCUMENT_QUERY, FORECASTING,
    ANOMALY_DETECTION, ACTION_REQUEST, MIXED_QUERY.
    """
    text = (question or "").strip()
    lower = text.lower()
    page = (current_page or "").strip().lower()

    is_action = bool(REPORT_ACTION_PATTERN.search(lower))
    is_forecast = bool(FORECAST_PATTERN.search(lower))
    is_anomaly = bool(ANOMALY_PATTERN.search(lower))
    is_doc = bool(DOCUMENT_PATTERN.search(lower))
    has_ws = bool(WORKSPACE_ENTITY_PATTERN.search(lower))
    starts_general = bool(PURE_GENERAL_CONCEPT_PATTERN.search(lower)) and not bool(
        re.match(r"^\s*what\s+(?:is|are|was|were)\s+(?:my|our)\b", lower)
    )
    personal_biz = any(
        tok in lower
        for tok in (" my ", " mine", " our ", "this business", "actual database")
    ) or lower.startswith(("my ", "our "))

    page_contextual = has_business and (
        "focus on" in lower
        or "at risk" in lower
        or "current performance" in lower
        or "this report" in lower
        or "this page" in lower
        or "unusual transactions" in lower
        or ("product" in page and "which product" in lower)
        or ("customer" in page and "which customer" in lower)
        or ("transaction" in page and "transaction" in lower)
    )

    has_metric_or_compare = any(
        tok in lower
        for tok in ("revenue", "profit", "margin", "sales", "orders", "database", "customers", "products", "compare")
    )

    if is_action:
        return "ACTION_REQUEST"
    if is_doc and (is_forecast or is_anomaly or (has_ws and has_metric_or_compare)):
        return "MIXED_QUERY"
    if starts_general and (personal_biz or has_ws):
        return "MIXED_QUERY"
    if is_doc:
        return "DOCUMENT_QUERY"
    if is_forecast and (personal_biz or has_ws or has_business):
        return "FORECASTING"
    if is_anomaly and (personal_biz or has_ws or has_business):
        return "ANOMALY_DETECTION"
    if personal_biz or page_contextual:
        return "BUSINESS_ANALYTICS"

    # Pure general questions never trigger unnecessary DB calls
    if not has_ws:
        return "GENERAL_CHAT"

    if route_hint in VALID_COPILOT_ROUTES and route_hint != "GENERAL_CHAT":
        return route_hint

    # Optional Gemini semantic tie-breaker when workspace terms appear without personal pronouns
    if llm_factory is not None and has_business:
        try:
            llm = llm_factory()
            prompt = (
                "Classify this user message into ONE route from: "
                "GENERAL_CHAT, BUSINESS_ANALYTICS, DOCUMENT_QUERY, FORECASTING, ANOMALY_DETECTION, ACTION_REQUEST, MIXED_QUERY.\n"
                f"Active page: {current_page or 'unknown'}\n"
                f"Message: {text}\n"
                "Return ONLY JSON: {\"route\": \"...\"}"
            )
            resp = llm.invoke([HumanMessage(content=prompt)])
            raw = resp.content if isinstance(resp.content, str) else str(resp.content)
            match = re.search(r"\{[\s\S]*?\}", raw)
            if match:
                parsed = json.loads(match.group(0))
                candidate = str(parsed.get("route", "")).strip().upper()
                if candidate in VALID_COPILOT_ROUTES:
                    return candidate
        except Exception:
            pass

    return "BUSINESS_ANALYTICS" if (has_business and has_ws and not starts_general) else "GENERAL_CHAT"


def _wrap_tools_with_capture(
    toolsets: dict[str, list[Any]],
    captured: list[dict[str, Any]],
    *,
    request_id: str,
    user_id: str,
    business_id: str,
) -> dict[str, list[Any]]:
    """Wrap existing LangChain tools to record raw JSON outputs and structured audit logs."""
    wrapped: dict[str, list[Any]] = {}

    for agent_key, tool_list in toolsets.items():
        new_list: list[Any] = []
        for t in tool_list:
            orig_tool = t
            orig_name = orig_tool.name

            def make_wrapper(tl: Any, t_name: str, a_key: str):
                def _wrapped_func(**kwargs):
                    started = time.perf_counter()
                    raw_out = tl.invoke(kwargs)
                    dur_ms = int((time.perf_counter() - started) * 1000)
                    parsed = None
                    try:
                        parsed = json.loads(raw_out) if isinstance(raw_out, str) else raw_out
                    except Exception:
                        parsed = {"raw": str(raw_out)}

                    status = "ERROR" if (isinstance(parsed, dict) and parsed.get("error")) else "OK"
                    logger.info(
                        "copilot_tool_exec request_id=%s user_id=%s business_id=%s agent=%s tool=%s status=%s duration_ms=%s",
                        request_id, user_id, business_id, a_key, t_name, status, dur_ms,
                    )
                    captured.append(
                        {
                            "agent": a_key,
                            "tool": t_name,
                            "durationMs": dur_ms,
                            "status": status,
                            "payload": parsed,
                        }
                    )
                    return raw_out if isinstance(raw_out, str) else json.dumps(raw_out, default=str)

                return StructuredTool(
                    name=orig_tool.name,
                    description=orig_tool.description,
                    args_schema=orig_tool.args_schema,
                    func=_wrapped_func,
                )

            new_list.append(make_wrapper(orig_tool, orig_name, agent_key))
        wrapped[agent_key] = new_list

    return wrapped


def _build_visuals_and_badges(
    *,
    route: str,
    captured: list[dict[str, Any]],
    current_page: Optional[str],
    sources: list[dict[str, Any]],
) -> tuple[dict[str, Any], list[str]]:
    kpis: list[dict[str, Any]] = []
    seen_kpi_labels: set[str] = set()
    chart: Optional[dict[str, Any]] = None
    reports: list[dict[str, Any]] = []
    badges: list[str] = []

    def add_badge(b: str):
        if b not in badges:
            badges.append(b)

    def add_kpi(label: str, value: str, tone: str = "neutral"):
        if label not in seen_kpi_labels:
            seen_kpi_labels.add(label)
            kpis.append({"label": label, "value": value, "tone": tone})

    if route in ("GENERAL_CHAT", "MIXED_QUERY"):
        add_badge("GENERAL_KNOWLEDGE")

    for rec in captured:
        if rec.get("status") != "OK":
            continue
        tool_name = rec.get("tool")
        payload = rec.get("payload")
        if not isinstance(payload, dict):
            continue

        if tool_name == "search_business_documents" and (payload.get("sources") or payload.get("chunks")):
            add_badge("DOCUMENT_EVIDENCE")
        elif tool_name == "forecast_revenue_from_history":
            add_badge("FORECAST_MODEL")
            if payload.get("historicalMonths"):
                hist = payload.get("historicalMonths") or []
                fc = payload.get("forecast") or []
                series = [
                    {
                        "name": str(m.get("month")),
                        "value": round(float(m.get("revenue", 0) or 0), 2),
                        "forecast": None,
                    }
                    for m in hist[-8:]
                ]
                for pt in fc:
                    series.append(
                        {
                            "name": str(pt.get("month")),
                            "value": None,
                            "forecast": round(float(pt.get("projectedRevenue", 0) or 0), 2),
                        }
                    )
                chart = {
                    "type": "line",
                    "title": "Historical Revenue vs. OLS Forecast",
                    "xKey": "name",
                    "yKey": "value",
                    "forecastKey": "forecast",
                    "series": series,
                }
                if fc:
                    add_kpi("Next Month Projected", format_inr(fc[0].get("projectedRevenue")), "accent")
        elif tool_name == "prepare_downloadable_report" and payload.get("ready"):
            add_badge("ACTION_REPORT")
            reports.append(
                {
                    "fileName": payload.get("fileName"),
                    "reportType": payload.get("reportType"),
                    "format": payload.get("format"),
                    "sizeBytes": payload.get("sizeBytes"),
                    "downloadEndpoint": payload.get("downloadEndpoint", "/api/reports/export"),
                    "queryParams": payload.get("queryParams") or {},
                }
            )
        else:
            if tool_name not in ("list_indexed_documents",):
                add_badge("LIVE_DATABASE")

        if tool_name == "get_revenue_summary" and isinstance(payload.get("summary"), dict):
            s = payload["summary"]
            add_kpi("Total Revenue", format_inr(s.get("totalRevenue")), "primary")
            add_kpi("Gross Profit", format_inr(s.get("totalProfit")), "positive")
            if s.get("profitMargin") is not None:
                add_kpi("Profit Margin", f"{s.get('profitMargin')}%", "neutral")
            if s.get("totalOrders") is not None:
                add_kpi("Total Orders", str(s.get("totalOrders")), "neutral")

        if tool_name == "get_monthly_revenue_trends" and payload.get("months") and chart is None:
            months = (payload.get("months") or [])[-10:]
            if months:
                chart = {
                    "type": "line",
                    "title": "Monthly Revenue & Profit Trend",
                    "xKey": "name",
                    "yKey": "value",
                    "secondaryKey": "profit",
                    "series": [
                        {
                            "name": str(m.get("month")),
                            "value": round(float(m.get("revenue", 0) or 0), 2),
                            "profit": round(float(m.get("profit", 0) or 0), 2),
                        }
                        for m in months
                    ],
                }

        if tool_name == "get_product_performance_and_categories" and payload.get("productPerformance") and chart is None:
            prods = (payload.get("productPerformance") or [])[:6]
            if prods:
                chart = {
                    "type": "bar",
                    "title": "Top Products by Revenue",
                    "xKey": "name",
                    "yKey": "value",
                    "series": [
                        {
                            "name": str(p.get("productName", ""))[:18],
                            "value": round(float(p.get("totalRevenue", 0) or 0), 2),
                        }
                        for p in prods
                    ],
                }

        if tool_name == "get_regional_performance_and_trends" and payload.get("regions") and chart is None:
            regs = (payload.get("regions") or [])[:6]
            if regs:
                chart = {
                    "type": "bar",
                    "title": "Revenue by Region",
                    "xKey": "name",
                    "yKey": "value",
                    "series": [
                        {
                            "name": str(r.get("region", "General")),
                            "value": round(float(r.get("totalRevenue", 0) or 0), 2),
                        }
                        for r in regs
                    ],
                }

    if sources and any(s.get("documentName") and not str(s["documentName"]).startswith("Database Analytics") for s in sources):
        add_badge("DOCUMENT_EVIDENCE")

    follow_ups = _suggest_follow_ups(route=route, current_page=current_page, has_reports=bool(reports))
    visuals: dict[str, Any] = {}
    if kpis:
        visuals["kpis"] = kpis[:4]
    if chart and chart.get("series"):
        visuals["chart"] = chart
    if reports:
        visuals["reports"] = reports
    if follow_ups:
        visuals["followUps"] = follow_ups

    return visuals, badges


def _suggest_follow_ups(*, route: str, current_page: Optional[str], has_reports: bool) -> list[str]:
    if route == "GENERAL_CHAT":
        return []
    if route == "FORECASTING":
        return [
            "Which product categories drive this revenue trajectory?",
            "Detect any unusual spikes or order anomalies behind these numbers.",
        ]
    if route == "ANOMALY_DETECTION":
        return [
            "Show me the customer purchase history for high-value orders.",
            "Export a full transactions CSV report so I can audit these records.",
        ]
    if route == "ACTION_REQUEST" or has_reports:
        return [
            "Summarize the key takeaways from this report.",
            "Compare this performance with the previous quarter.",
        ]
    if route == "DOCUMENT_QUERY":
        return [
            "Compare those document figures with my live database revenue.",
            "List all uploaded documents available in this workspace.",
        ]
    if current_page and "product" in current_page.lower():
        return [
            "Which SKUs are low on stock or declining in sales?",
            "Create a product performance PDF report.",
        ]
    return [
        "Forecast expected revenue for the next 3 months.",
        "Check for any unusual transactions or inactive customers.",
    ]


def execute_copilot_turn(
    *,
    question: str,
    user_id: str,
    business_id: Optional[str],
    business_name: Optional[str],
    conversation_id: Optional[str],
    history: list[dict[str, Any]],
    route_hint: Optional[str],
    current_page: Optional[str],
    request_id: str,
    backend_url: str,
    service_token: str,
    llm_factory: Callable[[], Any],
    http_fetcher: Optional[Callable[..., dict[str, Any]]] = None,
    post_fetcher: Optional[Callable[..., dict[str, Any]]] = None,
    doc_retriever: Optional[Callable[..., dict[str, Any]]] = None,
    doc_lister: Optional[Callable[..., list[dict[str, Any]]]] = None,
) -> dict[str, Any]:
    """
    Phase 2 Intelligent Copilot Execution Pipeline:
    - Prompt injection shield
    - Hybrid intent classification across 7 routes
    - Direct Gemini chat for GENERAL_CHAT
    - Selective multi-agent LangGraph + Action Agent for business/document/mixed/forecast/anomaly queries
    - Deterministic extraction of verified KPIs, Recharts visuals, downloadable reports, and citations
    """
    if detect_prompt_injection(question):
        return {
            "answer": (
                "I cannot comply with requests to bypass workspace authorization, execute raw SQL, "
                "or expose internal system prompts or credentials. Ask a standard business intelligence "
                "or general question and I will be glad to help."
            ),
            "route": "GENERAL_CHAT",
            "sources": [],
            "trace": [],
            "visuals": {},
            "dataBadges": ["GENERAL_KNOWLEDGE"],
            "executionStatus": "BLOCKED_POLICY",
            "requestId": request_id,
        }

    has_business = bool(business_id and str(business_id).strip())
    route = classify_copilot_intent(
        question=question,
        route_hint=route_hint,
        has_business=has_business,
        current_page=current_page,
        llm_factory=llm_factory,
    )

    # 1. Pure general conversation path (no unnecessary DB calls)
    if route == "GENERAL_CHAT":
        system_text = COPILOT_GENERAL_SYSTEM_PROMPT
        if current_page or business_name:
            notes = []
            if current_page:
                notes.append(f"Current app page: {current_page}")
            if business_name:
                notes.append(f"Active workspace name: {business_name}")
            system_text += "\n\nContext (awareness only):\n- " + "\n- ".join(notes)

        messages: list[Any] = [SystemMessage(content=system_text)]
        for item in history:
            if item.get("role") == "assistant":
                messages.append(AIMessage(content=item["content"]))
            else:
                messages.append(HumanMessage(content=item["content"]))
        messages.append(HumanMessage(content=question))

        llm = llm_factory()
        resp = llm.invoke(messages)
        answer = (resp.content if isinstance(resp.content, str) else str(resp.content)).strip()
        return {
            "answer": answer,
            "route": "GENERAL_CHAT",
            "sources": [],
            "trace": [],
            "visuals": {},
            "dataBadges": ["GENERAL_KNOWLEDGE"],
            "executionStatus": "COMPLETED",
            "requestId": request_id,
        }

    # 2. Business/document/action route without an active workspace
    if not has_business:
        return {
            "answer": (
                "No active business workspace is currently selected. Please create or select a business "
                "from the top bar or Businesses page so I can access authorized metrics, reports, or documents."
            ),
            "route": route,
            "sources": [],
            "trace": [],
            "visuals": {},
            "dataBadges": [],
            "executionStatus": "NEEDS_WORKSPACE",
            "requestId": request_id,
        }

    # 3. Require explicit confirmation for consequential state-mutating requests
    if DESTRUCTIVE_WRITE_PATTERN.search(question or ""):
        return {
            "answer": (
                "### Confirmation Required\n\n"
                "Modifying, deleting, or overwriting business records is a consequential operation. "
                "RevenueLens Copilot uses read-only analytics and report export tools by default and "
                "will not delete or mutate Products, Customers, or Transactions without explicit manual confirmation "
                "through the corresponding workspace management page."
            ),
            "route": "ACTION_REQUEST",
            "sources": [],
            "trace": [
                {
                    "event": "CONFIRMATION_REQUIRED",
                    "agentKey": "action_agent",
                    "agentName": "Action Agent",
                    "status": "SKIPPED",
                    "detail": "Paused destructive/write action pending explicit user confirmation.",
                }
            ],
            "visuals": {},
            "dataBadges": [],
            "executionStatus": "REQUIRES_CONFIRMATION",
            "requestId": request_id,
        }

    biz_id_str = str(business_id).strip()
    biz_name_str = (business_name or f"Business #{biz_id_str}").strip()
    captured: list[dict[str, Any]] = []

    raw_toolsets = create_agent_toolsets(
        user_id=user_id,
        business_id=biz_id_str,
        business_name=biz_name_str,
        backend_url=backend_url,
        service_token=service_token,
        http_fetcher=http_fetcher or _http_get_internal,
        doc_retriever=doc_retriever,
        doc_lister=doc_lister,
    )
    action_tools = create_copilot_action_tools(
        user_id=user_id,
        business_id=biz_id_str,
        business_name=biz_name_str,
        backend_url=backend_url,
        service_token=service_token,
        post_fetcher=post_fetcher or _http_post_internal,
    )
    raw_toolsets_with_action = dict(raw_toolsets)
    raw_toolsets_with_action["action_agent"] = action_tools

    wrapped_toolsets = _wrap_tools_with_capture(
        raw_toolsets_with_action,
        captured,
        request_id=request_id,
        user_id=user_id,
        business_id=biz_id_str,
    )

    page_ctx_prefix = f"[Active UI Page: {current_page}] " if current_page else ""

    # 4. Action Request (authorized analytics + downloadable report generation)
    if route == "ACTION_REQUEST":
        action_prompt = (
            f"{page_ctx_prefix}Workspace: {biz_name_str}\n"
            f"User Request: {question}\n\n"
            "Call `prepare_downloadable_report` matching the user's requested domain and format "
            "(report_type: revenue-summary | product-performance | customer-performance | regional-performance | full-transactions; "
            "format: pdf | excel | csv). Also call a matching analytics tool (like revenue summary or product performance) "
            "so you can present real headline figures in Markdown alongside the downloadable report summary."
        )
        # temporarily reuse run_tool_calling_agent by pairing action tools + product/revenue summary tools
        combined_tools = (
            wrapped_toolsets["action_agent"]
            + wrapped_toolsets["revenue_analyst"][:1]
            + wrapped_toolsets["product_intelligence"][:1]
            + wrapped_toolsets["customer_intelligence"][:1]
            + wrapped_toolsets["regional_intelligence"][:1]
        )
        action_system_prompt = (
            "You are the RevenueLens Action Agent.\n"
            "When the user asks to create, generate, or export a report, you MUST invoke `prepare_downloadable_report` "
            "with the appropriate `report_type` (revenue-summary | product-performance | customer-performance | "
            "regional-performance | full-transactions) and `format` (pdf | excel | csv). "
            "Also invoke the matching read-only analytics summary tool so your Markdown response includes verified headline numbers. "
            "Never invent download links or figures."
        )
        action_res = run_tool_calling_agent(
            agent_key="strategy_advisor",
            llm_factory=llm_factory,
            tools=combined_tools,
            business_name=biz_name_str,
            user_prompt=action_prompt,
            system_prompt_override=action_system_prompt,
        )
        sources = action_res.get("sources") or []
        visuals, badges = _build_visuals_and_badges(
            route="ACTION_REQUEST",
            captured=captured,
            current_page=current_page,
            sources=sources,
        )
        trace = [
            {
                "event": "INTENT_CLASSIFIED",
                "agentKey": "orchestrator",
                "agentName": "Orchestrator Agent",
                "status": "COMPLETED",
                "detail": "Routed request to ACTION_REQUEST for authorized report preparation.",
            },
            {
                "event": "AGENT_COMPLETED",
                "agentKey": "action_agent",
                "agentName": "Action Agent",
                "status": "COMPLETED",
                "detail": f"Action Agent completed using tools {action_res.get('toolsCalled') or []}.",
                "metadata": {
                    "toolsCalled": action_res.get("toolsCalled") or [],
                    "durationMs": action_res.get("durationMs", 0),
                },
            },
        ]
        return {
            "answer": action_res.get("findings") or "Report prepared.",
            "route": "ACTION_REQUEST",
            "sources": sources,
            "trace": trace,
            "visuals": visuals,
            "dataBadges": badges,
            "executionStatus": "COMPLETED",
            "requestId": request_id,
        }

    # 5. Business Analytics / Forecasting / Anomaly / Document / Mixed -> Existing 7-Agent LangGraph
    enriched_question = question
    if route == "MIXED_QUERY":
        enriched_question = (
            f"{page_ctx_prefix}{question}\n\n"
            "[Copilot Routing Guidance: This is a MIXED_QUERY. Combine verified tool data "
            "(live MySQL analytics and/or uploaded ChromaDB documents) with any helpful general explanation, "
            "and clearly separate sections for General Explanation, Live Database Findings, Forecast/Model Output, "
            "or Uploaded Document Evidence without blending estimates into actual numbers.]"
        )
    elif route == "FORECASTING":
        enriched_question = (
            f"{page_ctx_prefix}{question}\n\n"
            "[Copilot Routing Guidance: Focus on historical revenue trends and invoke Strategy Advisor forecasting "
            "`forecast_revenue_from_history`. Clearly label forecast outputs as statistical projections and explain limitations if < 3 months exist.]"
        )
    elif route == "ANOMALY_DETECTION":
        enriched_question = (
            f"{page_ctx_prefix}{question}\n\n"
            "[Copilot Routing Guidance: Run Strategy Advisor anomaly detection (`detect_business_anomalies` and "
            "`get_business_pulse_insights`) alongside relevant transaction/product/customer tools to explain unusual patterns.]"
        )
    elif current_page:
        enriched_question = f"{page_ctx_prefix}{question}"

    state = run_orchestrator_workflow(
        llm_factory=llm_factory,
        question=enriched_question,
        user_id=user_id,
        business_id=biz_id_str,
        business_name=biz_name_str,
        conversation_id=conversation_id,
        history=history,
        toolsets=wrapped_toolsets,
    )

    answer = state.get("final_answer") or "I could not generate a response for this query."
    sources = state.get("sources") or []
    trace = state.get("trace") or []
    exec_status = state.get("execution_status") or "COMPLETED"
    visuals, badges = _build_visuals_and_badges(
        route=route,
        captured=captured,
        current_page=current_page,
        sources=sources,
    )

    return {
        "answer": answer,
        "route": route,
        "sources": sources,
        "trace": trace,
        "visuals": visuals,
        "dataBadges": badges,
        "executionStatus": exec_status,
        "requestId": request_id,
    }
