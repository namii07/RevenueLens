from typing import Any, Callable, Optional

from langgraph.graph import END, START, StateGraph

from .orchestrator import create_orchestrator_node
from .specialists import create_specialist_node
from .state import (
    LOGICAL_AGENT_NAMES,
    ORCHESTRATOR_AGENT_KEY,
    SPECIALIST_AGENT_KEYS,
    STRATEGY_AGENT_KEY,
    AgentState,
    create_initial_state,
    make_trace_event,
)


def _create_dispatcher_node():
    def dispatcher_node(state: AgentState) -> dict[str, Any]:
        if state.get("execution_status") == "FAILED":
            return {"pending_agents": [], "current_agent": None}

        # Guard against uncontrolled queues: at most 6 downstream logical agents (5 specialists + Strategy Advisor)
        queue = list(state.get("pending_agents") or [])[:6]
        if not queue:
            return {"current_agent": None}

        next_agent = queue[0]
        remaining = queue[1:]
        return {
            "current_agent": next_agent,
            "pending_agents": remaining,
            "execution_status": "RUNNING",
            "trace": [
                make_trace_event(
                    "AGENT_DISPATCHED",
                    ORCHESTRATOR_AGENT_KEY,
                    "COMPLETED",
                    f"Dispatched {LOGICAL_AGENT_NAMES.get(next_agent, next_agent)}.",
                    {"targetAgent": next_agent, "remainingCount": len(remaining)},
                )
            ],
        }

    return dispatcher_node


def _create_final_response_node():
    def final_response_node(state: AgentState) -> dict[str, Any]:
        if state.get("execution_status") == "FAILED":
            final_text = state.get("final_answer") or "Orchestrator execution failed."
            return {
                "final_answer": final_text,
                "execution_status": "FAILED",
                "trace": [
                    make_trace_event(
                        "FINAL_RESPONSE_PREPARED",
                        ORCHESTRATOR_AGENT_KEY,
                        "FAILED",
                        "Returned error response after orchestration failure.",
                    )
                ],
            }

        plan = state.get("execution_plan") or {}
        outputs = state.get("agent_outputs") or {}
        orch_out = outputs.get(ORCHESTRATOR_AGENT_KEY, {})
        direct_response = orch_out.get("directResponse")

        if state.get("intent") == "general" and not plan.get("selectedAgents") and direct_response:
            return {
                "final_answer": direct_response,
                "execution_status": "COMPLETED",
                "trace": [
                    make_trace_event(
                        "FINAL_RESPONSE_PREPARED",
                        ORCHESTRATOR_AGENT_KEY,
                        "COMPLETED",
                        "Prepared direct orchestrator response without unnecessary specialist delegation.",
                    )
                ],
            }

        strategy_out = outputs.get(STRATEGY_AGENT_KEY)
        if strategy_out and strategy_out.get("executed") and strategy_out.get("findings"):
            return {
                "final_answer": strategy_out["findings"],
                "execution_status": "COMPLETED",
                "trace": [
                    make_trace_event(
                        "FINAL_RESPONSE_PREPARED",
                        ORCHESTRATOR_AGENT_KEY,
                        "COMPLETED",
                        "Prepared final executive answer synthesized by Strategy Advisor Agent.",
                    )
                ],
            }

        executed_specialists = [
            (key, outputs[key])
            for key in (plan.get("selectedAgents") or [])
            if key in outputs and outputs[key].get("executed")
        ]
        failed_specialists = [
            (key, outputs[key])
            for key in (plan.get("selectedAgents") or [])
            if key in outputs and outputs[key].get("status") == "FAILED"
        ]

        if len(executed_specialists) == 1 and not failed_specialists:
            final_text = executed_specialists[0][1].get("findings") or ""
            status = "COMPLETED"
        elif executed_specialists:
            sections = []
            for key, out in executed_specialists:
                if out.get("findings"):
                    sections.append(f"### {LOGICAL_AGENT_NAMES.get(key, key)}\n{out['findings']}")
            for key, out in failed_specialists:
                sections.append(f"### {LOGICAL_AGENT_NAMES.get(key, key)} (Unavailable)\n{out.get('findings')}")
            final_text = "\n\n".join(sections)
            status = "PARTIAL_SUCCESS" if failed_specialists else "COMPLETED"
        else:
            errors = state.get("errors") or ["All requested specialist agents failed to produce output."]
            return {
                "final_answer": "\n".join(errors),
                "execution_status": "FAILED",
                "trace": [
                    make_trace_event(
                        "FINAL_RESPONSE_PREPARED",
                        ORCHESTRATOR_AGENT_KEY,
                        "FAILED",
                        "All delegated specialist agents failed.",
                    )
                ],
            }

        return {
            "final_answer": final_text,
            "execution_status": status,
            "trace": [
                make_trace_event(
                    "FINAL_RESPONSE_PREPARED",
                    ORCHESTRATOR_AGENT_KEY,
                    "COMPLETED",
                    f"Prepared final multi-agent response (status={status}).",
                )
            ],
        }

    return final_response_node


