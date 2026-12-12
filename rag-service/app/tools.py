import json
from typing import Any, Callable, Optional

import httpx
from langchain_core.tools import tool

from .rag_store import list_scoped_documents, retrieve_scoped_documents


def _http_get_internal(
    *,
    backend_url: str,
    service_token: str,
    user_id: str,
    business_id: str,
    path: str,
    params: Optional[dict[str, Any]] = None,
) -> dict[str, Any]:
    if not service_token:
        return {"error": "Internal service token is not configured."}

    clean_params = {k: v for k, v in (params or {}).items() if v is not None and str(v).strip() != ""}
    url = f"{backend_url.rstrip('/')}{path}"
    headers = {
        "X-Revenuelens-Service-Token": service_token,
        "X-Revenuelens-User-Id": str(user_id).strip(),
        "X-Revenuelens-Business-Id": str(business_id).strip(),
    }
    try:
        with httpx.Client(timeout=20.0) as client:
            resp = client.get(url, headers=headers, params=clean_params)
        if resp.status_code >= 400:
            try:
                err_body = resp.json()
                msg = err_body.get("message") or err_body.get("detail") or resp.text
            except Exception:
                msg = resp.text
            return {"error": f"Analytics API error ({resp.status_code}): {msg}"}
        return resp.json()
    except Exception as exc:
        return {"error": f"Unable to reach Spring Boot analytics service: {exc}"}


def _http_post_internal(
    *,
    backend_url: str,
    service_token: str,
    user_id: str,
    business_id: str,
    path: str,
    body: Optional[dict[str, Any]] = None,
) -> dict[str, Any]:
    if not service_token:
        return {"error": "Internal service token is not configured."}

    url = f"{backend_url.rstrip('/')}{path}"
    headers = {
        "X-Revenuelens-Service-Token": service_token,
        "X-Revenuelens-User-Id": str(user_id).strip(),
        "X-Revenuelens-Business-Id": str(business_id).strip(),
    }
    try:
        with httpx.Client(timeout=25.0) as client:
            resp = client.post(url, headers=headers, json=body or {})
        if resp.status_code >= 400:
            try:
                err_body = resp.json()
                msg = err_body.get("message") or err_body.get("detail") or resp.text
            except Exception:
                msg = resp.text
            return {"error": f"Action API error ({resp.status_code}): {msg}"}
        return resp.json()
    except Exception as exc:
        return {"error": f"Unable to reach Spring Boot action service: {exc}"}


def _compute_linear_forecast(months: list[dict[str, Any]]) -> dict[str, Any]:
    if len(months) < 3:
        return {
            "supported": False,
            "historicalMonthsCount": len(months),
            "reason": "At least 3 distinct historical months of non-cancelled sales are required for revenue forecasting.",
            "historicalMonths": months,
            "forecast": [],
        }

    y_vals = [float(m.get("revenue", 0) or 0) for m in months]
    n = len(y_vals)
    sum_x = sum(range(n))
    sum_y = sum(y_vals)
    sum_xy = sum(i * y_vals[i] for i in range(n))
    sum_xx = sum(i * i for i in range(n))
    denom = n * sum_xx - sum_x * sum_x
    slope = 0.0 if denom == 0 else (n * sum_xy - sum_x * sum_y) / denom
    intercept = (sum_y - slope * sum_x) / n

    last_ym = str(months[-1].get("month", ""))
    year, month = map(int, last_ym.split("-"))
    forecast_points = []
    for step in (1, 2, 3):
        total_m = (year * 12 + (month - 1)) + step
        ny, nm = divmod(total_m, 12)
        next_label = f"{ny:04d}-{nm + 1:02d}"
        projected = max(0.0, round(intercept + slope * (n - 1 + step), 2))
        forecast_points.append({"month": next_label, "projectedRevenue": projected})

    return {
        "supported": True,
        "method": "Linear trend projection (ordinary least squares) over historical monthly revenue",
        "historicalMonthsCount": n,
        "monthlySlope": round(slope, 2),
        "historicalMonths": months,
        "forecast": forecast_points,
    }


