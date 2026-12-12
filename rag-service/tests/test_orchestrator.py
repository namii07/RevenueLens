import json
import os
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from typing import Any
from unittest.mock import patch

from fastapi.testclient import TestClient

from app import main as rag_main
from app.agents import (
    ALL_AGENT_KEYS,
    LOGICAL_AGENT_NAMES,
    create_initial_state,
    run_orchestrator_workflow,
)
from app.agents.orchestrator import OrchestratorPlan, normalize_plan, plan_with_gemini
from app.agents.state import merge_agent_outputs, merge_unique_sources


class FakeGemini:
    def __init__(self, reply_text: str):
        self.reply_text = reply_text
        self.prompts: list[str] = []

    def bind_tools(self, tools):
        return self

    def invoke(self, prompt: Any):
        self.prompts.append(str(prompt))
        return SimpleNamespace(content=self.reply_text, tool_calls=[])


class FailingGemini:
    def invoke(self, prompt: str):
        raise RuntimeError("Simulated Gemini outage")


class TestSharedStateAndReducers(unittest.TestCase):
    def test_exact_seven_logical_agents_defined(self):
        self.assertEqual(len(ALL_AGENT_KEYS), 7)
        self.assertEqual(len(LOGICAL_AGENT_NAMES), 7)

    def test_create_initial_state_rejects_missing_scope(self):
        with self.assertRaises(ValueError):
            create_initial_state(question="Total revenue?", user_id="", business_id="19")
        with self.assertRaises(ValueError):
            create_initial_state(question="Total revenue?", user_id="6", business_id="")
        with self.assertRaises(ValueError):
            create_initial_state(question="   ", user_id="6", business_id="19")

    def test_reducers_preserve_existing_outputs_and_deduplicate_sources(self):
        merged = merge_agent_outputs(
            {"orchestrator": {"executed": True}},
            {"revenue_analyst": {"executed": False, "status": "PENDING_PHASE_3"}},
        )
        self.assertIn("orchestrator", merged)
        self.assertIn("revenue_analyst", merged)

        sources = merge_unique_sources(
            [{"documentName": "Q3.pdf", "pageNumber": "1"}],
            [
                {"documentName": "Q3.pdf", "pageNumber": "1"},
                {"documentName": "Q3.pdf", "pageNumber": "2"},
            ],
        )
        self.assertEqual(len(sources), 2)
        self.assertEqual(sources[1]["pageNumber"], "2")


