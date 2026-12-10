import React, { useCallback, useEffect, useMemo, useState } from "react";
import {
  Plus,
  Search,
  Receipt,
  IndianRupee,
  TrendingUp,
  Trash2,
  Pencil,
  AlertCircle,
} from "lucide-react";
import { toast } from "react-toastify";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import Modal from "../components/common/Modal";
import "./Transactions.css";
import transactionService from "../services/transactionService";
import productService from "../services/productService";
import customerService from "../services/customerService";
import { useBusiness } from "../context/BusinessContext";

const createEmptyForm = () => ({
  customer: "",
  product: "",
  quantity: "",
  amount: "",
  unitCost: "",
  region: "General",
  date: new Date().toISOString().split("T")[0],
  status: "Completed",
  paymentMethod: "UPI",
});

const PAGE_SIZE = 10;

function Transactions() {
  const { activeBusinessId } = useBusiness();
  const [transactions, setTransactions] = useState([]);
  const [products, setProducts] = useState([]);
  const [customers, setCustomers] = useState([]);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("All");
  const [sortBy, setSortBy] = useState("date-desc");
  const [page, setPage] = useState(1);
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingTxn, setEditingTxn] = useState(null);
  const [formData, setFormData] = useState(createEmptyForm);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [pageError, setPageError] = useState("");

  const loadData = useCallback(async () => {
    if (!activeBusinessId) {
      setTransactions([]);
      setProducts([]);
      setCustomers([]);
      return;
    }
    const businessId = Number(activeBusinessId);
    setLoading(true);
    setPageError("");
    try {
      const [txnList, prodList, custList] = await Promise.all([
        transactionService.list(businessId),
        productService.list(businessId),
        customerService.list(businessId),
      ]);
      setTransactions(Array.isArray(txnList) ? txnList : []);
      setProducts(Array.isArray(prodList) ? prodList : []);
      setCustomers(Array.isArray(custList) ? custList : []);
    } catch (error) {
      setPageError(
        error.response?.data?.message || "Unable to load transactions."
      );
    } finally {
      setLoading(false);
    }
  }, [activeBusinessId]);

  useEffect(() => {
    setPage(1);
    loadData();
  }, [loadData]);

  const formatCurrency = (value) =>
    new Intl.NumberFormat("en-IN", {
      style: "currency",
      currency: "INR",
      maximumFractionDigits: 2,
    }).format(value);

  const sortedTransactions = useMemo(() => {
    const filtered = transactions.filter((transaction) => {
      const matchesSearch =
        `${transaction.externalOrderId || transaction.id} ${transaction.customerName || ""} ${transaction.productName || ""} ${transaction.region || ""}`
          .toLowerCase()
          .includes(search.toLowerCase());

      const matchesStatus =
        statusFilter === "All" || (transaction.status || "Completed") === statusFilter;

      return matchesSearch && matchesStatus;
    });

    return [...filtered].sort((a, b) => {
      const amtA = Number(a.quantity || 0) * Number(a.unitPrice || 0);
      const amtB = Number(b.quantity || 0) * Number(b.unitPrice || 0);
      switch (sortBy) {
        case "date-asc":
          return String(a.transactionDate || "").localeCompare(String(b.transactionDate || ""));
        case "amount-desc":
          return amtB - amtA;
        case "amount-asc":
          return amtA - amtB;
        default:
          return String(b.transactionDate || "").localeCompare(String(a.transactionDate || ""));
      }
    });
  }, [transactions, search, statusFilter, sortBy]);

  const totalPages = Math.max(1, Math.ceil(sortedTransactions.length / PAGE_SIZE));
  const currentPage = Math.min(page, totalPages);
  const paginatedTransactions = sortedTransactions.slice(
    (currentPage - 1) * PAGE_SIZE,
    currentPage * PAGE_SIZE
  );

  const completedRevenue = transactions
    .filter((transaction) => (transaction.status || "Completed") === "Completed")
    .reduce(
      (total, transaction) =>
        total + Number(transaction.quantity || 0) * Number(transaction.unitPrice || 0),
      0
    );

  const completedCount = transactions.filter(
    (transaction) => (transaction.status || "Completed") === "Completed"
  ).length;

  const handleChange = (event) => {
    const { name, value } = event.target;

    setFormData((previous) => {
      const next = { ...previous, [name]: value };
      if (name === "product") {
        const matched = products.find(
          (p) => p.name.toLowerCase() === value.trim().toLowerCase()
        );
        if (matched && matched.price != null) {
          const qty = Math.max(Number(next.quantity) || 1, 1);
          if (!next.amount) {
            next.amount = String(Number(matched.price) * qty);
          }
        }
      }
      return next;
    });
  };

  const openCreateModal = () => {
    setEditingTxn(null);
    setFormData(createEmptyForm());
    setIsModalOpen(true);
  };

  const openEditModal = (transaction) => {
    const qty = Number(transaction.quantity || 1);
    const totalAmount = qty * Number(transaction.unitPrice || 0);
    setEditingTxn(transaction);
    setFormData({
      customer: transaction.customerName || "",
      product: transaction.productName || "",
      quantity: String(qty),
      amount: String(Number(totalAmount.toFixed(2))),
      unitCost: String(Number(transaction.unitCost || 0)),
      region: transaction.region || "General",
      date: transaction.transactionDate || new Date().toISOString().split("T")[0],
      status: transaction.status || "Completed",
      paymentMethod: transaction.paymentMethod || "UPI",
    });
    setIsModalOpen(true);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (!activeBusinessId) {
      setPageError("Select a business before adding a transaction.");
      return;
    }

    const quantity = Number(formData.quantity);
    const totalAmount = Number(formData.amount);
    const unitCost = Number(formData.unitCost || 0);

    if (!Number.isInteger(quantity) || quantity <= 0) {
      toast.error("Quantity must be a positive whole number.");
      return;
    }
    if (Number.isNaN(totalAmount) || totalAmount <= 0) {
      toast.error("Total amount must be greater than zero.");
      return;
    }
    if (Number.isNaN(unitCost) || unitCost < 0) {
      toast.error("Unit cost cannot be negative.");
      return;
    }

    const payload = {
      externalOrderId: editingTxn
        ? editingTxn.externalOrderId
        : `TXN-${Date.now().toString().slice(-8)}`,
      transactionDate: formData.date,
      quantity,
      unitPrice: Number((totalAmount / quantity).toFixed(2)),
      unitCost,
      region: formData.region.trim() || "General",
      status: formData.status,
      paymentMethod: formData.paymentMethod,
      customerName: formData.customer.trim(),
      productName: formData.product.trim(),
    };

    setSaving(true);
    setPageError("");
    try {
      if (editingTxn) {
        await transactionService.update(editingTxn.id, payload);
        toast.success("Transaction updated.");
      } else {
        await transactionService.create(Number(activeBusinessId), payload);
        toast.success("Transaction saved.");
      }
      await loadData();
      setFormData(createEmptyForm());
      setEditingTxn(null);
      setIsModalOpen(false);
    } catch (error) {
      const msg =
        error.response?.data?.message || "Unable to save transaction.";
      setPageError(msg);
      toast.error(msg);
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (id) => {
    if (!window.confirm("Delete this transaction?")) return;
    try {
      await transactionService.delete(id);
      setTransactions((previous) =>
        previous.filter((transaction) => transaction.id !== id)
      );
      toast.success("Transaction deleted.");
    } catch (error) {
      const msg =
        error.response?.data?.message || "Unable to delete transaction.";
      setPageError(msg);
      toast.error(msg);
    }
  };

  return (
    <div className="transactions-page">
      <PageHeader
        title="Transactions"
        description="Track sales, payments and revenue generated by your business."
        action={
          <Button onClick={openCreateModal} disabled={!activeBusinessId}>
            <Plus size={17} />
            Add Transaction
          </Button>
        }
      />

      {pageError && (
        <div className="ai-error-banner" role="alert">
          <AlertCircle size={16} />
          <span>{pageError}</span>
        </div>
      )}

      <div className="transactions-summary">
        <div className="transaction-summary-card">
          <div className="transaction-summary-icon">
            <Receipt size={21} />
          </div>
          <div>
            <span>Total Transactions</span>
            <h3>{transactions.length}</h3>
          </div>
        </div>

        <div className="transaction-summary-card">
          <div className="transaction-summary-icon">
            <IndianRupee size={21} />
          </div>
          <div>
            <span>Completed Revenue</span>
            <h3>{formatCurrency(completedRevenue)}</h3>
          </div>
        </div>

        <div className="transaction-summary-card">
          <div className="transaction-summary-icon">
            <TrendingUp size={21} />
          </div>
          <div>
            <span>Completed Sales</span>
            <h3>{completedCount}</h3>
          </div>
        </div>
      </div>

      <div className="transactions-toolbar">
        <div className="transactions-search">
          <Search size={18} />
          <input
            type="text"
            placeholder="Search transaction, customer, product or region..."
            value={search}
            onChange={(event) => {
              setSearch(event.target.value);
              setPage(1);
            }}
          />
        </div>

        <select
          className="transactions-filter"
          aria-label="Filter by status"
          value={statusFilter}
          onChange={(event) => {
            setStatusFilter(event.target.value);
            setPage(1);
          }}
        >
          <option value="All">All Statuses</option>
          <option value="Completed">Completed</option>
          <option value="Pending">Pending</option>
          <option value="Cancelled">Cancelled</option>
        </select>

        <select
          className="transactions-filter"
          aria-label="Sort transactions"
          value={sortBy}
          onChange={(event) => setSortBy(event.target.value)}
        >
          <option value="date-desc">Newest First</option>
          <option value="date-asc">Oldest First</option>
          <option value="amount-desc">Amount (High–Low)</option>
          <option value="amount-asc">Amount (Low–High)</option>
        </select>
      </div>

      <div className="transactions-table-container">
        <table className="transactions-table">
          <thead>
            <tr>
              <th>Transaction ID</th>
              <th>Customer</th>
              <th>Product</th>
              <th>Quantity</th>
              <th>Amount</th>
              <th>Region</th>
              <th>Date</th>
              <th>Payment</th>
              <th>Status</th>
              <th>Action</th>
            </tr>
          </thead>

          <tbody>
            {paginatedTransactions.map((transaction) => (
              <tr key={transaction.id}>
                <td className="transaction-id">
                  {transaction.externalOrderId || transaction.id}
                </td>
                <td>{transaction.customerName || "—"}</td>
                <td>{transaction.productName || "—"}</td>
                <td>{transaction.quantity}</td>
                <td className="transaction-amount">
                  {formatCurrency(
                    Number(transaction.quantity || 0) *
                      Number(transaction.unitPrice || 0)
                  )}
                </td>
                <td>{transaction.region || "General"}</td>
                <td>{transaction.transactionDate}</td>
                <td>{transaction.paymentMethod || "—"}</td>
                <td>
                  <span
                    className={`transaction-status ${(
                      transaction.status || "completed"
                    ).toLowerCase()}`}
                  >
                    {transaction.status || "Completed"}
                  </span>
                </td>
                <td>
                  <div style={{ display: "inline-flex", gap: "4px" }}>
                    <button
                      type="button"
                      className="transaction-delete-button"
                      style={{ color: "var(--color-slate)" }}
                      onClick={() => openEditModal(transaction)}
                      aria-label={`Edit ${transaction.externalOrderId || transaction.id}`}
                    >
                      <Pencil size={15} />
                    </button>
                    <button
                      type="button"
                      className="transaction-delete-button"
                      onClick={() => handleDelete(transaction.id)}
                      aria-label={`Delete ${transaction.externalOrderId || transaction.id}`}
                    >
                      <Trash2 size={16} />
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>

        {loading && (
          <div className="transactions-empty">
            <p>Loading transactions…</p>
          </div>
        )}

        {!loading && sortedTransactions.length === 0 && (
          <div className="transactions-empty">
            <Receipt size={32} />
            <h3>No transactions found</h3>
            <p>Try another search or add a new transaction.</p>
          </div>
        )}

        {sortedTransactions.length > PAGE_SIZE && (
          <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "12px 16px", borderTop: "1px solid var(--color-border)", fontSize: "12px" }}>
            <span>
              Page {currentPage} of {totalPages} ({sortedTransactions.length} transactions)
            </span>
            <div style={{ display: "flex", gap: "8px" }}>
              <Button variant="secondary" disabled={currentPage <= 1} onClick={() => setPage((p) => Math.max(1, p - 1))}>
                Previous
              </Button>
              <Button variant="secondary" disabled={currentPage >= totalPages} onClick={() => setPage((p) => Math.min(totalPages, p + 1))}>
                Next
              </Button>
            </div>
          </div>
        )}
      </div>

      <Modal
        isOpen={isModalOpen}
        onClose={() => {
          setIsModalOpen(false);
          setEditingTxn(null);
        }}
        title={editingTxn ? "Edit Transaction" : "Add New Transaction"}
      >
        <form onSubmit={handleSubmit}>
          <div className="form-group">
            <label className="form-label">Customer name</label>
            <input
              className="form-input"
              name="customer"
              list="transaction-customers-list"
              value={formData.customer}
              onChange={handleChange}
              placeholder="Enter or select customer name"
              required
            />
            <datalist id="transaction-customers-list">
              {customers.map((c) => (
                <option key={c.id} value={c.name} />
              ))}
            </datalist>
          </div>

          <div className="form-group">
            <label className="form-label">Product name</label>
            <input
              className="form-input"
              name="product"
              list="transaction-products-list"
              value={formData.product}
              onChange={handleChange}
              placeholder="Enter or select product name"
              required
            />
            <datalist id="transaction-products-list">
              {products.map((p) => (
                <option key={p.id} value={p.name} />
              ))}
            </datalist>
          </div>

          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Quantity</label>
              <input
                className="form-input"
                type="number"
                name="quantity"
                min="1"
                step="1"
                value={formData.quantity}
                onChange={handleChange}
                required
              />
            </div>

            <div className="form-group">
              <label className="form-label">Total amount (₹)</label>
              <input
                className="form-input"
                type="number"
                name="amount"
                min="0.01"
                step="0.01"
                value={formData.amount}
                onChange={handleChange}
                required
              />
            </div>
          </div>

          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Unit cost (₹)</label>
              <input
                className="form-input"
                type="number"
                name="unitCost"
                min="0"
                step="0.01"
                value={formData.unitCost}
                onChange={handleChange}
                placeholder="0.00"
              />
            </div>

            <div className="form-group">
              <label className="form-label">Region</label>
              <input
                className="form-input"
                name="region"
                value={formData.region}
                onChange={handleChange}
                placeholder="e.g. South, Chennai"
                required
              />
            </div>
          </div>

          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Transaction date</label>
              <input
                className="form-input"
                type="date"
                name="date"
                value={formData.date}
                onChange={handleChange}
                required
              />
            </div>

            <div className="form-group">
              <label className="form-label">Payment method</label>
              <select
                className="form-select"
                name="paymentMethod"
                value={formData.paymentMethod}
                onChange={handleChange}
              >
                <option value="UPI">UPI</option>
                <option value="Card">Card</option>
                <option value="Cash">Cash</option>
                <option value="Bank Transfer">Bank Transfer</option>
              </select>
            </div>
          </div>

          <div className="form-group">
            <label className="form-label">Payment status</label>
            <select
              className="form-select"
              name="status"
              value={formData.status}
              onChange={handleChange}
            >
              <option value="Completed">Completed</option>
              <option value="Pending">Pending</option>
              <option value="Cancelled">Cancelled</option>
            </select>
          </div>

          <Button type="submit" loading={saving}>
            {editingTxn ? "Update Transaction" : "Save Transaction"}
          </Button>
        </form>
      </Modal>
    </div>
  );
}

export default Transactions;