def _detect_anomalies_from_metrics(
    *,
    months: list[dict[str, Any]],
    status_summary: dict[str, Any],
    products_data: dict[str, Any],
    regions_data: dict[str, Any],
) -> dict[str, Any]:
    anomalies: list[dict[str, Any]] = []

    if len(months) >= 2:
        for idx in range(1, len(months)):
            prev_rev = float(months[idx - 1].get("revenue", 0) or 0)
            cur_rev = float(months[idx].get("revenue", 0) or 0)
            if prev_rev > 0:
                pct_change = ((cur_rev - prev_rev) / prev_rev) * 100.0
                if abs(pct_change) >= 50.0:
                    kind = "revenue_spike" if pct_change > 0 else "revenue_drop"
                    anomalies.append(
                        {
                            "type": kind,
                            "month": months[idx].get("month"),
                            "previousMonth": months[idx - 1].get("month"),
                            "percentChange": round(pct_change, 2),
                            "previousRevenue": prev_rev,
                            "currentRevenue": cur_rev,
                        }
                    )

    total_txns = int(status_summary.get("totalTransactions", 0) or 0)
    if total_txns > 0:
        for item in status_summary.get("breakdown", []):
            status = str(item.get("status", "")).lower()
            count = int(item.get("transactionCount", 0) or 0)
            share = (count / total_txns) * 100.0
            if status in ("cancelled", "pending") and share >= 15.0:
                anomalies.append(
                    {
                        "type": f"elevated_{status}_orders",
                        "status": item.get("status"),
                        "count": count,
                        "percentageOfTransactions": round(share, 2),
                        "grossAmount": item.get("grossAmount"),
                    }
                )

    prods = products_data.get("productPerformance") or []
    total_prod_rev = sum(float(p.get("totalRevenue", 0) or 0) for p in prods)
    if total_prod_rev > 0 and prods:
        top_prod = prods[0]
        top_share = (float(top_prod.get("totalRevenue", 0) or 0) / total_prod_rev) * 100.0
        if top_share >= 40.0:
            anomalies.append(
                {
                    "type": "product_revenue_concentration",
                    "productName": top_prod.get("productName"),
                    "revenueSharePercent": round(top_share, 2),
                }
            )

    low_stock = products_data.get("lowStockProducts") or []
    if low_stock:
        anomalies.append(
            {
                "type": "low_stock_inventory",
                "count": len(low_stock),
                "products": [
                    {"name": p.get("name"), "sku": p.get("sku"), "stock": p.get("stock")}
                    for p in low_stock
                ],
            }
        )

    regs = regions_data.get("regions") or []
    total_reg_rev = sum(float(r.get("totalRevenue", 0) or 0) for r in regs)
    if total_reg_rev > 0 and regs:
        top_reg = regs[0]
        reg_share = (float(top_reg.get("totalRevenue", 0) or 0) / total_reg_rev) * 100.0
        if reg_share >= 60.0:
            anomalies.append(
                {
                    "type": "regional_concentration",
                    "region": top_reg.get("region"),
                    "revenueSharePercent": round(reg_share, 2),
                }
            )

    return {
        "anomalyCount": len(anomalies),
        "anomalies": anomalies,
    }


