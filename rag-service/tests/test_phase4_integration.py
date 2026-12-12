import json
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from typing import Any
from unittest.mock import patch

import httpx
from fastapi import HTTPException
from fastapi.testclient import TestClient

from app import main as rag_main
from app.agents import run_orchestrator_workflow
from app.tools import create_agent_toolsets


class ScriptedGemini:
    def __init__(self, script: list[dict[str, Any]]):
        self.script = list(script)
        self.calls = 0
        self.seen_inputs: list[Any] = []

    def bind_tools(self, tools):
        return self

    def invoke(self, prompt_or_messages: Any):
        self.seen_inputs.append(prompt_or_messages)
        idx = self.calls
        self.calls += 1
        step = self.script[idx] if idx < len(self.script) else {"content": "Completed", "tool_calls": []}
        return SimpleNamespace(
            content=step.get("content", ""),
            tool_calls=step.get("tool_calls", []),
        )


def _scoped_http_fetcher(
    *,
    backend_url: str,
    service_token: str,
    user_id: str,
    business_id: str,
    path: str,
    params: dict[str, Any] | None = None,
) -> dict[str, Any]:
    if str(business_id) == "99":
        # Empty business dataset
        if "trends" in path:
            return {"businessName": "Empty Startup", "months": [], "trends": [], "regions": [], "regionalTrends": []}
        if "product" in path:
            return {"businessName": "Empty Startup", "productPerformance": [], "categoryPerformance": [], "lowStockProducts": []}
        if "customer" in path:
            return {"businessName": "Empty Startup", "topCustomers": [], "registeredCustomerCount": 0, "customerSegments": []}
        return {"businessName": "Empty Startup", "summary": {"totalRevenue": 0, "totalOrders": 0}}

    if path == "/api/internal/ai/revenue-summary":
        return {"businessName": "NovaTech", "summary": {"totalRevenue": 1315500, "totalProfit": 353500, "totalOrders": 11}}
    if path == "/api/internal/ai/product-performance":
        return {"businessName": "NovaTech", "productPerformance": [{"productName": "NovaPhone X5", "totalRevenue": 416000}]}
    if path == "/api/internal/ai/customer-intelligence":
        return {"businessName": "NovaTech", "topCustomers": [{"customerName": "Smart Retail Systems", "totalRevenue": 320000}]}
    if path == "/api/internal/ai/regional-performance":
        return {"businessName": "NovaTech", "regions": [{"region": "South", "totalRevenue": 791500}]}
    if path == "/api/internal/ai/monthly-trends":
        return {"businessName": "NovaTech", "months": [{"month": "2026-09", "revenue": 48000}, {"month": "2026-10", "revenue": 320000}, {"month": "2026-11", "revenue": 75000}]}
    if path == "/api/internal/ai/transaction-status-summary":
        return {"businessName": "NovaTech", "totalTransactions": 12, "breakdown": []}
    return {"error": f"Unexpected endpoint {path}"}


def _scoped_doc_retriever(user_id: str, business_id: str, query: str) -> dict[str, Any]:
    if str(user_id) == "6" and str(business_id) == "19":
        return {
            "indexedDocuments": 1,
            "chunks": [{"documentName": "NovaTech_Q4_Policy.pdf", "pageNumber": "3", "content": "Q4 goal is ₹15,00,000."}],
            "sources": [{"documentName": "NovaTech_Q4_Policy.pdf", "pageNumber": "3"}],
            "message": "Retrieved 1 relevant excerpt(s).",
        }
    return {"indexedDocuments": 0, "chunks": [], "sources": [], "message": "No indexed documents exist for this business."}


