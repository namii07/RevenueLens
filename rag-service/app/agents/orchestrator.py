import json
import logging
import re
from typing import Any, Callable, Optional

from pydantic import BaseModel, Field, ValidationError

from .state import (
    LOGICAL_AGENT_NAMES,
    ORCHESTRATOR_AGENT_KEY,
    SPECIALIST_AGENT_KEYS,
    STRATEGY_AGENT_KEY,
    VALID_INTENTS,
    AgentState,
    ComplexityType,
    IntentType,
    make_trace_event,
)

logger = logging.getLogger("revenuelens-orchestrator")


class OrchestratorPlan(BaseModel):
    """Structured plan emitted by the Orchestrator LLM."""

    intent: IntentType = Field(
        description="Primary domain intent: revenue, product, customer, regional, document, strategy, or general."
    )
    complexity: ComplexityType = Field(
        description="simple (single domain lookup), multi_domain (2+ domains), or strategic (advice/recommendations)."
    )
    selected_agents: list[str] = Field(
        default_factory=list,
        description="Subset of specialist keys: revenue_analyst, product_intelligence, customer_intelligence, regional_intelligence, document_research.",
    )
    requires_strategy_advisor: bool = Field(
        default=False,
        description="True when synthesis, comparison across domains, or strategic recommendations are needed.",
    )
    rationale: str = Field(
        default="",
        description="Brief explanation of why these agents were selected.",
    )
    direct_response: Optional[str] = Field(
        default=None,
        description="Allowed ONLY for general greetings/clarifications with zero fabricated numbers or document claims.",
    )


ORCHESTRATOR_PROMPT_TEMPLATE = """You are the RevenueLens Orchestrator Agent.
Analyze the user's question and produce a JSON execution plan for our fixed 7-agent Business Intelligence system.

Available specialist agents (choose ONLY those genuinely required):
- "revenue_analyst": Total revenue, gross profit, profit margin, average order value (AOV), MoM/QoQ revenue growth, and revenue time trends from MySQL.
- "product_intelligence": Product rankings, SKUs, categories, pricing, inventory/stock, unit profitability.
- "customer_intelligence": Top customers, customer retention/repeat rate, CLV, Individual vs Business customer segmentation.
- "regional_intelligence": Regional revenue breakdown, orders and profit by geographic region.
- "document_research": Searching uploaded PDF, DOCX, or TXT business documents, contracts, targets, or policies in the business knowledge base.

Available synthesis agent:
- strategy_advisor (controlled via requires_strategy_advisor=true): Use ONLY when the query asks for recommendations, strategy, prioritization, root-cause diagnosis, or combining 2+ specialists into an executive summary.

Intent categories:
- "revenue", "product", "customer", "regional", "document", "strategy", "general"

Routing rules:
1. Simple single-domain lookup -> pick 1 specialist and set requires_strategy_advisor=false.
2. Multi-domain or combined analytics + document query -> pick each relevant specialist (2+) and set requires_strategy_advisor=true.
3. Strategy / recommendation / "how can we improve" query -> pick relevant analytical specialists and set requires_strategy_advisor=true.
4. General greeting or capability question (no business data or documents needed) -> selected_agents=[], requires_strategy_advisor=false, and write a brief polite direct_response.
5. NEVER invent numbers, metrics, revenue totals, or document facts in rationale or direct_response.

Business workspace: {business_name}
Recent conversation:
{history_text}

Current user question:
{question}

Return ONLY valid JSON matching this schema:
{{
  "intent": "revenue|product|customer|regional|document|strategy|general",
  "complexity": "simple|multi_domain|strategic",
  "selected_agents": ["..."],
  "requires_strategy_advisor": true_or_false,
  "rationale": "concise reason",
  "direct_response": null_or_string
}}"""


def _extract_json_object(raw_text: str) -> dict[str, Any]:
    text = (raw_text or "").strip()
    fence_match = re.search(r"```(?:json)?\s*(\{[\s\S]*?\})\s*```", text, re.IGNORECASE)
    if fence_match:
        text = fence_match.group(1).strip()
    else:
        brace_match = re.search(r"\{[\s\S]*\}", text)
        if brace_match:
            text = brace_match.group(0)
    return json.loads(text)


def normalize_plan(plan: OrchestratorPlan) -> OrchestratorPlan:
    """Enforce valid specialist keys, ordering, and routing invariants deterministically."""
    intent = plan.intent if plan.intent in VALID_INTENTS else "general"

    cleaned_agents: list[str] = []
    for key in plan.selected_agents:
        norm = str(key).strip().lower()
        if norm in SPECIALIST_AGENT_KEYS and norm not in cleaned_agents:
            cleaned_agents.append(norm)

    requires_strategy = bool(plan.requires_strategy_advisor)
    complexity = plan.complexity

    if intent == "general" and not cleaned_agents and not requires_strategy:
        direct = (
            plan.direct_response.strip()
            if isinstance(plan.direct_response, str) and plan.direct_response.strip()
            else "I am the RevenueLens AI Analyst. Ask me about your revenue, products, customers, regions, or uploaded business documents."
        )
        return OrchestratorPlan(
            intent="general",
            complexity="simple",
            selected_agents=[],
            requires_strategy_advisor=False,
            rationale=plan.rationale.strip() or "General conversational query requires no specialist delegation.",
            direct_response=direct,
        )

    # Ensure domain intent maps to at least its primary specialist if Gemini omitted it
    intent_default = {
        "revenue": "revenue_analyst",
        "product": "product_intelligence",
        "customer": "customer_intelligence",
        "regional": "regional_intelligence",
        "document": "document_research",
    }
    if intent in intent_default and not cleaned_agents:
        cleaned_agents.append(intent_default[intent])

    if intent == "strategy":
        requires_strategy = True
        if not cleaned_agents:
            cleaned_agents.append("revenue_analyst")
        complexity = "strategic"
    elif len(cleaned_agents) >= 2:
        complexity = "strategic" if requires_strategy else "multi_domain"
        requires_strategy = True
    elif len(cleaned_agents) == 1 and not requires_strategy:
        complexity = "simple"

    return OrchestratorPlan(
        intent=intent,
        complexity=complexity,
        selected_agents=cleaned_agents,
        requires_strategy_advisor=requires_strategy,
        rationale=plan.rationale.strip() or f"Routed {intent} request to selected specialist(s).",
        direct_response=None,
    )


