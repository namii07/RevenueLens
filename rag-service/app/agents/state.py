import operator
from datetime import datetime, timezone
from typing import Annotated, Any, Literal, Optional, TypedDict

# Fixed 7-agent logical architecture (1 Orchestrator + 5 Specialists + 1 Strategy Advisor)
ORCHESTRATOR_AGENT_KEY = "orchestrator"
SPECIALIST_AGENT_KEYS = (
    "revenue_analyst",
    "product_intelligence",
    "customer_intelligence",
    "regional_intelligence",
    "document_research",
)
STRATEGY_AGENT_KEY = "strategy_advisor"
ALL_AGENT_KEYS = (ORCHESTRATOR_AGENT_KEY, *SPECIALIST_AGENT_KEYS, STRATEGY_AGENT_KEY)

LOGICAL_AGENT_NAMES: dict[str, str] = {
    "orchestrator": "Orchestrator Agent",
    "revenue_analyst": "Revenue Analyst Agent",
    "product_intelligence": "Product Intelligence Agent",
    "customer_intelligence": "Customer Intelligence Agent",
    "regional_intelligence": "Regional Intelligence Agent",
    "document_research": "Document Research Agent",
    "strategy_advisor": "Strategy Advisor Agent",
}

VALID_INTENTS = (
    "revenue",
    "product",
    "customer",
    "regional",
    "document",
    "strategy",
    "general",
)

IntentType = Literal["revenue", "product", "customer", "regional", "document", "strategy", "general"]
ComplexityType = Literal["simple", "multi_domain", "strategic"]


def utc_timestamp() -> str:
    return datetime.now(timezone.utc).isoformat()


def merge_agent_outputs(
    existing: Optional[dict[str, dict[str, Any]]],
    incoming: Optional[dict[str, dict[str, Any]]],
) -> dict[str, dict[str, Any]]:
    """Reducer that merges agent outputs by agent key without overwriting prior entries."""
    merged = dict(existing or {})
    if incoming:
        for key, value in incoming.items():
            merged[key] = value
    return merged


def merge_unique_sources(
    existing: Optional[list[dict[str, Any]]],
    incoming: Optional[list[dict[str, Any]]],
) -> list[dict[str, Any]]:
    """Reducer that appends unique citation objects without losing earlier sources."""
    merged: list[dict[str, Any]] = []
    seen: set[tuple[str, str]] = set()
    for collection in (existing or [], incoming or []):
        for item in collection:
            if not isinstance(item, dict):
                continue
            doc_name = str(item.get("documentName", "")).strip()
            page = str(item.get("pageNumber", "")).strip()
            key = (doc_name, page)
            if doc_name and key not in seen:
                seen.add(key)
                merged.append({"documentName": doc_name, "pageNumber": page})
    return merged


class AgentState(TypedDict):
    question: str
    user_id: str
    business_id: str
    business_name: str
    conversation_id: str
    history: list[dict[str, Any]]
    intent: str
    execution_plan: dict[str, Any]
    pending_agents: list[str]
    current_agent: Optional[str]
    agent_outputs: Annotated[dict[str, dict[str, Any]], merge_agent_outputs]
    sources: Annotated[list[dict[str, Any]], merge_unique_sources]
    trace: Annotated[list[dict[str, Any]], operator.add]
    final_answer: str
    execution_status: str
    errors: Annotated[list[str], operator.add]
    route: str


def make_trace_event(
    event: str,
    agent_key: str,
    status: str,
    detail: str,
    metadata: Optional[dict[str, Any]] = None,
) -> dict[str, Any]:
    return {
        "timestamp": utc_timestamp(),
        "event": event,
        "agentKey": agent_key,
        "agentName": LOGICAL_AGENT_NAMES.get(agent_key, agent_key),
        "status": status,
        "detail": detail,
        "metadata": metadata or {},
    }


def create_initial_state(
    *,
    question: str,
    user_id: str,
    business_id: str,
    business_name: Optional[str] = None,
    conversation_id: Optional[str] = None,
    history: Optional[list[dict[str, Any]]] = None,
) -> AgentState:
    clean_question = (question or "").strip()
    clean_user = str(user_id or "").strip()
    clean_business = str(business_id or "").strip()

    if not clean_user:
        raise ValueError("Authenticated user_id is required")
    if not clean_business:
        raise ValueError("Authorized business_id is required")
    if not clean_question:
        raise ValueError("Question must not be empty")

    clean_biz_name = (business_name or "").strip() or f"Business #{clean_business}"
    conv_id = (conversation_id or "").strip()

    return AgentState(
        question=clean_question,
        user_id=clean_user,
        business_id=clean_business,
        business_name=clean_biz_name,
        conversation_id=conv_id,
        history=list(history or []),
        intent="general",
        execution_plan={},
        pending_agents=[],
        current_agent=None,
        agent_outputs={},
        sources=[],
        trace=[],
        final_answer="",
        execution_status="INITIALIZED",
        errors=[],
        route="MULTI_AGENT",
    )
