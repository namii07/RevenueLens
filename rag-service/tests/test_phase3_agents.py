import json
import unittest
from types import SimpleNamespace
from typing import Any
from unittest.mock import patch

from fastapi.testclient import TestClient

from app import main as rag_main
from app.agents import run_orchestrator_workflow
from app.tools import _compute_linear_forecast, _detect_anomalies_from_metrics, create_agent_toolsets


class ScriptedToolGemini:
    """Fake Gemini chat model that emits scripted tool_calls -> ToolMessage -> final answer."""

    def __init__(self, script: list[dict[str, Any]]):
        self.script = list(script)
        self.calls = 0
        self.messages_log: list[Any] = []

    def bind_tools(self, tools):
        return self

    def invoke(self, messages: Any):
        self.messages_log.append(messages)
        idx = self.calls
        self.calls += 1
        step = self.script[idx] if idx < len(self.script) else {"content": "No further output", "tool_calls": []}
        return SimpleNamespace(
            content=step.get("content", ""),
            tool_calls=step.get("tool_calls", []),
        )


def _mock_backend_fetcher(
    *,
    backend_url: str,
    service_token: str,
    user_id: str,
    business_id: str,
    path: str,
    params: dict[str, Any] | None = None,
) -> dict[str, Any]:
    if service_token != "valid-token" or str(user_id) != "6" or str(business_id) != "19":
        return {"error": "Analytics API error (404): Business not found or access denied for user"}

    if path == "/api/internal/ai/revenue-summary":
        return {
            "businessName": "NovaTech Electronics Pvt. Ltd.",
            "summary": {"totalRevenue": 1315500, "totalProfit": 353500, "profitMargin": 26.87, "totalOrders": 11},
            "momRevenueGrowthPercent": -100.0,
            "qoqRevenueGrowthPercent": 82.87,
        }
    if path == "/api/internal/ai/monthly-trends":
        return {
            "businessName": "NovaTech Electronics Pvt. Ltd.",
            "months": [
                {"month": "2026-08", "revenue": 24000, "profit": 9000, "orders": 1},
                {"month": "2026-09", "revenue": 48000, "profit": 18000, "orders": 1},
                {"month": "2026-10", "revenue": 320000, "profit": 90000, "orders": 1},
                {"month": "2026-11", "revenue": 75000, "profit": 17000, "orders": 1},
            ],
        }
    if path == "/api/internal/ai/transaction-status-summary":
        return {
            "businessName": "NovaTech Electronics Pvt. Ltd.",
            "totalTransactions": 12,
            "breakdown": [
                {"status": "Completed", "transactionCount": 10, "grossAmount": 1291500, "includedInAnalyticsRevenue": True},
                {"status": "Pending", "transactionCount": 1, "grossAmount": 24000, "includedInAnalyticsRevenue": True},
                {"status": "Cancelled", "transactionCount": 1, "grossAmount": 20000, "includedInAnalyticsRevenue": False},
            ],
        }
    if path == "/api/internal/ai/product-performance":
        return {
            "businessName": "NovaTech Electronics Pvt. Ltd.",
            "productPerformance": [
                {"productName": "NovaPhone X5", "category": "Smartphones", "unitsSold": 13, "totalRevenue": 416000, "totalProfit": 117000},
            ],
            "categoryPerformance": [{"category": "Smartphones", "totalRevenue": 506000, "totalProfit": 141000}],
            "lowStockThreshold": 15,
            "lowStockProducts": [{"name": "NovaPrinter Z", "sku": "NP-999", "stock": 5}],
        }
    if path == "/api/internal/ai/product-trends":
        return {"businessName": "NovaTech Electronics Pvt. Ltd.", "trends": [{"month": "2026-10", "productName": "NovaPhone X5", "unitsSold": 10, "revenue": 320000}]}
    if path == "/api/internal/ai/customer-intelligence":
        return {
            "businessName": "NovaTech Electronics Pvt. Ltd.",
            "topCustomers": [{"customerName": "Smart Retail Systems", "totalOrders": 1, "totalRevenue": 320000}],
            "customerSegments": [{"segment": "Individual", "count": 7}, {"segment": "Business", "count": 3}],
            "returningCustomerPercentage": 10.0,
            "customerLifetimeValue": 131550.0,
        }
    if path == "/api/internal/ai/customer-history":
        return {"businessName": "NovaTech Electronics Pvt. Ltd.", "transactions": [{"orderId": "NT-ORD-2026-001", "customerName": "Arjun Kumar", "amount": 150000}]}
    if path == "/api/internal/ai/regional-performance":
        return {
            "businessName": "NovaTech Electronics Pvt. Ltd.",
            "regions": [
                {"region": "South", "totalOrders": 8, "totalRevenue": 791500, "totalProfit": 219500},
                {"region": "West", "totalOrders": 3, "totalRevenue": 524000, "totalProfit": 134000},
            ],
            "regionalTrends": [{"month": "2026-10", "region": "South", "orders": 1, "revenue": 320000}],
        }
    return {"error": f"Unknown path {path}"}


