from contextlib import contextmanager
import os
from pathlib import Path
import re
import sqlite3
from typing import Any, Optional

import chromadb
from chromadb.config import Settings as ChromaSettings
from dotenv import load_dotenv
from langchain_chroma import Chroma
from langchain_community.embeddings import HuggingFaceEmbeddings

load_dotenv(Path(__file__).resolve().parent.parent / ".env", override=True)

BASE_DIR = Path(__file__).resolve().parent.parent
CHROMA_DIRECTORY = Path(os.getenv("CHROMA_PERSIST_DIRECTORY", "./data/chroma"))
SQLITE_DATABASE = Path(os.getenv("SQLITE_DATABASE", "./data/rag.sqlite3"))
if not CHROMA_DIRECTORY.is_absolute():
    CHROMA_DIRECTORY = BASE_DIR / CHROMA_DIRECTORY
if not SQLITE_DATABASE.is_absolute():
    SQLITE_DATABASE = BASE_DIR / SQLITE_DATABASE

CHROMA_DIRECTORY.mkdir(parents=True, exist_ok=True)
SQLITE_DATABASE.parent.mkdir(parents=True, exist_ok=True)

EMBEDDING_MODEL = os.getenv("EMBEDDING_MODEL", "sentence-transformers/all-MiniLM-L6-v2")

_embeddings = None
_chroma_client = None
_vectorstore = None


@contextmanager
def db(db_path: Optional[Path] = None):
    target_path = db_path or SQLITE_DATABASE
    connection = sqlite3.connect(target_path)
    connection.row_factory = sqlite3.Row
    try:
        with connection:
            yield connection
    finally:
        connection.close()


def initialize_database(db_path: Optional[Path] = None) -> None:
    with db(db_path) as connection:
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
        connection.execute(
            "CREATE INDEX IF NOT EXISTS idx_documents_hash ON documents(user_id, business_id, file_hash)"
        )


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


def normalize_currency_artifacts(text: str) -> str:
    # Fix PDF font-encoding artifact where ₹ extracts as 'I' before Indian-grouped amounts
    return re.sub(r"(?<![A-Za-z0-9])I(?=\d{1,3}(?:,\d{2,3})+(?:\.\d+)?)", "₹", text)


def build_scope_filter(user_id: str, business_id: str) -> dict[str, Any]:
    return {
        "$and": [
            {"user_id": str(user_id).strip()},
            {"business_id": str(business_id).strip()},
        ]
    }


def delete_document_vectors(
    document_id: str,
    user_id: str,
    business_id: str,
    vectorstore: Optional[Chroma] = None,
) -> int:
    store = vectorstore or get_vectorstore()
    where_filter = {
        "$and": [
            {"document_id": str(document_id)},
            {"user_id": str(user_id)},
            {"business_id": str(business_id)},
        ]
    }
    existing = store._collection.get(where=where_filter)
    ids = existing.get("ids") or []
    if ids:
        store.delete(ids=ids)
    return len(ids)


def list_scoped_documents(
    user_id: str,
    business_id: str,
    db_path: Optional[Path] = None,
) -> list[dict[str, Any]]:
    with db(db_path) as connection:
        rows = connection.execute(
            "SELECT id, file_name, file_type, uploaded_at, status, chunk_count "
            "FROM documents WHERE user_id=? AND business_id=? ORDER BY uploaded_at DESC",
            (str(user_id).strip(), str(business_id).strip()),
        ).fetchall()
    return [dict(row) for row in rows]


