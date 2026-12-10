import hashlib
import io
import json
import logging
import os
import re
import sqlite3
import uuid
from datetime import datetime, timezone
from pathlib import Path
from typing import Optional

import chromadb
from chromadb.config import Settings as ChromaSettings
import fitz
from docx import Document as DocxDocument
from dotenv import load_dotenv
from fastapi import FastAPI, File, Form, Header, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from langchain.text_splitter import RecursiveCharacterTextSplitter
from langchain_chroma import Chroma
from langchain_community.embeddings import HuggingFaceEmbeddings
from langchain_core.documents import Document
from pydantic import BaseModel, Field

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
    conversation_id: Optional[str] = None
    history: list[dict] = Field(default_factory=list, max_length=20)


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat()


def db() -> sqlite3.Connection:
    connection = sqlite3.connect(SQLITE_DATABASE)
    connection.row_factory = sqlite3.Row
    return connection


def initialize_database() -> None:
    with db() as connection:
        connection.executescript("""
            CREATE TABLE IF NOT EXISTS documents (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                business_id TEXT NOT NULL,
                file_name TEXT NOT NULL,
                file_type TEXT NOT NULL,
                file_hash TEXT,
                uploaded_at TEXT NOT NULL,
                status TEXT NOT NULL,
                chunk_count INTEGER NOT NULL DEFAULT 0,
                error_message TEXT
            );

            CREATE TABLE IF NOT EXISTS chat_messages (
                id TEXT PRIMARY KEY,
                conversation_id TEXT NOT NULL,
                user_id TEXT NOT NULL,
                business_id TEXT NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                sources TEXT NOT NULL DEFAULT '[]',
                created_at TEXT NOT NULL
            );

            CREATE INDEX IF NOT EXISTS idx_documents_scope ON documents(user_id, business_id);
            CREATE INDEX IF NOT EXISTS idx_chat_scope ON chat_messages(conversation_id, user_id, business_id);
        """)
        existing_cols = {
            row["name"]
            for row in connection.execute("PRAGMA table_info(documents)").fetchall()
        }
        if "file_hash" not in existing_cols:
            connection.execute("ALTER TABLE documents ADD COLUMN file_hash TEXT")
        connection.execute("CREATE INDEX IF NOT EXISTS idx_documents_hash ON documents(user_id, business_id, file_hash)")


initialize_database()

_embeddings = None
_chroma_client = None
_vectorstore = None


def get_embeddings():
    global _embeddings
    if _embeddings is None:
        _embeddings = HuggingFaceEmbeddings(model_name=EMBEDDING_MODEL)
    return _embeddings


def get_chroma_client():
    global _chroma_client
    if _chroma_client is None:
        _chroma_client = chromadb.PersistentClient(
            path=str(CHROMA_DIRECTORY),
            settings=ChromaSettings(anonymized_telemetry=False),
        )
    return _chroma_client


def get_vectorstore() -> Chroma:
    global _vectorstore
    if _vectorstore is None:
        _vectorstore = Chroma(
            client=get_chroma_client(),
            collection_name="revenuelens_documents",
            embedding_function=get_embeddings(),
            persist_directory=str(CHROMA_DIRECTORY),
        )
    return _vectorstore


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


def generate_answer(question: str, history: list[dict], context: str) -> str:
    if not GEMINI_API_KEY:
        raise HTTPException(
            status_code=503,
            detail="Gemini API key is not configured in the RAG service environment.",
        )

    try:
        from langchain_google_genai import ChatGoogleGenerativeAI

        llm = ChatGoogleGenerativeAI(
            model=GEMINI_MODEL,
            google_api_key=GEMINI_API_KEY,
            temperature=0.1,
            transport="rest",
            timeout=30,
        )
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
):
    verify_internal_token(x_revenuelens_service_token)
    user_id = str(request.user_id).strip()
    business_id = str(request.business_id).strip()
    validate_scope(user_id, business_id, x_revenuelens_user_id, x_revenuelens_business_id)

    conversation_id = request.conversation_id or str(uuid.uuid4())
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

            answer = generate_answer(request.question, request.history, "\n\n".join(context_blocks))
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

    return {"conversationId": conversation_id, "answer": answer, "sources": sources, "route": "RAG"}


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
