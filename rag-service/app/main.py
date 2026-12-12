import hashlib
import io
import json
import logging
import os
import re
import sqlite3
import time
import uuid
from contextlib import contextmanager
from datetime import datetime, timezone
from pathlib import Path
from typing import Optional

import fitz
from docx import Document as DocxDocument
from dotenv import load_dotenv
from fastapi import FastAPI, File, Form, Header, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from langchain.text_splitter import RecursiveCharacterTextSplitter
from langchain_core.documents import Document
from langchain_core.messages import AIMessage, HumanMessage, SystemMessage
from pydantic import BaseModel, Field

from . import rag_store
from .copilot_agent import execute_copilot_turn
from .gemini_client import GeminiRestChatModel
from .tools import create_agent_toolsets

load_dotenv(Path(__file__).resolve().parent.parent / ".env", override=True)

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger("revenuelens-rag")

BASE_DIR = Path(__file__).resolve().parent.parent
CHROMA_DIRECTORY = Path(os.getenv("CHROMA_PERSIST_DIRECTORY", "./data/chroma"))
SQLITE_DATABASE = Path(os.getenv("SQLITE_DATABASE", "./data/rag.sqlite3"))
if not CHROMA_DIRECTORY.is_absolute():
    CHROMA_DIRECTORY = BASE_DIR / CHROMA_DIRECTORY
if not SQLITE_DATABASE.is_absolute():
    SQLITE_DATABASE = BASE_DIR / SQLITE_DATABASE

CHROMA_DIRECTORY.mkdir(parents=True, exist_ok=True)
SQLITE_DATABASE.parent.mkdir(parents=True, exist_ok=True)

SERVICE_TOKEN = os.getenv("RAG_SERVICE_TOKEN", "")
EMBEDDING_MODEL = os.getenv("EMBEDDING_MODEL", "sentence-transformers/all-MiniLM-L6-v2")
GEMINI_API_KEY = os.getenv("GEMINI_API_KEY", "")
GEMINI_MODEL = os.getenv("GEMINI_MODEL", "gemini-3.5-flash-lite")
MAX_UPLOAD_SIZE_MB = int(os.getenv("MAX_UPLOAD_SIZE_MB", "10"))
SPRING_BACKEND_URL = os.getenv("SPRING_BACKEND_URL", "http://localhost:8082")
ENABLE_MULTI_AGENT_ORCHESTRATOR = os.getenv("ENABLE_MULTI_AGENT_ORCHESTRATOR", "false").strip().lower() in (
    "1",
    "true",
    "yes",
    "on",
)

app = FastAPI(title="RevenueLens RAG Service", version="1.0.0")

cors_origins = [item.strip() for item in os.getenv("CORS_ORIGINS", "http://localhost:8082").split(",") if item.strip()]
app.add_middleware(
    CORSMiddleware,
    allow_origins=cors_origins,
    allow_credentials=False,
    allow_methods=["GET", "POST", "DELETE", "OPTIONS"],
    allow_headers=[
        "Authorization",
        "Content-Type",
        "X-Revenuelens-Service-Token",
        "X-Revenuelens-User-Id",
        "X-Revenuelens-Business-Id",
    ],
)


class ChatRequest(BaseModel):
    business_id: str = Field(min_length=1)
    user_id: str = Field(min_length=1)
    question: str = Field(min_length=2, max_length=4000)
    business_name: Optional[str] = None
    conversation_id: Optional[str] = None
    history: list[dict] = Field(default_factory=list, max_length=20)
    use_orchestrator: Optional[bool] = None


class CopilotContext(BaseModel):
    current_page: Optional[str] = None
    business_id: Optional[str] = None
    business_name: Optional[str] = None


class CopilotChatRequest(BaseModel):
    user_id: str = Field(min_length=1)
    business_id: Optional[str] = None
    conversation_id: Optional[str] = None
    question: str = Field(min_length=1, max_length=6000)
    history: list[dict] = Field(default_factory=list, max_length=24)
    route: str = Field(default="GENERAL_CHAT", max_length=40)
    context: Optional[CopilotContext] = None


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat()