class TestOrchestratorIntentAndRouting(unittest.TestCase):
    def test_intent_validation_and_malformed_json_error(self):
        with self.assertRaises(Exception):
            plan_with_gemini(
                FakeGemini("not json at all"),
                question="Show revenue",
                business_name="NovaTech",
                history=[],
            )

        with self.assertRaises(ValueError):
            plan_with_gemini(
                FakeGemini(json.dumps({"intent": "unknown_domain", "complexity": "simple"})),
                question="Show revenue",
                business_name="NovaTech",
                history=[],
            )

    def test_simple_single_domain_route_skips_unnecessary_strategy_advisor(self):
        plan_json = json.dumps(
            {
                "intent": "revenue",
                "complexity": "simple",
                "selected_agents": ["revenue_analyst"],
                "requires_strategy_advisor": False,
                "rationale": "Single-metric revenue query.",
                "direct_response": None,
            }
        )

        class SeqGemini:
            def __init__(self):
                self.calls = 0

            def bind_tools(self, tools):
                return self

            def invoke(self, prompt: Any):
                self.calls += 1
                if self.calls == 1:
                    return SimpleNamespace(content=plan_json, tool_calls=[])
                return SimpleNamespace(content="Total revenue summary ready.", tool_calls=[])

        final_state = run_orchestrator_workflow(
            llm_factory=lambda: SeqGemini(),
            question="What is my total revenue?",
            user_id="6",
            business_id="19",
            business_name="NovaTech Electronics Pvt. Ltd.",
        )

        self.assertEqual(final_state["intent"], "revenue")
        self.assertEqual(final_state["execution_plan"]["selectedAgents"], ["revenue_analyst"])
        self.assertFalse(final_state["execution_plan"]["requiresStrategyAdvisor"])
        self.assertNotIn("strategy_advisor", final_state["agent_outputs"])
        self.assertEqual(final_state["execution_status"], "COMPLETED")
        self.assertTrue(final_state["agent_outputs"]["revenue_analyst"]["executed"])

    def test_multi_domain_sequential_routing_and_trace_events(self):
        plan_json = json.dumps(
            {
                "intent": "strategy",
                "complexity": "multi_domain",
                "selected_agents": [
                    "product_intelligence",
                    "regional_intelligence",
                    "document_research",
                ],
                "requires_strategy_advisor": True,
                "rationale": "Requires product + regional metrics, Q3 report targets, and strategy synthesis.",
                "direct_response": None,
            }
        )

        class MultiGemini:
            def __init__(self):
                self.calls = 0

            def bind_tools(self, tools):
                return self

            def invoke(self, prompt: Any):
                self.calls += 1
                if self.calls == 1:
                    return SimpleNamespace(content=plan_json, tool_calls=[])
                return SimpleNamespace(content=f"Grounded synthesis step {self.calls}", tool_calls=[])

        final_state = run_orchestrator_workflow(
            llm_factory=lambda: MultiGemini(),
            question="Compare top products and South vs West performance against our Q3 document targets and recommend next steps.",
            user_id="6",
            business_id="19",
            business_name="NovaTech Electronics Pvt. Ltd.",
        )

        self.assertEqual(final_state["intent"], "strategy")
        self.assertEqual(final_state["execution_status"], "COMPLETED")
        for key in (
            "orchestrator",
            "product_intelligence",
            "regional_intelligence",
            "document_research",
            "strategy_advisor",
        ):
            self.assertIn(key, final_state["agent_outputs"])
            self.assertTrue(final_state["agent_outputs"][key]["executed"])

        events = [e["event"] for e in final_state["trace"]]
        self.assertEqual(events[0], "REQUEST_RECEIVED")
        self.assertIn("INTENT_CLASSIFIED", events)
        self.assertIn("EXECUTION_PLAN_CREATED", events)
        self.assertIn("AGENTS_SELECTED", events)
        self.assertEqual(events.count("AGENT_DISPATCHED"), 4)
        self.assertEqual(events.count("AGENT_COMPLETED"), 4)
        self.assertEqual(events[-1], "FINAL_RESPONSE_PREPARED")

    def test_general_query_routes_directly_without_specialists(self):
        plan_json = json.dumps(
            {
                "intent": "general",
                "complexity": "simple",
                "selected_agents": [],
                "requires_strategy_advisor": False,
                "rationale": "Greeting requires no analytical tools.",
                "direct_response": "Hello! Ask about your business revenue, products, customers, regions, or documents.",
            }
        )
        final_state = run_orchestrator_workflow(
            llm_factory=lambda: FakeGemini(plan_json),
            question="Hello, what can you help me with?",
            user_id="6",
            business_id="19",
        )
        self.assertEqual(final_state["intent"], "general")
        self.assertEqual(final_state["execution_status"], "COMPLETED")
        self.assertIn("Hello!", final_state["final_answer"])
        self.assertEqual(list(final_state["agent_outputs"].keys()), ["orchestrator"])

    def test_orchestrator_handles_gemini_failure_cleanly(self):
        final_state = run_orchestrator_workflow(
            llm_factory=lambda: FailingGemini(),
            question="Analyze customer lifetime value",
            user_id="6",
            business_id="19",
        )
        self.assertEqual(final_state["execution_status"], "FAILED")
        self.assertTrue(any("Simulated Gemini outage" in err for err in final_state["errors"]))
        self.assertEqual(final_state["trace"][-1]["event"], "FINAL_RESPONSE_PREPARED")
        self.assertEqual(final_state["trace"][-1]["status"], "FAILED")

    def test_normalize_plan_filters_unknown_agents(self):
        raw = OrchestratorPlan(
            intent="customer",
            complexity="simple",
            selected_agents=["customer_intelligence", "invented_agent"],
            requires_strategy_advisor=False,
            rationale="Customer query",
        )
        cleaned = normalize_plan(raw)
        self.assertEqual(cleaned.selected_agents, ["customer_intelligence"])


