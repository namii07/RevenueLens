# RevenueLens
### Business Performance Intelligence & AI Analytics Platform

RevenueLens is a full-stack, multi-tenant Business Intelligence and Revenue Analytics platform designed to help businesses monitor financial performance, analyze operational trends, understand customer behavior, and make data-driven decisions.

The platform combines real-time MySQL-backed business analytics, product and customer management, CSV data imports, financial reporting, Retrieval-Augmented Generation (RAG), and a LangGraph-powered multi-agent AI system.

At its core is **RevenueLens Copilot** — an embedded AI assistant that combines general-purpose AI capabilities with business intelligence, document research, forecasting, anomaly detection, and report generation.

RevenueLens transforms business data into meaningful insights through an integrated platform built with React, Spring Boot, FastAPI, Google Gemini, ChromaDB, and LangGraph.

---

## Table of Contents

- [Project Overview](#project-overview)
- [Core Features](#core-features)
- [RevenueLens Copilot](#revenuelens-copilot)
- [AI Analyst & Document RAG](#ai-analyst--document-rag)
- [Multi-Agent AI Architecture](#multi-agent-ai-architecture)
- [Business Intelligence & Analytics](#business-intelligence--analytics)
- [Technology Stack](#technology-stack)
- [System Architecture](#system-architecture)
- [Project Structure](#project-structure)
- [Database Design](#database-design)
- [Getting Started](#getting-started)
- [Environment Configuration](#environment-configuration)
- [Running the Application](#running-the-application)
- [API Architecture](#api-architecture)
- [Security & Data Isolation](#security--data-isolation)
- [Testing](#testing)
- [Future Enhancements](#future-enhancements)
- [Author](#author)

---

## Project Overview

Businesses generate large volumes of information through sales transactions, customer interactions, product operations, and financial activities. However, converting this information into actionable insights often requires manual analysis and multiple disconnected tools.

RevenueLens addresses this challenge through a centralized business intelligence platform that integrates:

- Business workspace management.
- Product, customer, and transaction management.
- Revenue and profitability analytics.
- Regional and product performance analysis.
- CSV-based bulk data imports.
- Financial and operational reporting.
- Document-based Retrieval-Augmented Generation.
- Multi-agent AI orchestration.
- Intelligent business forecasting and anomaly detection.
- Conversational AI-powered business assistance.

### Project Objective

To provide businesses with a unified platform that transforms raw operational and financial data into understandable insights, meaningful reports, and actionable business recommendations.

---

## Core Features

### 1. Multi-Workspace Authentication & Business Isolation

- User registration, login, and profile management.
- JWT-based authentication using Spring Security.
- Secure password handling with BCrypt.
- Multiple business workspace creation and management.
- Active business workspace switching.
- Business-specific products, customers, transactions, and analytics.
- Server-side ownership validation and access control.

### 2. Business Intelligence Dashboard

The dashboard provides a centralized overview of business performance using live database information.

Key performance indicators include:

- Total Revenue.
- Gross Profit.
- Profit Margin.
- Average Order Value (AOV).
- Total Orders.
- Active Customers.
- Total Products.

Additional analytical visualizations include:

- Monthly revenue and profit trends.
- Product and category performance.
- Regional revenue distribution.
- Returning customer rate.
- Customer Lifetime Value (CLV).
- Business performance comparisons.

Dashboard metrics support date-range filtering, including:

- All Time.
- This Month.
- Last Month.
- Last 30 Days.
- Last 90 Days.
- This Year.
- Custom Date Range.

### 3. Product Management

- Create, view, update, and delete product records.
- Manage product names, SKUs, categories, prices, and stock.
- Monitor inventory availability.
- Identify low-stock products.
- Analyze product-level sales performance.
- Evaluate product revenue and profitability.

### 4. Customer Management

- Manage individual and business customers.
- Maintain customer contact information.
- Support unique external customer identifiers.
- Analyze purchasing behavior.
- Identify high-value customers.
- Understand customer contribution to revenue.
- Monitor customer activity and retention patterns.

### 5. Sales & Transaction Management

- Create and manage sales transactions.
- Associate transactions with products and customers.
- Track order IDs and transaction dates.
- Maintain quantities, selling prices, and unit costs.
- Track regions and payment methods.
- Monitor Completed, Pending, and Cancelled transactions.
- Analyze transaction-level business performance.

### 6. CSV Data Import Management

RevenueLens supports bulk business data imports through CSV files.

Supported import categories:

- Products.
- Customers.
- Sales Transactions.

Import capabilities include:

- CSV template validation.
- Required field validation.
- Product SKU resolution.
- Customer identifier resolution.
- Case-insensitive matching where supported.
- Business ownership validation.
- Row-level error reporting.
- Import status tracking.
- Import history management.

For successful sales imports, products and customers must already exist in the active business workspace.

**Recommended import order: Products → Customers → Sales Transactions.**

### 7. Financial & Operational Reports

RevenueLens provides downloadable business reports in multiple formats:

- PDF.
- Excel (.xlsx).
- CSV.

Report categories include:

- Revenue Summary.
- Product Performance.
- Customer Performance.
- Regional Performance.
- Full Transaction Reports.

Reports support relevant business filters such as date ranges, categories, products, and regions.

---

## RevenueLens Copilot

**RevenueLens Copilot** is an integrated conversational AI assistant available throughout the authenticated application.

It allows users to interact with general-purpose AI capabilities, business analytics, and uploaded documents through a unified conversational interface.

Rather than requiring users to manually select an AI mode, Copilot intelligently identifies the nature of a request and routes it to the appropriate processing workflow.

### 1. General-Purpose AI

Copilot supports general questions beyond the user's business database.

Examples include:

- Business and financial concepts.
- Revenue and profitability explanations.
- Business strategy discussions.
- Programming and technical questions.
- Coding assistance and debugging.
- Writing and brainstorming.
- General knowledge and explanations.

General-purpose questions are handled without unnecessary business database or document retrieval operations.

### 2. Context-Aware Business Intelligence

For business-related requests, Copilot can use the authenticated user's active business context and relevant application information.

Capabilities include:

- Revenue performance analysis.
- Product intelligence.
- Customer behavior analysis.
- Regional performance analysis.
- Financial KPI explanations.
- Business trend identification.
- Business risk analysis.
- Data-driven recommendations.

### 3. Intelligent Request Classification

Copilot supports seven request routes:

| Route | Responsibility |
|---|---|
| `GENERAL_CHAT` | General-purpose AI conversations |
| `BUSINESS_ANALYTICS` | Live business metrics and analytics |
| `DOCUMENT_QUERY` | Uploaded document retrieval and research |
| `FORECASTING` | Historical data-based revenue forecasting |
| `ANOMALY_DETECTION` | Detection of unusual business patterns |
| `ACTION_REQUEST` | Supported report and action preparation |
| `MIXED_QUERY` | Combined general, business, and document intelligence |

This routing approach helps avoid unnecessary processing and selects relevant capabilities based on the user's request.

### 4. Business Pulse

Business Pulse provides proactive business insights derived from available business information.

It is designed to highlight:

- Significant revenue changes.
- Unusual transaction patterns.
- Pending and cancelled transaction risks.
- Low inventory levels.
- Declining product performance.
- Inactive customer patterns.
- Regional performance opportunities.

Insights are prioritized using business conditions and relevant application page context.

### 5. Interactive AI Experience

RevenueLens Copilot provides an integrated interface with:

- Floating assistant launcher.
- Resizable docked chat panel.
- Expanded full-workspace experience.
- Persistent conversation history.
- New conversation creation.
- Conversation search and management.
- Message regeneration.
- Copy functionality.
- Formatted Markdown responses.
- Syntax-highlighted code blocks.
- KPI cards and analytical visualizations.
- Evidence indicators and source references.
- Report download cards.

---

## AI Analyst & Document RAG

RevenueLens includes a dedicated AI Analyst powered by a Python-based FastAPI service.

The system implements Retrieval-Augmented Generation (RAG) to allow users to upload business documents and ask natural-language questions grounded in their contents.

### Supported Document Formats

- PDF.
- DOCX.
- TXT.

### RAG Processing Pipeline

1. **Document Upload:** Users upload business documents through the application.
2. **Text Extraction:** Document content is extracted using supported document-processing libraries.
3. **Text Chunking:** Extracted content is divided into smaller chunks for retrieval.
4. **Embedding Generation:** Sentence Transformers generate semantic vector embeddings.
5. **Vector Storage:** Embeddings and metadata are stored in ChromaDB.
6. **Semantic Retrieval:** Relevant document chunks are retrieved based on the user's question.
7. **Context Construction:** Retrieved information is supplied to the language model.
8. **Response Generation:** Google Gemini generates context-aware answers.
9. **Source Attribution:** Relevant document references and available page information are returned with responses.

### RAG Technology Stack

| Component | Technology |
|---|---|
| API Framework | FastAPI |
| Programming Language | Python |
| Embedding Model | Sentence Transformers |
| Vector Database | ChromaDB |
| Language Model | Google Gemini |
| Document Processing | PyMuPDF, python-docx |
| Persistent Metadata | SQLite |
| Backend Integration | Spring Boot REST APIs |

### Document Intelligence Capabilities

- Natural-language document querying.
- Business report summarization.
- Financial information extraction.
- Context-aware document research.
- Semantic document retrieval.
- Source and page references.
- User and business-scoped document isolation.

---

## Multi-Agent AI Architecture

RevenueLens incorporates a LangGraph-powered multi-agent architecture to support specialized business analysis and document intelligence.

Instead of relying entirely on one generic response-generation workflow, requests can be routed to specialized agents according to their analytical requirements.

### AI Agent Responsibilities

| Agent / Specialist | Responsibility |
|---|---|
| Orchestrator Agent | Coordinates request processing and agent execution |
| Revenue Analyst Agent | Analyzes revenue metrics and trends |
| Product Intelligence Agent | Evaluates product performance and categories |
| Customer Intelligence Agent | Analyzes customer behavior and segments |
| Regional Intelligence Agent | Examines geographical sales performance |
| Strategy Advisor Agent | Provides forecasting, anomaly insights, and business recommendations |
| Document Research Agent | Retrieves relevant information from uploaded documents |

RevenueLens Copilot also includes an action/report preparation workflow for supported report-generation requests.

### Agent Execution Workflow

1. Receive the user's request.
2. Classify the request and identify the required capabilities.
3. Select the relevant agents and processing workflow.
4. Execute predefined business intelligence or document retrieval tools.
5. Inspect structured tool results.
6. Pass relevant results between agents.
7. Synthesize findings using the available evidence.
8. Return the final response with relevant explanations, visualizations, and source references.

### Tool-Based Intelligence

The agent system uses controlled server-side tools to retrieve and analyze business information.

Examples include:

- Revenue summary retrieval.
- Monthly revenue trend analysis.
- Revenue period comparison.
- Transaction status analysis.
- Product performance analysis.
- Customer analytics and segmentation.
- Customer purchase history.
- Regional performance analysis.
- Document listing and semantic search.
- Historical revenue forecasting.
- Business anomaly detection.
- Business Pulse retrieval.
- Report preparation.

The architecture is designed to use actual tool execution results rather than relying solely on language model assumptions.

---

## Business Intelligence & Analytics

RevenueLens provides multiple analytical capabilities to help users understand different aspects of business performance.

| Analytics Area | Description |
|---|---|
| Revenue Analytics | Understand revenue generation and growth patterns |
| Profitability Analysis | Evaluate gross profit and profit margins |
| Product Analytics | Identify high-performing and underperforming products |
| Customer Analytics | Understand purchasing behavior and customer segments |
| Regional Analytics | Compare geographical sales performance |
| Transaction Analytics | Examine transaction status and patterns |
| Trend Analysis | Identify historical business trends |
| Comparative Analytics | Compare business performance across periods |
| Forecasting | Estimate future revenue using historical data |
| Anomaly Detection | Identify unusual business patterns |

### Forecasting

RevenueLens supports historical revenue-based forecasting using an Ordinary Least Squares (OLS) approach.

The forecasting workflow uses available historical revenue information to estimate future performance and provide analytical context.

### Anomaly Detection

The platform identifies potentially unusual business conditions, including:

- Revenue fluctuations.
- Unusual transaction values.
- Product sales declines.
- Low inventory.
- Pending and cancelled transaction patterns.
- Customer inactivity.
- Regional performance variations.

These insights help users identify business conditions that may require further investigation.

---

## Technology Stack

### Frontend

| Technology | Usage |
|---|---|
| React 19 | Frontend application |
| JavaScript | Application logic |
| CSS | Responsive interface styling |
| React Router | Client-side navigation |
| Axios | API communication |
| Recharts | Business analytics visualizations |
| Lucide React | Interface icons |
| React Markdown | Formatted AI responses |
| React Toastify | Notifications |

### Backend

| Technology | Usage |
|---|---|
| Java 17 | Backend programming language |
| Spring Boot 4.2.0 | Main backend framework |
| Spring Security | Authentication and authorization |
| JWT | Secure authentication |
| BCrypt | Password hashing |
| Spring Data JPA | Database persistence |
| Apache Commons CSV | CSV processing |
| Apache POI | Excel report generation |
| Maven | Dependency and build management |
| REST APIs | Frontend and service integration |

### Database

| Technology | Usage |
|---|---|
| MySQL 8+ | Primary relational database |
| SQLite | Persistent RAG metadata |
| ChromaDB | Vector storage and semantic retrieval |

### AI & Machine Learning

| Technology | Usage |
|---|---|
| Python 3.10+ | AI service development |
| FastAPI | AI service API framework |
| Uvicorn | ASGI server |
| Google Gemini | Language model generation |
| LangGraph | Multi-agent orchestration |
| LangChain Core | Tool and agent abstractions |
| Sentence Transformers | Text embeddings |
| Scikit-learn | Statistical and machine learning utilities |
| NumPy | Numerical operations |
| Pandas | Data processing |
| PyMuPDF | PDF text extraction |
| python-docx | DOCX document processing |

### Development Tools

- Git and GitHub.
- Visual Studio Code.
- Postman.
- MySQL Workbench.
- Node.js and npm.
- Apache Maven.

---

## System Architecture

RevenueLens follows a modular architecture that separates the frontend, core backend, relational database, and AI processing service.

### Architecture Overview

```mermaid
flowchart TB
    USER[User] --> FE[React Frontend]

    FE --> SB[Spring Boot Backend]

    SB --> AUTH[JWT Authentication]
    SB --> API[Business REST APIs]
    SB --> DB[(MySQL Database)]

    SB --> RAG[FastAPI AI Service]

    RAG --> ROUTER[Copilot Request Router]

    ROUTER --> GENERAL[General AI]
    ROUTER --> GRAPH[LangGraph Agent System]

    GRAPH --> TOOLS[Business Intelligence Tools]
    GRAPH --> DOC[Document Research]
    GRAPH --> STRATEGY[Strategy and Forecasting]

    DOC --> EMB[Sentence Transformers]
    EMB --> CHROMA[(ChromaDB)]

    GENERAL --> GEMINI[Google Gemini]
    GRAPH --> GEMINI

    TOOLS --> SB
    RAG --> SB

    SB --> FE
    FE --> USER
```

### Service Responsibilities

**React Frontend**
- User interface and navigation.
- Business workspace interaction.
- Dashboard and analytics visualization.
- Product, customer, and transaction management.
- CSV data imports.
- RevenueLens Copilot interface.

**Spring Boot Backend**
- Authentication and authorization.
- Business workspace management.
- Product, customer, and transaction operations.
- Business analytics APIs.
- Report generation.
- Copilot conversation management.
- Secure communication with the AI service.

**FastAPI AI Service**
- AI request processing.
- Intelligent request classification.
- RAG document processing and retrieval.
- LangGraph multi-agent orchestration.
- Business intelligence tool execution.
- Forecasting and anomaly analysis.
- AI response generation.

**MySQL**
- User and business records.
- Product and customer information.
- Sales transactions.
- Copilot conversations and messages.
- Persistent application data.

**ChromaDB**
- Document embeddings.
- Semantic document retrieval.
- User and business-scoped document metadata.

---

## Project Structure

```text
RevenueLens/
│
├── database/
│   └── schema_verify_and_migrate.sql
│
├── frontend/
│   ├── public/
│   ├── src/
│   │   ├── components/
│   │   │   ├── copilot/
│   │   │   ├── charts/
│   │   │   ├── common/
│   │   │   └── layout/
│   │   ├── context/
│   │   ├── pages/
│   │   ├── services/
│   │   ├── utils/
│   │   ├── App.js
│   │   └── index.js
│   └── package.json
│
├── rag-service/
│   ├── app/
│   │   ├── agents/
│   │   │   ├── state.py
│   │   │   ├── orchestrator.py
│   │   │   ├── specialists.py
│   │   │   └── graph.py
│   │   ├── copilot_agent.py
│   │   ├── gemini_client.py
│   │   ├── rag_store.py
│   │   ├── tools.py
│   │   └── main.py
│   ├── tests/
│   ├── requirements.txt
│   └── .env.example
│
├── src/
│   ├── main/
│   │   ├── java/com/example/revenuelens/
│   │   │   ├── config/
│   │   │   ├── controller/
│   │   │   ├── copilot/
│   │   │   ├── dto/
│   │   │   ├── entity/
│   │   │   ├── exception/
│   │   │   ├── repository/
│   │   │   └── service/
│   │   └── resources/
│   └── test/
│
├── .env.example
├── .gitignore
├── pom.xml
└── README.md
```

---

## Database Design

RevenueLens uses MySQL as its primary relational database.

The database supports multiple business workspaces and maintains structured relationships between application entities.

### Core Data Domains

| Domain | Description |
|---|---|
| Users | Authentication and user information |
| Businesses | Business workspace records |
| Products | Product names, SKUs, categories, prices, and stock |
| Customers | Individual and business customer information |
| Sales Transactions | Sales records and transaction attributes |
| Copilot Conversations | Persistent AI conversation history |
| Copilot Messages | Individual conversation messages and metadata |

The document retrieval layer uses ChromaDB for vector storage and SQLite for persistent RAG metadata.

---

## Getting Started

Follow the steps below to run RevenueLens locally.

### Prerequisites

Install the following:

- Java Development Kit 17.
- Apache Maven.
- Node.js and npm.
- Python 3.10 or a compatible supported version.
- MySQL Server 8+.
- Git.

### 1. Clone the Repository

```bash
git clone https://github.com/namii07/RevenueLens.git

cd RevenueLens
```

### 2. Create the MySQL Database

Open MySQL Workbench or a MySQL terminal and execute:

```sql
CREATE DATABASE IF NOT EXISTS revenuelens;
```

Apply the schema verification and migration script:

```powershell
cmd /c "mysql -h localhost -u root -p revenuelens < database\schema_verify_and_migrate.sql"
```

Replace `root` with your MySQL username if required.

### 3. Configure Environment Variables

Create local environment files using the provided examples:

- Root `.env.example` → `.env`
- `rag-service/.env.example` → `rag-service/.env`

Configure your local values for:

- MySQL database credentials.
- JWT signing secret.
- Gemini API key.
- AI service URL.
- Internal AI service authentication token.
- ChromaDB storage configuration.
- Other required service settings.

Never commit `.env` files, database passwords, API keys, or signing secrets to GitHub.

### 4. Set Up the Frontend

```powershell
cd frontend

npm install
```

### 5. Set Up the Python AI Service

From the project root:

```powershell
cd rag-service

python -m venv .venv

.\.venv\Scripts\Activate.ps1

pip install -r requirements.txt
```

If your environment already uses a virtual environment named `venv`, activate that environment instead.

---

## Environment Configuration

### Root `.env`

Use the variable names provided in the root `.env.example`.

The configuration includes:

```env
DB_PASSWORD=your_mysql_password
JWT_SECRET=your_secure_jwt_secret
RAG_SERVICE_URL=http://localhost:8001
RAG_SERVICE_TOKEN=your_shared_internal_service_token
ENABLE_MULTI_AGENT_ORCHESTRATOR=true
```

### `rag-service/.env`

Use the variable names provided in `rag-service/.env.example`.

The AI service configuration includes:

```env
GEMINI_API_KEY=your_gemini_api_key
GEMINI_MODEL=your_configured_gemini_model
RAG_SERVICE_TOKEN=your_shared_internal_service_token
CHROMA_PERSIST_DIRECTORY=./data/chroma
SQLITE_DATABASE=./data/rag.sqlite3
EMBEDDING_MODEL=sentence-transformers/all-MiniLM-L6-v2
ALLOWED_FILE_TYPES=pdf,docx,txt
MAX_UPLOAD_SIZE_MB=10
CORS_ORIGINS=http://localhost:8082
SPRING_BACKEND_URL=http://localhost:8082
ENABLE_MULTI_AGENT_ORCHESTRATOR=true
```

**Important:** The `RAG_SERVICE_TOKEN` configured in the root `.env` and `rag-service/.env` must match.

Keep all credentials local and out of version control.

---

## Running the Application

RevenueLens consists of three independently running services.

Open three separate PowerShell terminals.

### Terminal 1 — FastAPI AI Service

```powershell
cd D:\Projects\RevenueLens\revenuelens\rag-service

.\.venv\Scripts\Activate.ps1

uvicorn app.main:app --host 0.0.0.0 --port 8001
```

AI Service:

`http://localhost:8001`

FastAPI API Documentation:

`http://localhost:8001/docs`

### Terminal 2 — Spring Boot Backend

```powershell
cd D:\Projects\RevenueLens\revenuelens

mvn spring-boot:run
```

Backend:

`http://localhost:8082`

### Terminal 3 — React Frontend

```powershell
cd D:\Projects\RevenueLens\revenuelens\frontend

npm start
```

Frontend:

`http://localhost:3000`

Once all three services are running, open the frontend in your browser and register or sign in to access RevenueLens.

---

## API Architecture

RevenueLens uses REST-based communication between its frontend and backend services.

### Core Backend API Areas

| API Area | Responsibility |
|---|---|
| Authentication | Registration, login, and authentication |
| Businesses | Business workspace management |
| Products | Product operations |
| Customers | Customer operations |
| Transactions | Sales transaction management |
| Imports | CSV data imports |
| Dashboard | Business KPI retrieval |
| Analytics | Business performance analysis |
| Reports | Business report generation |
| AI Analyst | Document-based AI interactions |
| Copilot | AI conversations and history management |
| Internal Analytics | Controlled internal AI analytics operations |

### FastAPI AI Service

The FastAPI service handles AI processing, document operations, and Copilot workflows.

The main backend communicates with the AI service through controlled service-to-service requests.

Explore the available endpoints through the FastAPI documentation:

`http://localhost:8001/docs`

---

## Security & Data Isolation

RevenueLens incorporates security mechanisms to protect business information and maintain workspace isolation.

Key security considerations include:

- JWT-based authentication.
- Spring Security authorization.
- BCrypt password hashing.
- Server-side identity resolution.
- Business ownership validation.
- Business-scoped database access.
- User and business metadata filters for document retrieval.
- Controlled internal AI service communication.
- Restricted business intelligence tool execution.
- Conversation-to-business context validation.
- Cross-user and cross-business access protection.
- Prompt injection safeguards.
- Confirmation workflows for consequential actions.

The AI system uses predefined business intelligence tools rather than granting the language model unrestricted database access.

---

## Testing

RevenueLens includes testing across the frontend, backend, and AI service.

### Python AI Service Tests

From the `rag-service/` directory:

```powershell
python -m unittest discover -s tests -v
```

### Spring Boot Tests

From the project root:

```powershell
mvn test
```

### React Frontend Tests

From the `frontend/` directory:

```powershell
npm test -- --watchAll=false
```

### React Production Build

```powershell
npm run build
```

Testing areas include:

- Authentication and authorization.
- Business workspace isolation.
- Product and customer management.
- CSV import validation.
- Sales transaction processing.
- Analytics calculations.
- Copilot request routing.
- General AI responses.
- RAG document retrieval.
- Multi-agent tool execution.
- Forecasting and anomaly detection.
- Report generation.
- Error handling and invalid requests.

---

## Future Enhancements

Potential future improvements include:

- Streaming AI responses.
- Advanced forecasting models.
- Enhanced financial analytics.
- Customizable KPI dashboards.
- Customer churn prediction.
- Scheduled automated business reports.
- Advanced business benchmarking.
- Additional document formats.
- Expanded anomaly detection capabilities.
- More comprehensive automated integration testing.

---

## Author

**Namisha Dhanaraj**

GitHub: [namii07](https://github.com/namii07)

---

## RevenueLens

**Turning Business Data into Intelligent Decisions.**

RevenueLens brings together full-stack development, business intelligence, document intelligence, and agentic AI into a unified business analytics platform.

By integrating React, Spring Boot, FastAPI, MySQL, Google Gemini, ChromaDB, Sentence Transformers, and LangGraph, RevenueLens aims to make business information more accessible, understandable, and actionable.