@contextmanager
def db():
    with rag_store.db(SQLITE_DATABASE) as connection:
        yield connection


def initialize_database() -> None:
    rag_store.initialize_database(SQLITE_DATABASE)


initialize_database()


def get_embeddings():
    return rag_store.get_embeddings()


def get_chroma_client():
    return rag_store.get_chroma_client()


def get_vectorstore():
    return rag_store.get_vectorstore()


def verify_internal_token(x_revenuelens_service_token: Optional[str]) -> None:
    if not SERVICE_TOKEN:
        logger.error("RAG_SERVICE_TOKEN is not configured")
        raise HTTPException(status_code=503, detail="RAG service token is not configured")
    if x_revenuelens_service_token != SERVICE_TOKEN:
        raise HTTPException(status_code=401, detail="Invalid RAG service credentials")


def validate_scope(
    user_id: str,
    business_id: str,
    header_user_id: Optional[str] = None,
    header_business_id: Optional[str] = None,
) -> None:
    if not user_id or not business_id:
        raise HTTPException(status_code=400, detail="User and business scope are required")
    if header_user_id and header_user_id != str(user_id):
        raise HTTPException(status_code=403, detail="User scope mismatch")
    if header_business_id and header_business_id != str(business_id):
        raise HTTPException(status_code=403, detail="Business scope mismatch")


def normalize_currency_artifacts(text: str) -> str:
    # Fix PDF font-encoding artifact where ₹ extracts as 'I' before Indian-grouped amounts (e.g. I45,00,000 -> ₹45,00,000)
    return re.sub(r"(?<![A-Za-z0-9])I(?=\d{1,3}(?:,\d{2,3})+(?:\.\d+)?)", "₹", text)


def extract_pdf(file_bytes: bytes) -> list[tuple[int, str]]:
    pages = []
    try:
        with fitz.open(stream=file_bytes, filetype="pdf") as pdf:
            if pdf.needs_pass:
                raise ValueError("Password-protected PDF files are not supported")
            for page_number, page in enumerate(pdf, start=1):
                text = normalize_currency_artifacts(page.get_text("text").strip())
                if text:
                    pages.append((page_number, text))
    except HTTPException:
        raise
    except Exception as exc:
        raise ValueError(f"Unable to extract text from PDF: {exc}") from exc
    return pages


def extract_docx(file_bytes: bytes) -> list[tuple[int, str]]:
    try:
        document = DocxDocument(io.BytesIO(file_bytes))
    except Exception as exc:
        raise ValueError(f"Unable to read DOCX document: {exc}") from exc

    blocks = []
    for paragraph in document.paragraphs:
        if paragraph.text and paragraph.text.strip():
            blocks.append(paragraph.text.strip())

    for table in document.tables:
        for row in table.rows:
            cells = [cell.text.strip().replace("\n", " ") for cell in row.cells]
            row_text = " | ".join(cell for cell in cells if cell)
            if row_text:
                blocks.append(row_text)

    combined = normalize_currency_artifacts("\n".join(blocks).strip())
    return [(1, combined)] if combined else []


def extract_txt(file_bytes: bytes) -> list[tuple[int, str]]:
    if b"\x00" in file_bytes[:4096]:
        raise ValueError("Uploaded TXT file appears to contain binary data")
    try:
        text = file_bytes.decode("utf-8-sig").strip()
    except UnicodeDecodeError:
        text = file_bytes.decode("cp1252", errors="replace").strip()
    text = normalize_currency_artifacts(text)
    return [(1, text)] if text else []


def build_scope_filter(user_id: str, business_id: str) -> dict:
    return {
        "$and": [
            {"user_id": str(user_id).strip()},
            {"business_id": str(business_id).strip()},
        ]
    }


def delete_document_vectors(document_id: str, user_id: str, business_id: str) -> int:
    vectorstore = get_vectorstore()
    where_filter = {
        "$and": [
            {"document_id": str(document_id)},
            {"user_id": str(user_id)},
            {"business_id": str(business_id)},
        ]
    }
    existing = vectorstore._collection.get(where=where_filter)
    ids = existing.get("ids") or []
    if ids:
        vectorstore.delete(ids=ids)
    return len(ids)


