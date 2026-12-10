# RevenueLens AI Analyst Setup

## 1. Prerequisites

- Java 17
- Maven Wrapper
- MySQL
- Node.js and npm
- Python 3.10 or newer
- A Gemini API key

## 2. Create secrets

Create environment variables or use a local `.env` loader for your shell. Do not commit real keys.

Required Spring/FastAPI shared value:

- `RAG_SERVICE_TOKEN`: identical in Spring and FastAPI

Required Gemini value:

- `GEMINI_API_KEY`

Required Spring values:

- `DB_PASSWORD`
- `JWT_SECRET` as a Base64-encoded 256-bit key
- `RAG_SERVICE_URL=http://localhost:8001`
- `RAG_SERVICE_TOKEN=<the shared token>`

PowerShell example:

```powershell
$env:DB_PASSWORD="your-mysql-password"
$env:JWT_SECRET="your-base64-secret"
$env:RAG_SERVICE_URL="http://localhost:8001"
$env:RAG_SERVICE_TOKEN="replace-with-a-long-random-token"
```

## 3. Start FastAPI

```powershell
cd d:\Projects\RevenueLens\revenuelens\rag-service
py -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
copy .env.example .env
# Edit .env and set GEMINI_API_KEY and RAG_SERVICE_TOKEN
uvicorn app.main:app --host 0.0.0.0 --port 8001 --reload
```

## 4. Start Spring Boot

```powershell
cd d:\Projects\RevenueLens\revenuelens
.\mvnw.cmd spring-boot:run
```

The backend runs at `http://localhost:8082`.

## 5. Start React

```powershell
cd d:\Projects\RevenueLens\revenuelens\frontend
npm install
npm start
```

The frontend runs at `http://localhost:3000`.

## 6. Use the feature

1. Register or log in.
2. Create a business under **Businesses**.
3. Open **AI Analyst**.
4. Select the business.
5. Upload PDF, DOCX or TXT documents.
6. Ask document-grounded follow-up questions.

## Isolation model

Spring verifies that a business belongs to the authenticated user before every AI request. FastAPI stores and retrieves embeddings with `user_id` and `business_id` metadata filters. A user cannot list, delete or query another user's documents through the proxy.

## API contracts

- `GET /api/ai/documents?businessId=<id>`
- `POST /api/ai/documents?businessId=<id>` multipart file
- `DELETE /api/ai/documents/<documentId>?businessId=<id>`
- `POST /api/ai/chat` JSON `{ businessId, question, conversationId, history }`

Document and chat operations stay separate from existing RevenueLens numerical analytics APIs.