def _route_after_orchestrator(state: AgentState) -> str:
    if state.get("execution_status") == "FAILED":
        return "final_response"
    if state.get("pending_agents"):
        return "dispatcher"
    return "final_response"


def _route_after_dispatcher(state: AgentState) -> str:
    target = state.get("current_agent")
    if target in (*SPECIALIST_AGENT_KEYS, STRATEGY_AGENT_KEY):
        return target
    return "final_response"


def _route_after_agent(state: AgentState) -> str:
    if state.get("pending_agents"):
        return "dispatcher"
    return "final_response"


def build_orchestrator_graph(
    llm_factory: Callable[[], Any],
    toolsets: Optional[dict[str, list[Any]]] = None,
):
    """Compile the 7-agent LangGraph workflow (1 Orchestrator + 5 Specialists + 1 Strategy Advisor)."""
    resolved_tools = toolsets or {}
    graph = StateGraph(AgentState)

    graph.add_node("orchestrator", create_orchestrator_node(llm_factory))
    graph.add_node("dispatcher", _create_dispatcher_node())

    for specialist_key in (*SPECIALIST_AGENT_KEYS, STRATEGY_AGENT_KEY):
        graph.add_node(
            specialist_key,
            create_specialist_node(
                specialist_key,
                llm_factory=llm_factory,
                agent_tools=list(resolved_tools.get(specialist_key) or []),
            ),
        )

    graph.add_node("final_response", _create_final_response_node())

    graph.add_edge(START, "orchestrator")
    graph.add_conditional_edges(
        "orchestrator",
        _route_after_orchestrator,
        {
            "dispatcher": "dispatcher",
            "final_response": "final_response",
        },
    )
    graph.add_conditional_edges(
        "dispatcher",
        _route_after_dispatcher,
        {
            **{key: key for key in (*SPECIALIST_AGENT_KEYS, STRATEGY_AGENT_KEY)},
            "final_response": "final_response",
        },
    )
    for agent_key in (*SPECIALIST_AGENT_KEYS, STRATEGY_AGENT_KEY):
        graph.add_conditional_edges(
            agent_key,
            _route_after_agent,
            {
                "dispatcher": "dispatcher",
                "final_response": "final_response",
            },
        )
    graph.add_edge("final_response", END)

    return graph.compile()


def run_orchestrator_workflow(
    *,
    llm_factory: Callable[[], Any],
    question: str,
    user_id: str,
    business_id: str,
    business_name: Optional[str] = None,
    conversation_id: Optional[str] = None,
    history: Optional[list[dict[str, Any]]] = None,
    toolsets: Optional[dict[str, list[Any]]] = None,
) -> AgentState:
    """Validate required scope, build initial state, and invoke the compiled 7-agent LangGraph."""
    initial_state = create_initial_state(
        question=question,
        user_id=user_id,
        business_id=business_id,
        business_name=business_name,
        conversation_id=conversation_id,
        history=history,
    )
    compiled = build_orchestrator_graph(llm_factory, toolsets=toolsets)
    return compiled.invoke(initial_state, config={"recursion_limit": 25})