@app.get("/health")
def health():
    return {
        "status": "ok",
        "service": "revenuelens-rag",
        "gemini_configured": bool(GEMINI_API_KEY),
        "gemini_model": GEMINI_MODEL,
        "embedding_model": EMBEDDING_MODEL,
        "orchestrator_enabled": ENABLE_MULTI_AGENT_ORCHESTRATOR,
    }


@app.post("/documents/upload")
async def upload_document(
    file: UploadFile = File(...),
    user_id: str = Form(...),
    business_id: str = Form(...),
    x_revenuelens_service_token: Optional[str] = Header(default=None, alias="X-Revenuelens-Service-Token"),
    x_revenuelens_user_id: Optional[str] = Header(default=None, alias="X-Revenuelens-User-Id"),
    x_revenuelens_business_id: Optional[str] = Header(default=None, alias="X-Revenuelens-Business-Id"),
):
    verify_internal_token(x_revenuelens_service_token)
    user_id = str(user_id).strip()
    business_id = str(business_id).strip()
    validate_scope(user_id, business_id, x_revenuelens_user_id, x_revenuelens_business_id)

    file_name = Path(file.filename or "").name
    if not file_name or "." not in file_name:
        raise HTTPException(status_code=400, detail="Valid file name and extension are required")

    extension = file_name.rsplit(".", 1)[-1].lower()
    if extension not in {"pdf", "docx", "txt"}:
        raise HTTPException(status_code=400, detail="Only PDF, DOCX and TXT files are supported")

    content = await file.read()
    if not content:
        raise HTTPException(status_code=400, detail="Uploaded file is empty")
    if len(content) > MAX_UPLOAD_SIZE_MB * 1024 * 1024:
        raise HTTPException(status_code=413, detail=f"File exceeds the {MAX_UPLOAD_SIZE_MB} MB limit")

    file_hash = hashlib.sha256(content).hexdigest()
    with db() as connection:
        duplicate = connection.execute(
            "SELECT id, file_name FROM documents WHERE user_id=? AND business_id=? AND file_hash=? AND status='COMPLETED'",
            (str(user_id), str(business_id), file_hash),
        ).fetchone()
        if duplicate:
            raise HTTPException(
                status_code=409,
                detail=f"Duplicate document: '{duplicate['file_name']}' is already indexed in this business knowledge base.",
            )

    document_id = str(uuid.uuid4())
    uploaded_at = utc_now()

    with db() as connection:
        connection.execute(
            "INSERT INTO documents (id,user_id,business_id,file_name,file_type,file_hash,uploaded_at,status,chunk_count,error_message) "
            "VALUES (?,?,?,?,?,?,?,?,?,?)",
            (document_id, str(user_id), str(business_id), file_name, extension, file_hash, uploaded_at, "PROCESSING", 0, None),
        )

    try:
        if extension == "pdf":
            extracted_pages = extract_pdf(content)
        elif extension == "docx":
            extracted_pages = extract_docx(content)
        else:
            extracted_pages = extract_txt(content)

        if not extracted_pages:
            raise ValueError("No readable text was found in the document")

        splitter = RecursiveCharacterTextSplitter(
            chunk_size=1000,
            chunk_overlap=160,
            separators=["\n\n", "\n", ". ", " ", ""],
        )
        chunks: list[Document] = []
        chunk_ids: list[str] = []
        for page_number, text in extracted_pages:
            for chunk_index, chunk_text in enumerate(splitter.split_text(text)):
                cleaned = chunk_text.strip()
                if not cleaned:
                    continue
                chunk_uid = f"{document_id}_{page_number}_{chunk_index}"
                chunk_ids.append(chunk_uid)
                chunks.append(Document(
                    page_content=cleaned,
                    metadata={
                        "document_id": document_id,
                        "file_name": file_name,
                        "file_type": extension,
                        "page_number": str(page_number),
                        "user_id": str(user_id),
                        "business_id": str(business_id),
                        "chunk_index": str(chunk_index),
                    },
                ))

        if not chunks:
            raise ValueError("The document did not produce any text chunks")

        vectorstore = get_vectorstore()
        vectorstore.add_documents(chunks, ids=chunk_ids)

        persisted = vectorstore._collection.get(ids=chunk_ids, include=[])
        persisted_ids = persisted.get("ids") or []
        if len(persisted_ids) != len(chunk_ids):
            raise RuntimeError(
                f"Vector persistence verification failed: expected {len(chunk_ids)} chunks, stored {len(persisted_ids)}"
            )

        with db() as connection:
            connection.execute(
                "UPDATE documents SET status='COMPLETED', chunk_count=?, error_message=NULL WHERE id=? AND user_id=? AND business_id=?",
                (len(chunks), document_id, str(user_id), str(business_id)),
            )

        logger.info("Ingested document %s (%s) for business %s: %s chunks", document_id, file_name, business_id, len(chunks))
        return {
            "id": document_id,
            "fileName": file_name,
            "fileType": extension,
            "uploadedAt": uploaded_at,
            "status": "COMPLETED",
            "chunkCount": len(chunks),
        }

    except ValueError as exc:
        logger.warning("Document validation/extraction failed for %s: %s", file_name, exc)
        with db() as connection:
            connection.execute(
                "UPDATE documents SET status='FAILED', chunk_count=0, error_message=? WHERE id=? AND user_id=? AND business_id=?",
                (str(exc), document_id, str(user_id), str(business_id)),
            )
        raise HTTPException(status_code=422, detail=str(exc))
    except Exception as exc:
        logger.exception("Document ingestion failed: %s", exc)
        try:
            delete_document_vectors(document_id, str(user_id), str(business_id))
        except Exception:
            pass
        with db() as connection:
            connection.execute(
                "UPDATE documents SET status='FAILED', chunk_count=0, error_message=? WHERE id=? AND user_id=? AND business_id=?",
                (str(exc), document_id, str(user_id), str(business_id)),
            )
        raise HTTPException(status_code=500, detail=f"Document indexing failed: {exc}")