def create_agent_toolsets(
    *,
    user_id: str,
    business_id: str,
    business_name: str,
    backend_url: str,
    service_token: str,
    http_fetcher: Optional[Callable[..., dict[str, Any]]] = None,
    doc_retriever: Optional[Callable[..., dict[str, Any]]] = None,
    doc_lister: Optional[Callable[..., list[dict[str, Any]]]] = None,
) -> dict[str, list[Any]]:
    """
    Create strictly tenant-bound toolsets for all 6 specialist/strategy agents.
    Notice: NONE of the tools accept user_id or business_id as LLM arguments;
    authenticated scope is captured exclusively in server-side closures.
    """
    fetcher = http_fetcher or _http_get_internal
    retriever = doc_retriever or retrieve_scoped_documents
    lister = doc_lister or list_scoped_documents

    def call_backend(path: str, params: Optional[dict[str, Any]] = None) -> dict[str, Any]:
        return fetcher(
            backend_url=backend_url,
            service_token=service_token,
            user_id=user_id,
            business_id=business_id,
            path=path,
            params=params,
        )

    # --- Revenue Analyst Tools ---
    @tool
    def get_revenue_summary(
        start_date: Optional[str] = None,
        end_date: Optional[str] = None,
    ) -> str:
        """Fetch live revenue summary, gross profit, profit margin, AOV, and MoM/QoQ growth from MySQL analytics."""
        data = call_backend(
            "/api/internal/ai/revenue-summary",
            {"startDate": start_date, "endDate": end_date},
        )
        return json.dumps(data, default=str)

    @tool
    def get_monthly_revenue_trends(
        start_date: Optional[str] = None,
        end_date: Optional[str] = None,
    ) -> str:
        """Fetch monthly revenue, cost, profit, margin, and order count time-series from MySQL transactions."""
        data = call_backend(
            "/api/internal/ai/monthly-trends",
            {"startDate": start_date, "endDate": end_date},
        )
        return json.dumps(data, default=str)

    @tool
    def compare_revenue_periods(
        start_date_a: str,
        end_date_a: str,
        start_date_b: str,
        end_date_b: str,
    ) -> str:
        """Compare revenue and profit between two custom ISO date windows (YYYY-MM-DD)."""
        data = call_backend(
            "/api/internal/ai/period-comparison",
            {
                "startDateA": start_date_a,
                "endDateA": end_date_a,
                "startDateB": start_date_b,
                "endDateB": end_date_b,
            },
        )
        return json.dumps(data, default=str)

    @tool
    def get_transaction_status_summary(
        start_date: Optional[str] = None,
        end_date: Optional[str] = None,
    ) -> str:
        """Fetch transaction breakdown by status (Completed, Pending, Cancelled) and whether each is counted in revenue."""
        data = call_backend(
            "/api/internal/ai/transaction-status-summary",
            {"startDate": start_date, "endDate": end_date},
        )
        return json.dumps(data, default=str)

    # --- Product Intelligence Tools ---
    @tool
    def get_product_performance_and_categories(
        start_date: Optional[str] = None,
        end_date: Optional[str] = None,
        low_stock_threshold: int = 15,
    ) -> str:
        """Fetch product revenue, profitability, units sold, category comparisons, and low-stock SKUs from MySQL."""
        data = call_backend(
            "/api/internal/ai/product-performance",
            {
                "startDate": start_date,
                "endDate": end_date,
                "lowStockThreshold": low_stock_threshold,
            },
        )
        return json.dumps(data, default=str)

    @tool
    def get_product_sales_trends(
        product_name: Optional[str] = None,
        start_date: Optional[str] = None,
        end_date: Optional[str] = None,
    ) -> str:
        """Fetch monthly product sales trends, optionally filtered by partial product name."""
        data = call_backend(
            "/api/internal/ai/product-trends",
            {"productName": product_name, "startDate": start_date, "endDate": end_date},
        )
        return json.dumps(data, default=str)

    # --- Customer Intelligence Tools ---
    @tool
    def get_customer_analytics_and_segments(
        start_date: Optional[str] = None,
        end_date: Optional[str] = None,
    ) -> str:
        """Fetch top customers, Individual vs Business segments, returning customer % (repeat buyers), and average CLV."""
        data = call_backend(
            "/api/internal/ai/customer-intelligence",
            {"startDate": start_date, "endDate": end_date},
        )
        return json.dumps(data, default=str)

    @tool
    def get_customer_purchase_history(
        customer_name: Optional[str] = None,
        limit: int = 20,
    ) -> str:
        """Fetch detailed purchase history rows, optionally filtered by customer name."""
        data = call_backend(
            "/api/internal/ai/customer-history",
            {"customerName": customer_name, "limit": limit},
        )
        return json.dumps(data, default=str)

    # --- Regional Intelligence Tools ---
    @tool
    def get_regional_performance_and_trends(
        region: Optional[str] = None,
        start_date: Optional[str] = None,
        end_date: Optional[str] = None,
    ) -> str:
        """Fetch regional revenue, profit, order volume rankings, and monthly regional sales trends."""
        data = call_backend(
            "/api/internal/ai/regional-performance",
            {"region": region, "startDate": start_date, "endDate": end_date},
        )
        return json.dumps(data, default=str)

    # --- Document Research Tools ---
    @tool
    def list_indexed_documents() -> str:
        """List all uploaded PDF, DOCX, and TXT documents indexed in this business workspace's knowledge base."""
        docs = lister(user_id, business_id)
        return json.dumps({"businessName": business_name, "documents": docs}, default=str)

    @tool
    def search_business_documents(query: str) -> str:
        """Perform semantic vector search in ChromaDB over this business's uploaded documents and return chunks + source citations."""
        res = retriever(user_id, business_id, query)
        return json.dumps(res, default=str)

    # --- Strategy Advisor Tools ---
    @tool
    def forecast_revenue_from_history() -> str:
        """Forecast next 3 months of revenue using ordinary least-squares trend over available MySQL monthly history (requires >= 3 months)."""
        trends = call_backend("/api/internal/ai/monthly-trends")
        if "error" in trends:
            return json.dumps(trends, default=str)
        forecast = _compute_linear_forecast(trends.get("months") or [])
        return json.dumps(forecast, default=str)

    @tool
    def detect_business_anomalies() -> str:
        """Identify revenue swings, high pending/cancelled transaction ratios, product/regional concentration, and low-stock risks."""
        trends = call_backend("/api/internal/ai/monthly-trends")
        status_sum = call_backend("/api/internal/ai/transaction-status-summary")
        products = call_backend("/api/internal/ai/product-performance")
        regions = call_backend("/api/internal/ai/regional-performance")
        for res in (trends, status_sum, products, regions):
            if "error" in res:
                return json.dumps(res, default=str)
        report = _detect_anomalies_from_metrics(
            months=trends.get("months") or [],
            status_summary=status_sum,
            products_data=products,
            regions_data=regions,
        )
        return json.dumps(report, default=str)

    @tool
    def get_business_pulse_insights() -> str:
        """Fetch verified Business Pulse insights including MoM revenue shifts, statistical order outliers, declining products, low stock, and 45+ day customer inactivity."""
        data = call_backend("/api/internal/ai/business-pulse")
        return json.dumps(data, default=str)

    return {
        "revenue_analyst": [
            get_revenue_summary,
            get_monthly_revenue_trends,
            compare_revenue_periods,
            get_transaction_status_summary,
        ],
        "product_intelligence": [
            get_product_performance_and_categories,
            get_product_sales_trends,
        ],
        "customer_intelligence": [
            get_customer_analytics_and_segments,
            get_customer_purchase_history,
        ],
        "regional_intelligence": [
            get_regional_performance_and_trends,
        ],
        "document_research": [
            list_indexed_documents,
            search_business_documents,
        ],
        "strategy_advisor": [
            forecast_revenue_from_history,
            detect_business_anomalies,
            get_business_pulse_insights,
        ],
    }