def plan_with_gemini(
    llm: Any,
    *,
    question: str,
    business_name: str,
    history: list[dict[str, Any]],
) -> OrchestratorPlan:
    """Invoke Gemini for intent classification and execution planning, validating strictly via Pydantic."""
    history_lines = []
    for msg in history[-6:]:
        if isinstance(msg, dict) and msg.get("content"):
            role = str(msg.get("role", "user")).title()
            history_lines.append(f"{role}: {str(msg.get('content'))[:300]}")

    prompt = ORCHESTRATOR_PROMPT_TEMPLATE.format(
        business_name=business_name,
        history_text="\n".join(history_lines) if history_lines else "No prior messages.",
        question=question,
    )

    response = llm.invoke(prompt)
    raw_content = response.content if hasattr(response, "content") else response
    if not isinstance(raw_content, str):
        raw_content = str(raw_content)

    parsed_dict = _extract_json_object(raw_content)
    try:
        raw_plan = OrchestratorPlan.model_validate(parsed_dict)
    except ValidationError as exc:
        raise ValueError(f"Invalid orchestrator plan schema from Gemini: {exc}") from exc

    return normalize_plan(raw_plan)


def create_orchestrator_node(llm_factory: Callable[[], Any]):
    """Build the LangGraph orchestrator node backed by Gemini."""

    def orchestrator_node(state: AgentState) -> dict[str, Any]:
        trace_events: list[dict[str, Any]] = [
            make_trace_event(
                "REQUEST_RECEIVED",
                ORCHESTRATOR_AGENT_KEY,
                "COMPLETED",
                f"Received query for {state['business_name']} (business_id={state['business_id']}).",
                {"userId": state["user_id"], "businessId": state["business_id"]},
            )
        ]

        try:
            llm = llm_factory()
            plan = plan_with_gemini(
                llm,
                question=state["question"],
                business_name=state["business_name"],
                history=state.get("history", []),
            )
        except Exception as exc:
            logger.exception("Orchestrator classification failed: %s", exc)
            trace_events.append(
                make_trace_event(
                    "ORCHESTRATION_FAILED",
                    ORCHESTRATOR_AGENT_KEY,
                    "FAILED",
                    f"Orchestrator classification failed: {exc}",
                )
            )
            return {
                "execution_status": "FAILED",
                "errors": [str(exc)],
                "pending_agents": [],
                "trace": trace_events,
                "final_answer": "Unable to classify and plan this request right now because the Gemini orchestrator encountered an error.",
            }

        queue = list(plan.selected_agents)
        if plan.requires_strategy_advisor:
            queue.append(STRATEGY_AGENT_KEY)

        plan_dict = {
            "intent": plan.intent,
            "complexity": plan.complexity,
            "selectedAgents": plan.selected_agents,
            "selectedAgentNames": [LOGICAL_AGENT_NAMES[k] for k in plan.selected_agents],
            "requiresStrategyAdvisor": plan.requires_strategy_advisor,
            "rationale": plan.rationale,
        }

        trace_events.append(
            make_trace_event(
                "INTENT_CLASSIFIED",
                ORCHESTRATOR_AGENT_KEY,
                "COMPLETED",
                f"Classified intent='{plan.intent}' ({plan.complexity}).",
                {"intent": plan.intent, "complexity": plan.complexity},
            )
        )
        trace_events.append(
            make_trace_event(
                "EXECUTION_PLAN_CREATED",
                ORCHESTRATOR_AGENT_KEY,
                "COMPLETED",
                plan.rationale,
                {"requiresStrategyAdvisor": plan.requires_strategy_advisor},
            )
        )
        trace_events.append(
            make_trace_event(
                "AGENTS_SELECTED",
                ORCHESTRATOR_AGENT_KEY,
                "COMPLETED",
                f"Queued {len(queue)} downstream agent(s): {[LOGICAL_AGENT_NAMES[k] for k in queue]}"
                if queue
                else "No specialist delegation required; handling directly.",
                {"queuedAgents": queue},
            )
        )

        orchestrator_output = {
            ORCHESTRATOR_AGENT_KEY: {
                "executed": True,
                "intent": plan.intent,
                "complexity": plan.complexity,
                "queuedAgents": queue,
                "rationale": plan.rationale,
                "directResponse": plan.direct_response,
            }
        }

        return {
            "intent": plan.intent,
            "execution_plan": plan_dict,
            "pending_agents": queue,
            "current_agent": None,
            "agent_outputs": orchestrator_output,
            "execution_status": "PLANNED",
            "trace": trace_events,
        }

    return orchestrator_node