@app.get("/documents")
def list_documents(
    user_id: str,
    business_id: str,
    x_revenuelens_service_token: Optional[str] = Header(default=None, alias="X-Revenuelens-Service-Token"),
    x_revenuelens_user_id: Optional[str] = Header(default=None, alias="X-Revenuelens-User-Id"),
    x_revenuelens_business_id: Optional[str] = Header(default=None, alias="X-Revenuelens-Business-Id"),
):
    verify_internal_token(x_revenuelens_service_token)
    user_id = str(user_id).strip()
    business_id = str(business_id).strip()
    validate_scope(user_id, business_id, x_revenuelens_user_id, x_revenuelens_business_id)
    with db() as connection:
        rows = connection.execute(
            "SELECT id, user_id, business_id, file_name, file_type, uploaded_at, status, chunk_count, error_message "
            "FROM documents WHERE user_id=? AND business_id=? ORDER BY uploaded_at DESC",
            (str(user_id), str(business_id)),
        ).fetchall()
    return [dict(row) for row in rows]


@app.delete("/documents/{document_id}")
def delete_document(
    document_id: str,
    user_id: str,
    business_id: str,
    x_revenuelens_service_token: Optional[str] = Header(default=None, alias="X-Revenuelens-Service-Token"),
    x_revenuelens_user_id: Optional[str] = Header(default=None, alias="X-Revenuelens-User-Id"),
    x_revenuelens_business_id: Optional[str] = Header(default=None, alias="X-Revenuelens-Business-Id"),
):
    verify_internal_token(x_revenuelens_service_token)
    user_id = str(user_id).strip()
    business_id = str(business_id).strip()
    validate_scope(user_id, business_id, x_revenuelens_user_id, x_revenuelens_business_id)

    with db() as connection:
        row = connection.execute(
            "SELECT id FROM documents WHERE id=? AND user_id=? AND business_id=?",
            (document_id, str(user_id), str(business_id)),
        ).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Document not found")
        connection.execute(
            "DELETE FROM documents WHERE id=? AND user_id=? AND business_id=?",
            (document_id, str(user_id), str(business_id)),
        )

    deleted_vectors = delete_document_vectors(document_id, str(user_id), str(business_id))
    return {"deleted": True, "id": document_id, "deletedVectors": deleted_vectors}