def _mock_doc_retriever(user_id: str, business_id: str, query: str) -> dict[str, Any]:
    if str(user_id) != "6" or str(business_id) != "19":
        return {"indexedDocuments": 0, "chunks": [], "sources": [], "message": "No indexed documents exist for this business."}
    return {
        "indexedDocuments": 1,
        "chunks": [{"documentName": "NovaTech_Q3_Plan.pdf", "pageNumber": "2", "content": "Q4 target is ₹15,00,000."}],
        "sources": [{"documentName": "NovaTech_Q3_Plan.pdf", "pageNumber": "2"}],
        "message": "Retrieved 1 relevant excerpt(s).",
    }


class TestPhase3RealSpecialistsAndTools(unittest.TestCase):
    def test_tool_schemas_never_expose_tenant_scope_arguments(self):
        toolsets = create_agent_toolsets(
            user_id="6",
            business_id="19",
            business_name="NovaTech Electronics Pvt. Ltd.",
            backend_url="http://localhost:8082",
            service_token="valid-token",
            http_fetcher=_mock_backend_fetcher,
            doc_retriever=_mock_doc_retriever,
            doc_lister=lambda u, b: [],
        )
        for agent_key, agent_tools in toolsets.items():
            for tool_obj in agent_tools:
                arg_names = set((tool_obj.args_schema.model_fields or {}).keys()) if tool_obj.args_schema else set()
                self.assertNotIn("user_id", arg_names, f"{agent_key}:{tool_obj.name} leaked user_id")
                self.assertNotIn("business_id", arg_names, f"{agent_key}:{tool_obj.name} leaked business_id")

    def test_multi_step_tool_calling_and_strategy_synthesis(self):
        captured_calls = []

        def recording_fetcher(**kwargs):
            captured_calls.append((kwargs["user_id"], kwargs["business_id"], kwargs["path"]))
            return _mock_backend_fetcher(**kwargs)

        toolsets = create_agent_toolsets(
            user_id="6",
            business_id="19",
            business_name="NovaTech Electronics Pvt. Ltd.",
            backend_url="http://localhost:8082",
            service_token="valid-token",
            http_fetcher=recording_fetcher,
            doc_retriever=_mock_doc_retriever,
            doc_lister=lambda u, b: [{"file_name": "NovaTech_Q3_Plan.pdf", "status": "COMPLETED"}],
        )

        plan_json = json.dumps(
            {
                "intent": "strategy",
                "complexity": "multi_domain",
                "selected_agents": [
                    "revenue_analyst",
                    "product_intelligence",
                    "customer_intelligence",
                    "regional_intelligence",
                    "document_research",
                ],
                "requires_strategy_advisor": True,
                "rationale": "Full BI synthesis with Q4 document target.",
                "direct_response": None,
            }
        )
        fake_llm = ScriptedToolGemini(
            [
                # 1. Orchestrator
                {"content": plan_json},
                # 2. Revenue Analyst multi-step: 2 tool calls then answer
                {"tool_calls": [{"name": "get_revenue_summary", "args": {}, "id": "tc-rev-1"}]},
                {"tool_calls": [{"name": "get_transaction_status_summary", "args": {}, "id": "tc-rev-2"}]},
                {"content": "Revenue is ₹13,15,500 across 11 active orders (1 Cancelled excluded)."},
                # 3. Product Intelligence
                {"tool_calls": [{"name": "get_product_performance_and_categories", "args": {}, "id": "tc-prod-1"}]},
                {"content": "Top product is NovaPhone X5 (₹4,16,000); NovaPrinter Z is low stock (5 units)."},
                # 4. Customer Intelligence
                {"tool_calls": [{"name": "get_customer_analytics_and_segments", "args": {}, "id": "tc-cust-1"}]},
                {"content": "Top customer Smart Retail Systems (₹3,20,000); CLV is ₹1,31,550."},
                # 5. Regional Intelligence
                {"tool_calls": [{"name": "get_regional_performance_and_trends", "args": {}, "id": "tc-reg-1"}]},
                {"content": "South leads with ₹7,91,500 vs West ₹5,24,000."},
                # 6. Document Research
                {"tool_calls": [{"name": "search_business_documents", "args": {"query": "Q4 target"}, "id": "tc-doc-1"}]},
                {"content": "Q4 revenue target in NovaTech_Q3_Plan.pdf (Page 2) is ₹15,00,000."},
                # 7. Strategy Advisor invokes forecast + anomaly tools then synthesizes
                {
                    "tool_calls": [
                        {"name": "forecast_revenue_from_history", "args": {}, "id": "tc-strat-1"},
                        {"name": "detect_business_anomalies", "args": {}, "id": "tc-strat-2"},
                    ]
                },
                {"content": "### Strategic Growth Plan\n- Close the ₹1,84,500 gap to the **₹15,00,000** Q4 target."},
            ]
        )

        final_state = run_orchestrator_workflow(
            llm_factory=lambda: fake_llm,
            question="Analyze revenue, products, customers, regions, and our Q4 target and advise strategy.",
            user_id="6",
            business_id="19",
            business_name="NovaTech Electronics Pvt. Ltd.",
            toolsets=toolsets,
        )

        self.assertEqual(final_state["execution_status"], "COMPLETED")
        self.assertIn("₹15,00,000", final_state["final_answer"])
        self.assertEqual(len(final_state["agent_outputs"]["revenue_analyst"]["toolsCalled"]), 2)
        self.assertTrue(all(u == "6" and b == "19" for u, b, _ in captured_calls))

        doc_sources = [s for s in final_state["sources"] if s["documentName"] == "NovaTech_Q3_Plan.pdf"]
        self.assertEqual(len(doc_sources), 1)
        self.assertEqual(doc_sources[0]["pageNumber"], "2")

        completed_traces = [t for t in final_state["trace"] if t["event"] == "AGENT_COMPLETED"]
        self.assertEqual(len(completed_traces), 6)

    def test_cross_business_isolation_and_tool_error_resilience(self):
        # User 6 asking against unowned Business 1 receives empty/access-denied tool output cleanly
        toolsets = create_agent_toolsets(
            user_id="6",
            business_id="1",
            business_name="Apex Retail Solutions",
            backend_url="http://localhost:8082",
            service_token="valid-token",
            http_fetcher=_mock_backend_fetcher,
            doc_retriever=_mock_doc_retriever,
            doc_lister=lambda u, b: [],
        )
        plan_json = json.dumps(
            {
                "intent": "document",
                "complexity": "simple",
                "selected_agents": ["document_research"],
                "requires_strategy_advisor": False,
                "rationale": "Search business docs.",
            }
        )
        fake_llm = ScriptedToolGemini(
            [
                {"content": plan_json},
                {"tool_calls": [{"name": "search_business_documents", "args": {"query": "Q4 target"}, "id": "tc-1"}]},
                {"content": "I could not find that information in the uploaded documents."},
            ]
        )
        final_state = run_orchestrator_workflow(
            llm_factory=lambda: fake_llm,
            question="What is the Q4 target in the report?",
            user_id="6",
            business_id="1",
            business_name="Apex Retail Solutions",
            toolsets=toolsets,
        )
        self.assertEqual(final_state["execution_status"], "COMPLETED")
        self.assertEqual(final_state["sources"], [])
        self.assertIn("could not find", final_state["final_answer"].lower())

    def test_forecast_and_anomaly_helpers_respect_insufficient_history(self):
        short_forecast = _compute_linear_forecast([{"month": "2026-10", "revenue": 100000}])
        self.assertFalse(short_forecast["supported"])
        self.assertEqual(short_forecast["forecast"], [])

        good_forecast = _compute_linear_forecast(
            [
                {"month": "2026-09", "revenue": 100000},
                {"month": "2026-10", "revenue": 150000},
                {"month": "2026-11", "revenue": 200000},
            ]
        )
        self.assertTrue(good_forecast["supported"])
        self.assertEqual(good_forecast["forecast"][0]["month"], "2026-12")
        self.assertAlmostEqual(good_forecast["forecast"][0]["projectedRevenue"], 250000.0)

        anomalies = _detect_anomalies_from_metrics(
            months=[
                {"month": "2026-09", "revenue": 100000},
                {"month": "2026-10", "revenue": 300000},
            ],
            status_summary={
                "totalTransactions": 5,
                "breakdown": [{"status": "Cancelled", "transactionCount": 1, "grossAmount": 20000}],
            },
            products_data={
                "productPerformance": [{"productName": "Phone", "totalRevenue": 80000}],
                "lowStockProducts": [{"name": "Charger", "sku": "C1", "stock": 3}],
            },
            regions_data={"regions": [{"region": "South", "totalRevenue": 75000}]},
        )
        types = {a["type"] for a in anomalies["anomalies"]}
        self.assertIn("revenue_spike", types)
        self.assertIn("elevated_cancelled_orders", types)
        self.assertIn("low_stock_inventory", types)
        self.assertIn("regional_concentration", types)


if __name__ == "__main__":
    unittest.main()
