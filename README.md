# RevenueLens – Business Performance Intelligence & Revenue Analytics Platform

RevenueLens is a full-stack business intelligence platform designed to help businesses monitor revenue, analyze performance, understand customer behavior, and make data-driven decisions.

It combines interactive analytics dashboards, business management tools, financial reporting, and a Retrieval-Augmented Generation (RAG) powered AI Analyst into a unified platform.

The AI Analyst allows users to upload business documents and ask natural-language questions to retrieve meaningful, context-grounded insights.

---

## Key Features

### 1. Business Workspace Management
- Create and manage multiple business workspaces.
- Maintain business-specific products, customers, and transactions.
- Switch between active business workspaces.
- Isolated business data based on authenticated user access.

### 2. Dashboard & Business Analytics
- Revenue and sales performance monitoring.
- Key Performance Indicators (KPIs).
- Monthly revenue trends.
- Product and category performance.
- Regional revenue analysis.
- Customer segmentation and purchasing insights.
- Comparative business performance analysis.

### 3. Product Management
- Add, update, view, and manage products.
- Organize products by category.
- Track product-related business information.

### 4. Customer Management
- Maintain customer records.
- View customer information.
- Analyze customer purchasing behavior.

### 5. Sales & Transaction Management
- Manage sales transactions.
- Associate transactions with products and customers.
- Track revenue performance.
- Support business reporting and analytics.

### 6. Data Import & Reports
- Import business data using CSV files.
- Generate business performance reports.
- Export reports in supported formats.
- Analyze revenue and sales information.

### 7. AI Analyst – Document-Based RAG

RevenueLens includes a document intelligence system powered by Retrieval-Augmented Generation.

**Capabilities:**
- Upload PDF, DOCX, and TXT business documents.
- Extract and process document content.
- Split documents into meaningful text chunks.
- Generate semantic embeddings using Sentence Transformers.
- Store and retrieve document vectors using ChromaDB.
- Retrieve relevant context for user questions.
- Generate context-grounded responses using Google Gemini.
- Display document source references and PDF page information.
- Maintain business-specific document isolation.
- Support document-based summaries and business questions.

**Example questions:**
- What was the total revenue in Q3 2026?
- Which product category generated the highest revenue?
- What was the revenue in the South region?
- Summarize the uploaded business report.
- What are the key business highlights?

The AI Analyst uses uploaded documents as its knowledge source rather than relying on unsupported assumptions.

---

## Technology Stack

| Layer | Technologies |
|---|---|
| Frontend | React.js, JavaScript, HTML, CSS |
| UI & Visualization | Recharts, Lucide React |
| Backend | Java 17, Spring Boot |
| API Communication | REST APIs, Axios |
| Authentication | Spring Security, JWT |
| Database | MySQL |
| AI Service | Python, FastAPI |
| RAG Pipeline | LangChain document utilities / custom retrieval pipeline |
| Embeddings | Sentence Transformers |
| Vector Database | ChromaDB |
| LLM | Google Gemini |
| Document Processing | PyMuPDF, python-docx |
| Version Control | Git, GitHub |

---

## System Architecture

```text
                  RevenueLens
                       |
          +------------+------------+
          |                         |
     React Frontend            Spring Boot
       Port 3000                Port 8082
          |                         |
          |                    REST APIs
          |                         |
          |                    MySQL Database
          |
          +---------- AI Analyst
                           |
                       Spring Proxy
                           |
                       FastAPI
                       Port 8001
                           |
                  Document Processing
                           |
                  Text Chunking
                           |
                  Sentence Transformers
                           |
                       ChromaDB
                           |
                    Relevant Retrieval
                           |
                    Google Gemini
                           |
                   Contextual Response
```

---

## Project Structure

```text
RevenueLens/
│
├── frontend/
│   ├── public/
│   ├── src/
│   ├── package.json
│   └── .env.example
│
├── src/
│   └── main/
│       ├── java/
│       └── resources/
│
├── rag-service/
│   ├── app/
│   ├── data/
│   ├── requirements.txt
│   └── .env.example
│
├── pom.xml
├── .env.example
├── .gitignore
└── README.md
```

---

## Getting Started

### Prerequisites

Install the following before running the application:

- Java 17
- Maven
- Node.js and npm
- Python 3.10+
- MySQL
- Git

### 1. Clone the Repository

```bash
git clone https://github.com/namii07/RevenueLens.git
cd RevenueLens
```

### 2. Configure Environment Variables

Create a local `.env` file in the project root using `.env.example` as a reference.

Configure the following variables:

```env
DB_PASSWORD=your_mysql_password
JWT_SECRET=your_jwt_secret
RAG_SERVICE_URL=http://localhost:8001
RAG_SERVICE_TOKEN=your_shared_service_token
GEMINI_API_KEY=your_gemini_api_key
GEMINI_MODEL=your_configured_gemini_model
```

Configure the matching RAG service credentials in `rag-service/.env` using `rag-service/.env.example`.

Do not commit actual `.env` files, passwords, API keys, or secret tokens to GitHub.

### 3. Set Up MySQL

Start MySQL and create the database:

```sql
CREATE DATABASE revenuelens;
```

Ensure the database credentials match your local environment configuration.

### 4. Start the Backend

Open a terminal in the project root:

```bash
mvn spring-boot:run "-Dmaven.repo.local=C:\maven-test-repo"
```

Backend URL:

```text
http://localhost:8082
```

### 5. Start the Frontend

Open another terminal:

```bash
cd frontend
npm install
npm start
```

Frontend URL:

```text
http://localhost:3000
```

Configure `frontend/.env` using `frontend/.env.example`.

### 6. Start the RAG Service

Open another terminal:

```bash
cd rag-service
python -m venv .venv
```

Activate the environment on Windows:

```powershell
.\.venv\Scripts\Activate.ps1
```

Install dependencies:

```bash
pip install -r requirements.txt
```

Start the service:

```bash
uvicorn app.main:app --host 0.0.0.0 --port 8001 --reload
```

RAG service URL:

```text
http://localhost:8001
```

Health check:

```text
http://localhost:8001/health
```

---

## Application Workflow

1. Register or log in to RevenueLens.
2. Create a business workspace.
3. Add products, customers, and sales transactions.
4. Explore the dashboard and analytics.
5. Import business data and generate reports.
6. Open AI Analyst.
7. Upload business documents.
8. Ask questions about the uploaded documents.
9. Review generated answers and their source references.

---

## Security Considerations

- JWT-based authentication.
- Business-specific data access.
- User and business isolation in document retrieval.
- Backend-mediated communication with the RAG service.
- Environment-based secret configuration.
- Sensitive credentials excluded from version control.

---

## Future Enhancements

- Advanced revenue forecasting.
- Predictive customer analytics.
- Automated business recommendations.
- Multi-document comparative analysis.
- More advanced anomaly detection.
- Scheduled business performance reports.
- Expanded integrations with external business platforms.

---

## Author

**Namisha Dhanaraj**

B.Tech – Computer Science and Business Systems

GitHub: [@namii07](https://github.com/namii07)

---

## License

This project is developed for educational and portfolio purposes.