def redact_secrets(text: str) -> str:
    msg = str(text or "")
    for secret in (SERVICE_TOKEN, GEMINI_API_KEY):
        if secret and len(secret) >= 4:
            msg = msg.replace(secret, "[REDACTED]")
    return re.sub(r"(?i)(bearer\s+)[A-Za-z0-9\-._~+/]+=*", r"\1[REDACTED]", msg)


def sanitize_history_items(history: list[dict], limit: int = 8, max_chars: int = 800) -> list[dict]:
    cleaned: list[dict] = []
    for item in (history or [])[-limit:]:
        if not isinstance(item, dict):
            continue
        role = str(item.get("role", "user")).strip().lower()
        if role not in ("user", "assistant"):
            role = "user"
        content = str(item.get("content", "")).strip()
        if not content:
            continue
        if len(content) > max_chars:
            content = content[:max_chars] + "..."
        cleaned.append({"role": role, "content": content})
    return cleaned


def build_gemini_llm(temperature: float = 0.1):
    if not GEMINI_API_KEY:
        raise HTTPException(
            status_code=503,
            detail="Gemini API key is not configured in the RAG service environment.",
        )

    return GeminiRestChatModel(
        api_key=GEMINI_API_KEY,
        model=GEMINI_MODEL,
        temperature=temperature,
        timeout=60.0,
    )


def generate_answer(question: str, history: list[dict], context: str) -> str:
    try:
        llm = build_gemini_llm(temperature=0.1)
        history_text = "\n".join(
            f"{message.get('role', 'user').title()}: {message.get('content', '')}"
            for message in history[-8:]
            if isinstance(message, dict) and message.get("content")
        )
        prompt = f"""You are RevenueLens AI, a corporate financial and business document analyst.
Answer the user's question using ONLY the retrieved document context below.
Use exact figures, targets, dates, and facts present in the document context.
Preserve Indian Rupee formatting using the ₹ symbol and Indian digit grouping where applicable (e.g., ₹45,00,000).
Do NOT invent numbers or rely on external knowledge outside the provided context.
If the answer cannot be found in the retrieved context, respond clearly with:
'I could not find that information in the uploaded documents.'
Keep the answer concise, structured, and professional.

Conversation so far:
{history_text or 'No prior messages.'}

Retrieved document context:
{context}

User question:
{question}

Answer:"""
        response = llm.invoke(prompt)
        content = response.content if isinstance(response.content, str) else str(response.content)
        return content.strip()
    except HTTPException:
        raise
    except Exception as exc:
        logger.exception("Gemini generation failed: %s", exc)
        raise HTTPException(
            status_code=502,
            detail=f"Gemini answer generation failed: {exc}",
        )