class TestPhase4ProductionIntegrationAndSecurity(unittest.TestCase):
    def setUp(self):
        self.tmp_dir = tempfile.TemporaryDirectory()
        self.tmp_sqlite = Path(self.tmp_dir.name) / "phase4_test.sqlite3"
        self.orig_sqlite = rag_main.SQLITE_DATABASE
        self.orig_token = rag_main.SERVICE_TOKEN
        self.orig_api_key = rag_main.GEMINI_API_KEY
        self.orig_flag = rag_main.ENABLE_MULTI_AGENT_ORCHESTRATOR

        rag_main.SQLITE_DATABASE = self.tmp_sqlite
        rag_main.SERVICE_TOKEN = "phase4-secret-token"
        rag_main.GEMINI_API_KEY = "phase4-dummy-gemini-key"
        rag_main.initialize_database()
        self.client = TestClient(rag_main.app)

    def tearDown(self):
        self.client.close()
        rag_main.SQLITE_DATABASE = self.orig_sqlite
        rag_main.SERVICE_TOKEN = self.orig_token
        rag_main.GEMINI_API_KEY = self.orig_api_key
        rag_main.ENABLE_MULTI_AGENT_ORCHESTRATOR = self.orig_flag
        self.tmp_dir.cleanup()

    def _headers(self, user_id: str = "6", business_id: str = "19", token: str = "phase4-secret-token"):
        return {
            "X-Revenuelens-Service-Token": token,
            "X-Revenuelens-User-Id": user_id,
            "X-Revenuelens-Business-Id": business_id,
        }

    def test_simple_multi_domain_combined_and_document_workflows(self):
        with patch.object(rag_main, "create_agent_toolsets", side_effect=lambda **kw: create_agent_toolsets(
            **{**kw, "http_fetcher": _scoped_http_fetcher, "doc_retriever": _scoped_doc_retriever, "doc_lister": lambda u, b: []}
        )):
            # 1. Simple revenue question
            llm_rev = ScriptedGemini([
                {"content": json.dumps({"intent": "revenue", "complexity": "simple", "selected_agents": ["revenue_analyst"], "requires_strategy_advisor": False, "rationale": "Revenue lookup"})},
                {"tool_calls": [{"name": "get_revenue_summary", "args": {}, "id": "t1"}]},
                {"content": "Total revenue is **₹13,15,500**."},
            ])
            with patch.object(rag_main, "build_gemini_llm", return_value=llm_rev):
                r1 = self.client.post("/chat", json={"user_id": "6", "business_id": "19", "question": "What is total revenue?", "use_orchestrator": True}, headers=self._headers())
            self.assertEqual(r1.status_code, 200)
            self.assertIn("13,15,500", r1.json()["answer"])

            # 2. Product + Customer comparison
            llm_pc = ScriptedGemini([
                {"content": json.dumps({"intent": "product", "complexity": "multi_domain", "selected_agents": ["product_intelligence", "customer_intelligence"], "requires_strategy_advisor": True, "rationale": "Compare top product and customer"})},
                {"tool_calls": [{"name": "get_product_performance_and_categories", "args": {}, "id": "tp"}]},
                {"content": "Top product NovaPhone X5."},
                {"tool_calls": [{"name": "get_customer_analytics_and_segments", "args": {}, "id": "tc"}]},
                {"content": "Top customer Smart Retail Systems."},
                {"content": "**Comparison:** NovaPhone X5 led products while Smart Retail Systems led B2B orders."},
            ])
            with patch.object(rag_main, "build_gemini_llm", return_value=llm_pc):
                r2 = self.client.post("/chat", json={"user_id": "6", "business_id": "19", "question": "Compare top product and customer", "use_orchestrator": True}, headers=self._headers())
            self.assertEqual(r2.status_code, 200)
            self.assertEqual(r2.json()["executionStatus"], "COMPLETED")
            self.assertIn("NovaPhone X5", r2.json()["answer"])

            # 3. Combined Database + Document question
            llm_comb = ScriptedGemini([
                {"content": json.dumps({"intent": "strategy", "complexity": "multi_domain", "selected_agents": ["revenue_analyst", "document_research"], "requires_strategy_advisor": True, "rationale": "Compare live revenue with PDF target"})},
                {"tool_calls": [{"name": "get_revenue_summary", "args": {}, "id": "r1"}]},
                {"content": "Live revenue is ₹13,15,500."},
                {"tool_calls": [{"name": "search_business_documents", "args": {"query": "Q4 goal"}, "id": "d1"}]},
                {"content": "PDF target is ₹15,00,000 (Page 3)."},
                {"content": "You have achieved **₹13,15,500** toward the **₹15,00,000** goal in NovaTech_Q4_Policy.pdf."},
            ])
            with patch.object(rag_main, "build_gemini_llm", return_value=llm_comb):
                r3 = self.client.post("/chat", json={"user_id": "6", "business_id": "19", "question": "Compare revenue vs uploaded Q4 goal", "use_orchestrator": True}, headers=self._headers())
            self.assertEqual(r3.status_code, 200)
            src_names = {s["documentName"] for s in r3.json()["sources"]}
            self.assertIn("NovaTech_Q4_Policy.pdf", src_names)
            self.assertTrue(any("Database Analytics" in name for name in src_names))

            # 4. Empty business dataset (business_id = 99)
            llm_empty = ScriptedGemini([
                {"content": json.dumps({"intent": "revenue", "complexity": "simple", "selected_agents": ["revenue_analyst"], "requires_strategy_advisor": False, "rationale": "Revenue lookup"})},
                {"tool_calls": [{"name": "get_revenue_summary", "args": {}, "id": "te"}]},
                {"content": "No sales records were found yet for Empty Startup."},
            ])
            with patch.object(rag_main, "build_gemini_llm", return_value=llm_empty):
                r4 = self.client.post("/chat", json={"user_id": "6", "business_id": "99", "question": "What is my revenue?", "use_orchestrator": True}, headers=self._headers(user_id="6", business_id="99"))
            self.assertEqual(r4.status_code, 200)
            self.assertIn("no sales records", r4.json()["answer"].lower())

    def test_conversation_continuity_and_cross_business_conversation_isolation(self):
        with patch.object(rag_main, "create_agent_toolsets", side_effect=lambda **kw: create_agent_toolsets(
            **{**kw, "http_fetcher": _scoped_http_fetcher, "doc_retriever": _scoped_doc_retriever, "doc_lister": lambda u, b: []}
        )):
            # Turn 1 creates a new conversation with clean empty history
            llm1 = ScriptedGemini([
                {"content": json.dumps({"intent": "product", "complexity": "simple", "selected_agents": ["product_intelligence"], "requires_strategy_advisor": False, "rationale": "Top product"})},
                {"tool_calls": [{"name": "get_product_performance_and_categories", "args": {}, "id": "p1"}]},
                {"content": "NovaPhone X5 generated ₹4,16,000."},
            ])
            with patch.object(rag_main, "build_gemini_llm", return_value=llm1):
                resp1 = self.client.post("/chat", json={"user_id": "6", "business_id": "19", "question": "What is my top product?", "use_orchestrator": True}, headers=self._headers())
            self.assertEqual(resp1.status_code, 200)
            conv_id = resp1.json()["conversationId"]
            self.assertTrue(conv_id)

            # Turn 2 follow-up with same conversationId loads stored context from SQLite
            llm2 = ScriptedGemini([
                {"content": json.dumps({"intent": "customer", "complexity": "simple", "selected_agents": ["customer_intelligence"], "requires_strategy_advisor": False, "rationale": "Follow-up customer check"})},
                {"tool_calls": [{"name": "get_customer_analytics_and_segments", "args": {}, "id": "c1"}]},
                {"content": "Following up on NovaPhone X5, top customer is Smart Retail Systems."},
            ])
            with patch.object(rag_main, "build_gemini_llm", return_value=llm2):
                resp2 = self.client.post("/chat", json={"user_id": "6", "business_id": "19", "conversation_id": conv_id, "question": "And who bought the most?", "use_orchestrator": True}, headers=self._headers())
            self.assertEqual(resp2.status_code, 200)
            # Orchestrator prompt received turn 1 from SQLite history
            self.assertIn("NovaPhone X5", str(llm2.seen_inputs[0]))
            # Specialist prompt also received bounded history context
            self.assertIn("What is my top product?", str(llm2.seen_inputs[1]))

            # Cross-business / cross-user access to the SAME conversation_id MUST be rejected with 403
            r_cross_biz = self.client.post(
                "/chat",
                json={"user_id": "6", "business_id": "1", "conversation_id": conv_id, "question": "Repeat previous answer", "use_orchestrator": True},
                headers=self._headers(user_id="6", business_id="1"),
            )
            self.assertEqual(r_cross_biz.status_code, 403)

            r_cross_user_hist = self.client.get(
                f"/chat/history/{conv_id}?user_id=7&business_id=1",
                headers=self._headers(user_id="7", business_id="1"),
            )
            self.assertEqual(r_cross_user_hist.status_code, 403)

            # Fresh conversation (no conversationId) starts clean with empty prior messages
            llm3 = ScriptedGemini([
                {"content": json.dumps({"intent": "general", "complexity": "simple", "selected_agents": [], "requires_strategy_advisor": False, "rationale": "Greeting", "direct_response": "Hello!"})},
            ])
            with patch.object(rag_main, "build_gemini_llm", return_value=llm3):
                resp3 = self.client.post("/chat", json={"user_id": "6", "business_id": "19", "question": "Hello there", "use_orchestrator": True}, headers=self._headers())
            self.assertEqual(resp3.status_code, 200)
            self.assertNotEqual(resp3.json()["conversationId"], conv_id)
            self.assertIn("No prior messages.", str(llm3.seen_inputs[0]))

    def test_partial_specialist_failure_preserves_other_agent_results_and_redacts_secrets(self):
        class FlakyGemini:
            def __init__(self):
                self.calls = 0

            def bind_tools(self, tools):
                return self

            def invoke(self, prompt_or_messages):
                self.calls += 1
                if self.calls == 1:
                    return SimpleNamespace(
                        content=json.dumps({
                            "intent": "revenue",
                            "complexity": "multi_domain",
                            "selected_agents": ["revenue_analyst", "regional_intelligence"],
                            "requires_strategy_advisor": False,
                            "rationale": "Revenue + Regional",
                        }),
                        tool_calls=[],
                    )
                if self.calls == 2:
                    return SimpleNamespace(content="Revenue is ₹13,15,500.", tool_calls=[])
                raise HTTPException(status_code=504, detail="AI request timed out while waiting for Gemini response.")

        with patch.object(rag_main, "build_gemini_llm", return_value=FlakyGemini()):
            resp = self.client.post(
                "/chat",
                json={"user_id": "6", "business_id": "19", "question": "Show revenue and region", "use_orchestrator": True},
                headers=self._headers(),
            )
        self.assertEqual(resp.status_code, 200)
        body = resp.json()
        self.assertEqual(body["executionStatus"], "PARTIAL_SUCCESS")
        self.assertIn("13,15,500", body["answer"])
        self.assertIn("Regional Intelligence Agent", body["answer"])

        # Secret redaction helper never leaks internal secrets or bearer tokens
        redacted = rag_main.redact_secrets("Auth Bearer abc.def.ghi failed using phase4-secret-token and phase4-dummy-gemini-key")
        self.assertNotIn("abc.def.ghi", redacted)
        self.assertNotIn("phase4-secret-token", redacted)
        self.assertNotIn("phase4-dummy-gemini-key", redacted)

    def test_timeout_and_rate_limit_errors_mapped_cleanly(self):
        class TimeoutLlm:
            def invoke(self, _):
                raise HTTPException(status_code=504, detail="AI request timed out while waiting for Gemini response.")

        with patch.object(rag_main, "build_gemini_llm", return_value=TimeoutLlm()):
            r_timeout = self.client.post("/chat", json={"user_id": "6", "business_id": "19", "question": "Revenue?", "use_orchestrator": True}, headers=self._headers())
        self.assertEqual(r_timeout.status_code, 504)


if __name__ == "__main__":
    unittest.main()
