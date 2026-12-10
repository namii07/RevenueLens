# RevenueLens RAG Service

FastAPI service for document ingestion, isolated retrieval and Gemini answer generation.

## Run

```powershell
cd d:\Projects\RevenueLens\revenuelens\rag-service
py -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
copy .env.example .env
uvicorn app.main:app --host 0.0.0.0 --port 8001 --reload
```

Set `GEMINI_API_KEY` and a strong shared `RAG_SERVICE_TOKEN` in `.env`. The Spring backend must use the same token.

The service stores documents and chat records in SQLite and vector embeddings in persistent ChromaDB under `rag-service/data/`.

## API

All mutating/listing routes require `X-Revenuelens-Service-Token` and user/business scope headers or form fields. The React application must call these operations through Spring Boot; FastAPI is not exposed to browsers.

- `GET /health`
- `POST /documents/upload` multipart: `file`, `user_id`, `business_id`
- `GET /documents?user_id=<id>&business_id=<id>`
- `DELETE /documents/<document_id>?user_id=<id>&business_id=<id>`
- `POST /chat` JSON: `user_id`, `business_id`, `question`, optional `conversation_id`, optional `history`
- `GET /chat/history/<conversation_id>?user_id=<id>&business_id=<id>`