@app.post("/chat")
def chat(
    request: ChatRequest,
    x_revenuelens_service_token: Optional[str] = Header(default=None, alias="X-Revenuelens-Service-Token"),
    x_revenuelens_user_id: Optional[str] = Header(default=None, alias="X-Revenuelens-User-Id"),
    x_revenuelens_business_id: Optional[str] = Header(default=None, alias="X-Revenuelens-Business-Id"),
    x_revenuelens_request_id: Optional[str] = Header(default=None, alias="X-Revenuelens-Request-Id"),
):
    started = time.perf_counter()
    request_id = (x_revenuelens_request_id or "").strip() or str(uuid.uuid4())
    verify_internal_token(x_revenuelens_service_token)
    user_id = str(request.user_id).strip()
    business_id = str(request.business_id).strip()
    validate_scope(user_id, business_id, x_revenuelens_user_id, x_revenuelens_business_id)

    has_existing_conv = bool(request.conversation_id and str(request.conversation_id).strip())
    conversation_id = str(request.conversation_id).strip() if has_existing_conv else str(uuid.uuid4())

    persisted_history: list[dict] = []
    if has_existing_conv:
        try:
            persisted_history = rag_store.load_scoped_conversation_history(
                conversation_id=conversation_id,
                user_id=user_id,
                business_id=business_id,
                max_messages=8,
                db_path=SQLITE_DATABASE,
            )
        except PermissionError as exc:
            logger.warning(
                "conversation_access_denied request_id=%s conversation_id=%s user_id=%s business_id=%s",
                request_id, conversation_id, user_id, business_id,
            )
            raise HTTPException(status_code=403, detail=str(exc))

    effective_history = (
        persisted_history
        if persisted_history
        else (sanitize_history_items(request.history) if has_existing_conv else [])
    )

    should_use_orchestrator = (
        request.use_orchestrator
        if request.use_orchestrator is not None
        else ENABLE_MULTI_AGENT_ORCHESTRATOR
    )

    if should_use_orchestrator:
        from app.agents import run_orchestrator_workflow

        toolsets = create_agent_toolsets(
            user_id=user_id,
            business_id=business_id,
            business_name=(request.business_name or f"Business #{business_id}"),
            backend_url=SPRING_BACKEND_URL,
            service_token=SERVICE_TOKEN,
            doc_retriever=lambda u, b, q: rag_store.retrieve_scoped_documents(
                u,
                b,
                q,
                vectorstore=get_vectorstore(),
                db_path=SQLITE_DATABASE,
            ),
            doc_lister=lambda u, b: rag_store.list_scoped_documents(
                u,
                b,
                db_path=SQLITE_DATABASE,
            ),
        )

        try:
            final_state = run_orchestrator_workflow(
                llm_factory=lambda: build_gemini_llm(temperature=0.0),
                question=request.question,
                user_id=user_id,
                business_id=business_id,
                business_name=request.business_name,
                conversation_id=conversation_id,
                history=effective_history,
                toolsets=toolsets,
            )
        except ValueError as exc:
            raise HTTPException(status_code=400, detail=str(exc))

        duration_ms = int((time.perf_counter() - started) * 1000)
        selected_agents = (final_state.get("execution_plan") or {}).get("selectedAgents") or []
        tools_called = sorted({
            t
            for out in (final_state.get("agent_outputs") or {}).values()
            if isinstance(out, dict)
            for t in (out.get("toolsCalled") or [])
        })
        exec_status = final_state.get("execution_status", "COMPLETED")

        if exec_status == "FAILED":
            err_msg = redact_secrets("; ".join(final_state.get("errors") or []) or "Multi-agent orchestration failed")
            logger.error(
                "ai_chat_failed request_id=%s conversation_id=%s user_id=%s business_id=%s agents=%s duration_ms=%s error=%s",
                request_id, conversation_id, user_id, business_id, selected_agents, duration_ms, err_msg,
            )
            if "not configured" in err_msg.lower():
                raise HTTPException(status_code=503, detail=err_msg)
            if "timed out" in err_msg.lower():
                raise HTTPException(status_code=504, detail=err_msg)
            if "rate limit" in err_msg.lower() or "429" in err_msg:
                raise HTTPException(status_code=429, detail=err_msg)
            raise HTTPException(status_code=502, detail=err_msg)

        answer = final_state.get("final_answer", "")
        sources = final_state.get("sources") or []
        with db() as connection:
            now = utc_now()
            for role, content, message_sources in (
                ("user", request.question, []),
                ("assistant", answer, sources),
            ):
                connection.execute(
                    "INSERT INTO chat_messages (id,conversation_id,user_id,business_id,role,content,sources,created_at) VALUES (?,?,?,?,?,?,?,?)",
                    (str(uuid.uuid4()), conversation_id, user_id, business_id, role, content, json.dumps(message_sources), now),
                )

        logger.info(
            "ai_chat_completed request_id=%s conversation_id=%s user_id=%s business_id=%s route=MULTI_AGENT intent=%s agents=%s tools=%s status=%s duration_ms=%s",
            request_id, conversation_id, user_id, business_id, final_state.get("intent"), selected_agents, tools_called, exec_status, duration_ms,
        )

        return {
            "conversationId": conversation_id,
            "answer": answer,
            "sources": sources,
            "route": final_state.get("route", "MULTI_AGENT"),
            "trace": final_state.get("trace") or [],
            "intent": final_state.get("intent", "general"),
            "plan": final_state.get("execution_plan") or {},
            "executionStatus": exec_status,
        }

    scope_filter = build_scope_filter(user_id, business_id)

    with db() as connection:
        owned_count = connection.execute(
            "SELECT COUNT(*) FROM documents WHERE user_id=? AND business_id=? AND status='COMPLETED'",
            (user_id, business_id),
        ).fetchone()[0]

    vectorstore = get_vectorstore()
    scoped_vectors = vectorstore._collection.get(where=scope_filter, include=[])
    scoped_vector_count = len(scoped_vectors.get("ids") or [])

    if owned_count == 0 and scoped_vector_count == 0:
        answer = "I could not find any indexed documents for this business. Please upload a PDF, DOCX, or TXT document first."
        sources = []
    elif owned_count > 0 and scoped_vector_count == 0:
        logger.error("Index mismatch for user=%s business=%s: %s COMPLETED docs in SQLite but 0 vectors in ChromaDB", user_id, business_id, owned_count)
        raise HTTPException(
            status_code=500,
            detail="Indexed vector data for this business is missing in ChromaDB. Please re-upload the document.",
        )
    else:
        try:
            search_k = max(8, min(20, scoped_vector_count))
            matches = vectorstore.similarity_search_with_score(
                request.question,
                k=search_k,
                filter=scope_filter,
            )
        except Exception as exc:
            logger.exception("Vector retrieval failed: %s", exc)
            raise HTTPException(status_code=500, detail=f"Document retrieval failed: {exc}")

        q_lower = request.question.lower()
        is_overview = any(tok in q_lower for tok in ("summarize", "summary", "overview", "highlight", "key point", "takeaway", "about"))
        threshold = 1.80 if is_overview else 1.72
        relevant = [(document, score) for document, score in matches if score <= threshold]

        if not relevant:
            answer = "I could not find that information in the uploaded documents."
            sources = []
        else:
            context_blocks = []
            sources = []
            seen_sources = set()
            for document, _score in relevant[:8]:
                metadata = document.metadata
                file_label = metadata.get("file_name", "Unknown document")
                page_label = str(metadata.get("page_number", "1"))
                cleaned_content = normalize_currency_artifacts(document.page_content)
                context_blocks.append(f"[{file_label} | Page {page_label}]\n{cleaned_content}")
                key = (file_label, page_label)
                if key not in seen_sources:
                    seen_sources.add(key)
                    sources.append({"documentName": file_label, "pageNumber": page_label})

            answer = generate_answer(request.question, effective_history, "\n\n".join(context_blocks))
            if "could not find that information in the uploaded documents" in answer.lower():
                sources = []

    with db() as connection:
        now = utc_now()
        for role, content, message_sources in (
            ("user", request.question, []),
            ("assistant", answer, sources),
        ):
            connection.execute(
                "INSERT INTO chat_messages (id,conversation_id,user_id,business_id,role,content,sources,created_at) VALUES (?,?,?,?,?,?,?,?)",
                (str(uuid.uuid4()), conversation_id, user_id, business_id, role, content, json.dumps(message_sources), now),
            )

    duration_ms = int((time.perf_counter() - started) * 1000)
    logger.info(
        "ai_chat_completed request_id=%s conversation_id=%s user_id=%s business_id=%s route=RAG sources_count=%s duration_ms=%s",
        request_id, conversation_id, user_id, business_id, len(sources), duration_ms,
    )
    return {
        "conversationId": conversation_id,
        "answer": answer,
        "sources": sources,
        "route": "RAG",
        "trace": [],
        "intent": "document",
        "plan": {},
        "executionStatus": "COMPLETED",
    }


