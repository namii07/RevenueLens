# RevenueLens
### Business Intelligence, Revenue Analytics & Agentic AI Platform

**RevenueLens** is an AI-powered business intelligence and revenue analytics platform designed to help businesses understand their financial performance, discover actionable insights, monitor operational trends, and make data-driven decisions.

It combines a modern full-stack application with real-time business analytics, document-based Retrieval-Augmented Generation (RAG), and a LangGraph-powered multi-agent AI system.

Rather than simply displaying business metrics, RevenueLens enables users to interact with their business data through **RevenueLens Copilot** — an intelligent assistant capable of answering general questions, analyzing live business information, researching uploaded documents, generating forecasts, identifying anomalies, and preparing business reports.

---

## Table of Contents

- [Project Overview](#project-overview)
- [Key Features](#key-features)
- [RevenueLens Copilot](#revenuelens-copilot)
- [AI and RAG Architecture](#ai-and-rag-architecture)
- [Business Intelligence](#business-intelligence)
- [Technology Stack](#technology-stack)
- [System Architecture](#system-architecture)
- [Project Structure](#project-structure)
- [Database Design](#database-design)
- [Getting Started](#getting-started)
- [Environment Configuration](#environment-configuration)
- [Running the Application](#running-the-application)
- [API Architecture](#api-architecture)
- [Security and Data Isolation](#security-and-data-isolation)
- [Testing](#testing)
- [Future Enhancements](#future-enhancements)
- [Author](#author)

---

## Project Overview

Businesses generate large volumes of sales, customer, product, and financial information. However, converting this information into meaningful business decisions often requires manual analysis, multiple reporting tools, and significant effort.

RevenueLens addresses this challenge through a centralized platform that combines:

- Business data management.
- Revenue and profitability analytics.
- Product and customer intelligence.
- Regional performance analysis.
- Revenue forecasting.
- Anomaly detection.
- Document intelligence through RAG.
- Multi-agent AI orchestration.
- Automated business reporting.

The platform provides a unified workspace where users can manage business information, explore performance metrics, upload business documents, and communicate with an AI assistant that understands both general business concepts and the user's authorized business context.

### Core Objective

To transform raw business data into understandable insights and actionable recommendations through integrated analytics and agentic AI.

---

## Key Features

### 1. Business Workspace Management

- Secure user registration and authentication.
- JWT-based authentication and authorization.
- Multiple business workspaces.
- Active business context management.
- Business-specific products, customers, and transactions.
- Workspace-level data isolation.

### 2. Product Management

- Create, view, update, and manage products.
- Maintain product categories and pricing.
- Track available inventory.
- Monitor low-stock products.
- Analyze product-level revenue and sales performance.

### 3. Customer Management

- Maintain individual and business customer records.
- Manage customer information and identifiers.
- Analyze customer purchasing patterns.
- Identify high-value customers.
- Understand customer contribution to revenue.

### 4. Sales and Transaction Management

- Manage business sales transactions.
- Track transaction dates, quantities, and prices.
- Maintain transaction statuses and payment methods.
- Associate transactions with products and customers.
- Analyze completed, pending, and cancelled transactions.

### 5. Data Import Management

Import business information using CSV files.

Supported import categories:

- Products.
- Customers.
- Sales Transactions.

Import functionality includes:

- CSV structure validation.
- Required field validation.
- Product and customer reference resolution.
- Business-level ownership checks.
- Row-level import error reporting.
- Import status tracking.

### 6. Business Intelligence Dashboard

The dashboard provides a centralized view of important business metrics, including:

- Total revenue.
- Gross profit and profitability metrics.
- Transaction statistics.
- Revenue trends.
- Product performance.
- Customer insights.
- Regional performance.
- Business growth indicators.

### 7. Advanced Analytics

RevenueLens provides multiple analytical perspectives:

| Analytics Module | Purpose |
|---|---|
| Revenue Analytics | Understand revenue generation and growth |
| Product Analytics | Evaluate product sales and profitability |
| Customer Analytics | Analyze purchasing behavior and customer segments |
| Regional Analytics | Compare geographical sales performance |
| Transaction Analytics | Understand transaction status and patterns |
| Trend Analysis | Identify historical business trends |
| Comparative Analytics | Compare business performance across periods |
| Forecasting | Estimate future revenue using historical data |
| Anomaly Detection | Identify unusual business patterns |

### 8. Business Reports

Generate business reports to support operational reviews and management decisions.

Supported report formats include:

- PDF.
- Excel.
- CSV.

Reports can present relevant business metrics, comparisons, and analytical findings.

---

## RevenueLens Copilot

**RevenueLens Copilot** is the integrated AI assistant available throughout the application.

It provides a conversational interface for interacting with general knowledge, business information, uploaded documents, and analytical capabilities without requiring users to navigate through multiple modules.

### General-Purpose AI

Copilot supports general questions beyond the user's business database.

Examples include:

- Understanding revenue and profitability concepts.
- Explaining financial KPIs.
- Discussing business strategies.
- Understanding customer acquisition cost and customer lifetime value.
- Programming and technical questions.
- General knowledge and writing assistance.

General questions are handled without unnecessarily invoking business analytics tools.

### Context-Aware Business Intelligence

For business-related requests, Copilot can use the authenticated user's active business context and relevant application information.

It can:

- Retrieve live business metrics.
- Analyze revenue trends.
- Investigate product performance.
- Understand customer purchasing patterns.
- Compare regional performance.
- Identify business risks.
- Generate business recommendations.

### Intelligent Request Routing

Copilot classifies incoming requests and routes them to the appropriate processing workflow.

| Request Type | Processing |
|---|---|
| GENERAL_CHAT | General-purpose AI responses |
| BUSINESS_ANALYTICS | Live business data analysis |
| DOCUMENT_QUERY | Uploaded document retrieval |
| FORECASTING | Historical data-based forecasting |
| ANOMALY_DETECTION | Unusual business pattern detection |
| ACTION_REQUEST | Report and action preparation |
| MIXED_QUERY | Combined general, business, and document intelligence |

This avoids executing unnecessary database or document retrieval operations for unrelated general questions.

### Business Pulse

Business Pulse provides business-specific alerts and insights derived from available business information.

It is designed to highlight:

- Significant revenue changes.
- Unusual transaction patterns.
- Pending and cancelled transaction risks.
- Low inventory.
- Declining product performance.
- Inactive customer patterns.
- Regional performance opportunities.

Insights are prioritized to help users identify areas requiring attention.

### Rich AI Responses

Copilot supports structured responses containing:

- KPI cards.
- Analytical charts.
- Evidence indicators.
- Source references.
- Report download options.
- Business recommendations.
- Formatted explanations and code blocks.

Conversation history enables users to continue previous discussions.

---

## AI and RAG Architecture

RevenueLens incorporates a dedicated Python-based AI service built using **FastAPI**.

The AI service combines document retrieval, language model generation, business intelligence tools, and multi-agent orchestration.

### Retrieval-Augmented Generation (RAG)

The document intelligence pipeline allows users to upload business documents and ask questions based on their contents.

Supported document formats:

- PDF.
- DOCX.
- TXT.

#### RAG Processing Pipeline

1. **Document Upload:** Users upload business documents through the application.
2. **Text Extraction:** Text is extracted from the uploaded document.
3. **Text Chunking:** Extracted content is divided into smaller chunks.
4. **Embedding Generation:** Sentence Transformers generate vector embeddings.
5. **Vector Storage:** Embeddings and associated metadata are stored in ChromaDB.
6. **Semantic Retrieval:** Relevant document chunks are retrieved based on the user's question.
7. **Context Construction:** Retrieved content is provided as context to the language model.
8. **Response Generation:** Google Gemini generates a context-aware response.
9. **Source Attribution:** Relevant document references and page information are returned where available.

#### RAG Technologies

| Component | Technology |
|---|---|
| API Framework | FastAPI |
| Embedding Model | Sentence Transformers |
| Vector Database | ChromaDB |
| Language Model | Google Gemini |
| Document Processing | PDF, DOCX, TXT |
| Backend Integration | Spring Boot REST APIs |

The retrieval layer uses user and business metadata to maintain document-level isolation.

---

## Agentic AI and Multi-Agent Orchestration

RevenueLens extends conventional question-answering through a LangGraph-powered multi-agent architecture.

Instead of relying on one generic response-generation workflow, requests can be routed to specialized agents based on their requirements.

### Agent Architecture

| Agent / Specialist | Responsibility |
|---|---|
| Orchestrator | Coordinates the request and agent execution |
| Revenue Analyst | Analyzes revenue metrics and trends |
| Product Intelligence | Evaluates product performance and categories |
| Customer Intelligence | Analyzes customer behavior and segments |
| Regional Intelligence | Examines regional performance |
| Strategy Advisor | Provides forecasting, anomaly insights, and business recommendations |
| Document Research | Retrieves relevant information from uploaded documents |
| Action Agent | Handles supported report preparation workflows |

### Agentic Execution Workflow

1. Receive the user's request.
2. Classify the request and determine its required capabilities.
3. Select the relevant specialist agents.
4. Execute appropriate tools through controlled server-side functions.
5. Inspect structured tool results.
6. Pass relevant information between agents.
7. Synthesize evidence-based findings.
8. Return the response with relevant visualizations, sources, and evidence indicators.

### Tool-Based Intelligence

The agent system uses defined business tools to retrieve and analyze information.

Examples include:

- Revenue summary retrieval.
- Monthly revenue trend analysis.
- Revenue period comparison.
- Transaction status analysis.
- Product performance analysis.
- Customer segmentation.
- Regional performance analysis.
- Document search.
- Revenue forecasting.
- Business anomaly detection.
- Business Pulse retrieval.
- Report preparation.

The system is designed to use actual tool results rather than relying solely on language model assumptions.

---

## Technology Stack

### Frontend

| Technology | Usage |
|---|---|
| React.js | Frontend application |
| JavaScript | Application logic |
| CSS | Responsive interface styling |
| React Router | Client-side navigation |
| Axios | API communication |
| Recharts | Business analytics visualizations |
| Lucide React | Interface icons |

### Backend

| Technology | Usage |
|---|---|
| Java 17 | Backend programming language |
| Spring Boot | Main backend framework |
| Spring Security | Authentication and authorization |
| JWT | Secure authentication |
| Spring Data JPA | Database persistence |
| REST APIs | Frontend and service integration |
| Maven | Dependency and build management |
| MySQL | Relational database |

### AI and Machine Learning

| Technology | Usage |
|---|---|
| Python | AI service development |
| FastAPI | AI service API framework |
| Google Gemini | Language model generation |
| LangGraph | Multi-agent orchestration |
| Sentence Transformers | Text embeddings |
| ChromaDB | Vector storage and retrieval |
| NumPy | Numerical operations |
| Pandas | Data processing |
| Scikit-learn | Statistical and machine learning utilities |

### Development and Deployment Tools

- Git and GitHub.
- Visual Studio Code.
- Postman.
- MySQL Workbench.
- Node.js and npm.
- Maven.

---

## System Architecture

RevenueLens follows a modular architecture that separates the frontend, core backend, database, and AI processing service.

```mermaid
flowchart TB
    U[User] --> FE[React Frontend]

    FE --> SB[Spring Boot Backend]

    SB --> AUTH[JWT Authentication]
    SB --> API[Business REST APIs]
    SB --> DB[(MySQL Database)]

    SB --> RAG[FastAPI AI Service]

    RAG --> ROUTER[Request Router]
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
    FE --> U
```

### Service Responsibilities

**React Frontend**
- User interface and navigation.
- Business workspace interaction.
- Dashboard and analytics visualization.
- Data imports and report access.
- RevenueLens Copilot interface.

**Spring Boot Backend**
- User authentication and authorization.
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
- Other persistent application data.

**ChromaDB**
- Document embeddings.
- Semantic document retrieval.
- Business-scoped document metadata.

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
│   │   │   ├── dashboard/
│   │   │   ├── layout/
│   │   │   └── ...
│   │   ├── context/
│   │   ├── services/
│   │   ├── utils/
│   │   ├── App.js
│   │   └── index.js
│   └── package.json
│
├── rag-service/
│   ├── app/
│   │   ├── agents/
│   │   ├── ...
│   │   ├── copilot_agent.py
│   │   ├── tools.py
│   │   └── main.py
│   ├── tests/
│   ├── data/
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

The database supports business workspace isolation and structured relationships between application entities.

### Core Data Domains

| Domain | Description |
|---|---|
| Users | Authentication and user information |
| Businesses | Business workspace records |
| Products | Product details, categories, prices, and inventory |
| Customers | Individual and business customer information |
| Sales Transactions | Sales records and transaction attributes |
| Copilot Conversations | Persistent AI conversation history |
| Copilot Messages | Individual conversation messages and metadata |

The AI document retrieval layer uses ChromaDB separately from the relational database.

---

## Getting Started

Follow the steps below to run RevenueLens locally.

### Prerequisites

Install the following:

- Java Development Kit 17.
- Maven.
- Node.js and npm.
- Python 3.10 or compatible project-supported version.
- MySQL Server.
- Git.

### 1. Clone the Repository

```bash
git clone https://github.com/namii07/RevenueLens.git
cd RevenueLens
```

### 2. Configure MySQL

Create the database:

```sql
CREATE DATABASE revenuelens;
```

Ensure that your MySQL server is running and that your database user has the required permissions.

### 3. Configure Environment Variables

Create a local `.env` file in the project root using `.env.example` as a reference.

Also create `rag-service/.env` using `rag-service/.env.example`.

Configure your local values for:

- MySQL database credentials.
- JWT signing secret.
- Gemini API key.
- AI service URL.
- Internal AI service authentication token.
- Other variables required by the application.

**Never commit `.env` files, database passwords, API keys, or signing secrets to GitHub.**

Use the actual variable names specified in the example environment files.

### 4. Set Up the Frontend

```bash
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

## Running the Application

RevenueLens consists of three independently running services.

Open three separate terminals.

### Terminal 1 — FastAPI AI Service

```powershell
cd D:\Projects\RevenueLens\revenuelens\rag-service

.\.venv\Scripts\Activate.ps1

uvicorn app.main:app --host 0.0.0.0 --port 8001
```

AI service:

```text
http://localhost:8001
```

### Terminal 2 — Spring Boot Backend

```powershell
cd D:\Projects\RevenueLens\revenuelens

mvn spring-boot:run "-Dmaven.repo.local=C:\maven-test-repo"
```

Backend:

```text
http://localhost:8082
```

### Terminal 3 — React Frontend

```powershell
cd D:\Projects\RevenueLens\revenuelens\frontend

npm start
```

Frontend:

```text
http://localhost:3000
```

Once all services are running, open the frontend and register or sign in to access RevenueLens.

---

## API Architecture

The application uses REST-based communication between its frontend and backend services.

### Core Backend API Areas

| API Area | Responsibility |
|---|---|
| Authentication | Registration, login, and authentication |
| Businesses | Workspace management |
| Products | Product operations |
| Customers | Customer operations |
| Transactions | Sales transaction management |
| Imports | CSV data imports |
| Dashboard | Business KPI retrieval |
| Analytics | Business performance analysis |
| Reports | Business report generation |
| Copilot | AI conversation and history management |
| Internal Analytics | Controlled internal AI analytics operations |

### AI Service

The FastAPI service exposes endpoints for AI processing, document operations, and Copilot workflows.

The main backend communicates with the AI service through controlled service-to-service requests.

For API exploration, check the FastAPI documentation when the service is running:

```text
http://localhost:8001/docs
```

---

## Security and Data Isolation

Security is an important part of RevenueLens because business analytics and uploaded documents may contain sensitive information.

The platform incorporates:

- JWT-based authentication.
- Spring Security authorization.
- Server-side identity resolution.
- Business ownership validation.
- Business-scoped data access.
- User and business metadata filters for document retrieval.
- Controlled internal AI service communication.
- Restricted business intelligence tool execution.
- Protection against cross-user and cross-business data access.
- Conversation-to-business context validation.

The AI system is designed to use predefined tools rather than granting the language model unrestricted database access.

Consequential operations are subject to controlled authorization and confirmation workflows.

---

## Testing

RevenueLens includes testing across its frontend, backend, and AI service.

### Frontend Testing

```bash
cd frontend
npm test
```

### Backend Testing

```bash
mvn test
```

### AI Service Testing

```bash
cd rag-service
pytest -q
```

Testing should cover:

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
- More comprehensive financial analytics.
- Customizable business KPI dashboards.
- Advanced customer churn prediction.
- Automated scheduled business reports.
- Enhanced data visualization.
- Additional document formats.
- Business benchmarking.
- More extensive automated integration testing.

---

## Author

**Namisha Dhanaraj**

GitHub: [namii07](https://github.com/namii07)

---

## Project Summary

RevenueLens brings together full-stack development, business intelligence, document intelligence, and agentic AI into a unified business analytics platform.

By integrating React, Spring Boot, FastAPI, MySQL, Google Gemini, ChromaDB, Sentence Transformers, and LangGraph, the platform aims to make business data more accessible, understandable, and actionable.

**RevenueLens — Turning Business Data into Intelligent Decisions.**