def retrieve_scoped_documents(
    user_id: str,
    business_id: str,
    query: str,
    *,
    max_chunks: int = 8,
    vectorstore: Optional[Chroma] = None,
    db_path: Optional[Path] = None,
) -> dict[str, Any]:
    """Retrieve matching ChromaDB document chunks strictly isolated by user_id and business_id."""
    clean_user = str(user_id).strip()
    clean_biz = str(business_id).strip()
    scope_filter = build_scope_filter(clean_user, clean_biz)

    with db(db_path) as connection:
        owned_count = connection.execute(
            "SELECT COUNT(*) FROM documents WHERE user_id=? AND business_id=? AND status='COMPLETED'",
            (clean_user, clean_biz),
        ).fetchone()[0]

    store = vectorstore or get_vectorstore()
    scoped_vectors = store._collection.get(where=scope_filter, include=[])
    scoped_vector_count = len(scoped_vectors.get("ids") or [])

    if owned_count == 0 and scoped_vector_count == 0:
        return {
            "indexedDocuments": 0,
            "chunks": [],
            "sources": [],
            "message": "No indexed documents exist for this business.",
        }
    if owned_count > 0 and scoped_vector_count == 0:
        return {
            "indexedDocuments": owned_count,
            "chunks": [],
            "sources": [],
            "error": "Indexed vector data for this business is missing in ChromaDB. Please re-upload the document.",
        }

    search_k = max(8, min(20, scoped_vector_count))
    matches = store.similarity_search_with_score(query, k=search_k, filter=scope_filter)

    q_lower = (query or "").lower()
    is_overview = any(
        tok in q_lower
        for tok in ("summarize", "summary", "overview", "highlight", "key point", "takeaway", "about", "report")
    )
    threshold = 1.80 if is_overview else 1.72
    relevant = [(doc, score) for doc, score in matches if score <= threshold]

    chunks = []
    sources = []
    seen_sources = set()
    for doc, score in relevant[:max_chunks]:
        meta = doc.metadata or {}
        file_label = str(meta.get("file_name", "Unknown document"))
        page_label = str(meta.get("page_number", "1"))
        content = normalize_currency_artifacts(doc.page_content)
        chunks.append(
            {
                "documentName": file_label,
                "pageNumber": page_label,
                "score": round(float(score), 4),
                "content": content,
            }
        )
        key = (file_label, page_label)
        if key not in seen_sources:
            seen_sources.add(key)
            sources.append({"documentName": file_label, "pageNumber": page_label})

    return {
        "indexedDocuments": owned_count,
        "chunks": chunks,
        "sources": sources,
        "message": (
            f"Retrieved {len(chunks)} relevant excerpt(s)."
            if chunks
            else "No relevant passages found matching that query in the indexed documents."
        ),
    }


def load_scoped_conversation_history(
    *,
    conversation_id: str,
    user_id: str,
    business_id: str,
    max_messages: int = 8,
    max_chars_per_message: int = 800,
    db_path: Optional[Path] = None,
) -> list[dict[str, Any]]:
    """
    Verify conversation ownership and load bounded recent history from SQLite.
    Raises PermissionError if the conversation_id already belongs to another user or business.
    """
    clean_conv = str(conversation_id).strip()
    clean_user = str(user_id).strip()
    clean_biz = str(business_id).strip()

    with db(db_path) as connection:
        owners = connection.execute(
            "SELECT DISTINCT user_id, business_id FROM chat_messages WHERE conversation_id=?",
            (clean_conv,),
        ).fetchall()

        for row in owners:
            if str(row["user_id"]) != clean_user or str(row["business_id"]) != clean_biz:
                raise PermissionError(
                    "Conversation does not belong to the authenticated user or active business workspace."
                )

        rows = connection.execute(
            "SELECT role, content, created_at FROM chat_messages "
            "WHERE conversation_id=? AND user_id=? AND business_id=? "
            "ORDER BY created_at DESC LIMIT ?",
            (clean_conv, clean_user, clean_biz, max_messages),
        ).fetchall()

    bounded: list[dict[str, Any]] = []
    for row in reversed(rows):
        content = str(row["content"] or "").strip()
        if len(content) > max_chars_per_message:
            content = content[:max_chars_per_message] + "..."
        bounded.append({"role": row["role"], "content": content})
    return bounded