@app.get("/chat/history/{conversation_id}")
def chat_history(
    conversation_id: str,
    user_id: str,
    business_id: str,
    x_revenuelens_service_token: Optional[str] = Header(default=None, alias="X-Revenuelens-Service-Token"),
    x_revenuelens_user_id: Optional[str] = Header(default=None, alias="X-Revenuelens-User-Id"),
    x_revenuelens_business_id: Optional[str] = Header(default=None, alias="X-Revenuelens-Business-Id"),
):
    verify_internal_token(x_revenuelens_service_token)
    user_id = str(user_id).strip()
    business_id = str(business_id).strip()
    validate_scope(user_id, business_id, x_revenuelens_user_id, x_revenuelens_business_id)
    with db() as connection:
        owners = connection.execute(
            "SELECT DISTINCT user_id, business_id FROM chat_messages WHERE conversation_id=?",
            (conversation_id,),
        ).fetchall()
        for row in owners:
            if str(row["user_id"]) != str(user_id) or str(row["business_id"]) != str(business_id):
                raise HTTPException(
                    status_code=403,
                    detail="Conversation does not belong to the authenticated user or active business workspace.",
                )
        rows = connection.execute(
            "SELECT role,content,sources,created_at FROM chat_messages WHERE conversation_id=? AND user_id=? AND business_id=? ORDER BY created_at ASC",
            (conversation_id, str(user_id), str(business_id)),
        ).fetchall()

    messages = []
    for row in rows:
        message = dict(row)
        message["sources"] = json.loads(message["sources"])
        messages.append(message)
    return {"conversationId": conversation_id, "messages": messages}