class TestFastApiChatFeatureFlagIntegration(unittest.TestCase):
    def setUp(self):
        self.tmp_dir = tempfile.TemporaryDirectory()
        self.tmp_sqlite = Path(self.tmp_dir.name) / "test_rag.sqlite3"
        self.orig_sqlite = rag_main.SQLITE_DATABASE
        self.orig_token = rag_main.SERVICE_TOKEN
        rag_main.SQLITE_DATABASE = self.tmp_sqlite
        rag_main.SERVICE_TOKEN = "unit-test-service-token"
        rag_main.initialize_database()
        self.client = TestClient(rag_main.app)

    def tearDown(self):
        self.client.close()
        rag_main.SQLITE_DATABASE = self.orig_sqlite
        rag_main.SERVICE_TOKEN = self.orig_token
        self.tmp_dir.cleanup()

    def test_chat_rejects_missing_or_mismatched_scope_and_invalid_token(self):
        r_unauth = self.client.post(
            "/chat",
            json={"user_id": "6", "business_id": "19", "question": "Revenue summary"},
            headers={"X-Revenuelens-Service-Token": "wrong"},
        )
        self.assertEqual(r_unauth.status_code, 401)

        r_mismatch = self.client.post(
            "/chat",
            json={"user_id": "6", "business_id": "19", "question": "Revenue summary", "use_orchestrator": True},
            headers={
                "X-Revenuelens-Service-Token": "unit-test-service-token",
                "X-Revenuelens-User-Id": "6",
                "X-Revenuelens-Business-Id": "1",
            },
        )
        self.assertEqual(r_mismatch.status_code, 403)

    def test_chat_with_orchestrator_flag_returns_backward_compatible_response_and_trace(self):
        plan_json = json.dumps(
            {
                "intent": "product",
                "complexity": "simple",
                "selected_agents": ["product_intelligence"],
                "requires_strategy_advisor": False,
                "rationale": "Single-domain product lookup.",
                "direct_response": None,
            }
        )
        with patch.object(rag_main, "build_gemini_llm", return_value=FakeGemini(plan_json)):
            resp = self.client.post(
                "/chat",
                json={
                    "user_id": "6",
                    "business_id": "19",
                    "business_name": "NovaTech Electronics Pvt. Ltd.",
                    "question": "Which product performed best?",
                    "use_orchestrator": True,
                },
                headers={
                    "X-Revenuelens-Service-Token": "unit-test-service-token",
                    "X-Revenuelens-User-Id": "6",
                    "X-Revenuelens-Business-Id": "19",
                },
            )

        self.assertEqual(resp.status_code, 200)
        body = resp.json()
        for required_key in ("conversationId", "answer", "sources", "route", "trace", "intent", "plan", "executionStatus"):
            self.assertIn(required_key, body)
        self.assertEqual(body["route"], "MULTI_AGENT")
        self.assertEqual(body["intent"], "product")
        self.assertEqual(body["executionStatus"], "COMPLETED")
        self.assertIsInstance(body["sources"], list)
        self.assertTrue(len(body["trace"]) >= 5)

    def test_default_chat_preserves_existing_rag_route(self):
        fake_collection = SimpleNamespace(get=lambda **kwargs: {"ids": []})
        fake_vs = SimpleNamespace(_collection=fake_collection)
        with patch.object(rag_main, "ENABLE_MULTI_AGENT_ORCHESTRATOR", False), patch.object(
            rag_main, "get_vectorstore", return_value=fake_vs
        ):
            resp = self.client.post(
                "/chat",
                json={
                    "user_id": "6",
                    "business_id": "19",
                    "question": "Summarize the uploaded business report.",
                },
                headers={
                    "X-Revenuelens-Service-Token": "unit-test-service-token",
                    "X-Revenuelens-User-Id": "6",
                    "X-Revenuelens-Business-Id": "19",
                },
            )
        self.assertEqual(resp.status_code, 200)
        body = resp.json()
        self.assertEqual(body["route"], "RAG")
        self.assertIn("could not find any indexed documents", body["answer"].lower())


if __name__ == "__main__":
    unittest.main()