def create_copilot_action_tools(
    *,
    user_id: str,
    business_id: str,
    business_name: str,
    backend_url: str,
    service_token: str,
    post_fetcher: Optional[Callable[..., dict[str, Any]]] = None,
) -> list[Any]:
    """Create strictly authenticated read/export action tools for the Copilot Action Agent."""
    poster = post_fetcher or _http_post_internal

    @tool
    def prepare_downloadable_report(
        report_type: str = "revenue-summary",
        format: str = "pdf",
        start_date: Optional[str] = None,
        end_date: Optional[str] = None,
        category: Optional[str] = None,
        product: Optional[str] = None,
        region: Optional[str] = None,
    ) -> str:
        """Validate and prepare a real downloadable RevenueLens report (report_type: revenue-summary | product-performance | customer-performance | regional-performance | full-transactions; format: pdf | excel | csv)."""
        allowed_types = {
            "revenue-summary",
            "product-performance",
            "customer-performance",
            "regional-performance",
            "full-transactions",
        }
        allowed_formats = {"pdf", "excel", "csv"}
        clean_type = (report_type or "revenue-summary").strip().lower()
        clean_format = (format or "pdf").strip().lower()
        if clean_type not in allowed_types:
            clean_type = "revenue-summary"
        if clean_format not in allowed_formats:
            clean_format = "pdf"

        payload = {
            "reportType": clean_type,
            "format": clean_format,
            "startDate": start_date,
            "endDate": end_date,
            "category": category,
            "product": product,
            "region": region,
        }
        data = poster(
            backend_url=backend_url,
            service_token=service_token,
            user_id=user_id,
            business_id=business_id,
            path="/api/internal/ai/prepare-report",
            body=payload,
        )
        return json.dumps(data, default=str)

    return [prepare_downloadable_report]