@app.post("/copilot/chat")
def copilot_chat(
    request: CopilotChatRequest,
    x_revenuelens_service_token: Optional[str] = Header(default=None, alias="X-Revenuelens-Service-Token"),
    x_revenuelens_user_id: Optional[str] = Header(default=None, alias="X-Revenuelens-User-Id"),
    x_revenuelens_business_id: Optional[str] = Header(default=None, alias="X-Revenuelens-Business-Id"),
    x_revenuelens_request_id: Optional[str] = Header(default=None, alias="X-Revenuelens-Request-Id"),
):
    started = time.perf_counter()
    request_id = (x_revenuelens_request_id or "").strip() or str(uuid.uuid4())
    verify_internal_token(x_revenuelens_service_token)

    user_id = str(request.user_id).strip()
    if not user_id:
        raise HTTPException(status_code=400, detail="User scope is required")
    if x_revenuelens_user_id and str(x_revenuelens_user_id).strip() != user_id:
        raise HTTPException(status_code=403, detail="User scope mismatch")

    body_business_id = str(request.business_id).strip() if request.business_id else ""
    header_business_id = str(x_revenuelens_business_id).strip() if x_revenuelens_business_id else ""
    if header_business_id and body_business_id != header_business_id:
        raise HTTPException(status_code=403, detail="Business scope mismatch")

    question = (request.question or "").strip()
    if not question:
        raise HTTPException(status_code=400, detail="Message cannot be empty")

    effective_history = sanitize_history_items(request.history, limit=12, max_chars=2500)
    current_page = request.context.current_page.strip() if request.context and request.context.current_page else None
    business_name = request.context.business_name.strip() if request.context and request.context.business_name else None

    try:
        result = execute_copilot_turn(
            question=question,
            user_id=user_id,
            business_id=body_business_id or None,
            business_name=business_name,
            conversation_id=request.conversation_id,
            history=effective_history,
            route_hint=request.route,
            current_page=current_page,
            request_id=request_id,
            backend_url=SPRING_BACKEND_URL,
            service_token=SERVICE_TOKEN,
            llm_factory=lambda: build_gemini_llm(temperature=0.35),
        )
        if not (result.get("answer") or "").strip():
            raise HTTPException(status_code=502, detail="Gemini returned an empty response")
    except HTTPException:
        raise
    except Exception as exc:
        safe_err = redact_secrets(str(exc))
        logger.warning(
            "copilot_chat_failed request_id=%s user_id=%s business_id=%s err=%s",
            request_id, user_id, body_business_id or "none", safe_err,
        )
        raise HTTPException(status_code=502, detail=f"Copilot answer generation failed: {safe_err}")

    duration_ms = int((time.perf_counter() - started) * 1000)
    logger.info(
        "copilot_chat_completed request_id=%s user_id=%s business_id=%s route=%s status=%s duration_ms=%s",
        request_id, user_id, body_business_id or "none", result.get("route"), result.get("executionStatus"), duration_ms,
    )
    return result
