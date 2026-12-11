import React, { useCallback, useEffect, useMemo, useState } from "react";
import {
  Plus,
  Search,
  Users,
  Mail,
  Phone,
  Trash2,
  UserRound,
  Pencil,
  AlertCircle,
  History,
} from "lucide-react";
import { toast } from "react-toastify";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import Modal from "../components/common/Modal";
import "./Customers.css";
import customerService from "../services/customerService";
import analyticsService from "../services/analyticsService";
import { useBusiness } from "../context/BusinessContext";

const emptyForm = {
  name: "",
  email: "",
  phone: "",
  location: "",
  type: "Individual",
};

const PAGE_SIZE = 10;

function Customers() {
  const { activeBusinessId } = useBusiness();
  const [customers, setCustomers] = useState([]);
  const [metricsByCustomer, setMetricsByCustomer] = useState({});
  const [search, setSearch] = useState("");
  const [typeFilter, setTypeFilter] = useState("All");
  const [sortBy, setSortBy] = useState("name-asc");
  const [page, setPage] = useState(1);
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingCustomer, setEditingCustomer] = useState(null);
  const [formData, setFormData] = useState(emptyForm);
  const [historyCustomer, setHistoryCustomer] = useState(null);
  const [historyItems, setHistoryItems] = useState([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [pageError, setPageError] = useState("");

  const loadCustomers = useCallback(async () => {
    if (!activeBusinessId) {
      setCustomers([]);
      setMetricsByCustomer({});
      return;
    }
    const businessId = Number(activeBusinessId);
    setLoading(true);
    setPageError("");
    try {
      const [items, perf] = await Promise.all([
        customerService.list(businessId),
        analyticsService.customers(businessId).catch(() => []),
      ]);
      setCustomers(Array.isArray(items) ? items : []);
      const lookup = {};
      (perf || []).forEach((p) => {
        if (p.customerId != null) {
          lookup[String(p.customerId)] = p;
        } else if (p.customerName) {
          lookup[p.customerName.toLowerCase()] = p;
        }
      });
      setMetricsByCustomer(lookup);
    } catch (error) {
      setPageError(
        error.response?.data?.message || "Unable to load customers."
      );
    } finally {
      setLoading(false);
    }
  }, [activeBusinessId]);

  useEffect(() => {
    setPage(1);
    loadCustomers();
  }, [loadCustomers]);

  const getMetric = useCallback(
    (customer) =>
      metricsByCustomer[String(customer.id)] ||
      metricsByCustomer[String(customer.name || "").toLowerCase()] ||
      null,
    [metricsByCustomer]
  );

  const sortedCustomers = useMemo(() => {
    const filtered = customers.filter((customer) => {
      const matchesSearch =
        `${customer.name} ${customer.email} ${customer.phone}`
          .toLowerCase()
          .includes(search.toLowerCase());

      const matchesType =
        typeFilter === "All" || (customer.type || "Individual") === typeFilter;

      return matchesSearch && matchesType;
    });

    return [...filtered].sort((a, b) => {
      const revA = Number(getMetric(a)?.totalRevenue || 0);
      const revB = Number(getMetric(b)?.totalRevenue || 0);
      const ordA = Number(getMetric(a)?.totalOrders || 0);
      const ordB = Number(getMetric(b)?.totalOrders || 0);
      switch (sortBy) {
        case "name-desc":
          return String(b.name || "").localeCompare(String(a.name || ""));
        case "revenue-desc":
          return revB - revA;
        case "orders-desc":
          return ordB - ordA;
        default:
          return String(a.name || "").localeCompare(String(b.name || ""));
      }
    });
  }, [customers, search, typeFilter, sortBy, getMetric]);

  const totalPages = Math.max(1, Math.ceil(sortedCustomers.length / PAGE_SIZE));
  const currentPage = Math.min(page, totalPages);
  const paginatedCustomers = sortedCustomers.slice(
    (currentPage - 1) * PAGE_SIZE,
    currentPage * PAGE_SIZE
  );

  const formatCurrency = (value) =>
    new Intl.NumberFormat("en-IN", {
      style: "currency",
      currency: "INR",
      maximumFractionDigits: 2,
    }).format(value);

  const handleChange = (event) => {
    const { name, value } = event.target;

    setFormData((previous) => ({
      ...previous,
      [name]: value,
    }));
  };

  const openCreateModal = () => {
    setEditingCustomer(null);
    setFormData(emptyForm);
    setIsModalOpen(true);
  };

  const openEditModal = (customer) => {
    setEditingCustomer(customer);
    setFormData({
      name: customer.name || "",
      email: customer.email || "",
      phone: customer.phone || "",
      location: customer.location || "",
      type: customer.type || "Individual",
    });
    setIsModalOpen(true);
  };

  const openHistoryModal = async (customer) => {
    setHistoryCustomer(customer);
    setHistoryItems([]);
    setHistoryLoading(true);
    try {
      const rows = await customerService.transactions(customer.id);
      setHistoryItems(Array.isArray(rows) ? rows : []);
    } catch (error) {
      toast.error(error.response?.data?.message || "Unable to load purchase history.");
    } finally {
      setHistoryLoading(false);
    }
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (!activeBusinessId) {
      setPageError("Select a business before adding a customer.");
      return;
    }

    const payload = {
      externalCustomerId: editingCustomer
        ? editingCustomer.externalCustomerId
        : formData.email.trim() || `CUST-${Date.now()}`,
      name: formData.name.trim(),
      email: formData.email.trim(),
      phone: formData.phone.trim(),
      location: (formData.location || "").trim(),
      type: formData.type,
    };

    setSaving(true);
    setPageError("");
    try {
      if (editingCustomer) {
        await customerService.update(editingCustomer.id, payload);
        toast.success("Customer updated.");
      } else {
        await customerService.create(Number(activeBusinessId), payload);
        toast.success("Customer added.");
      }
      await loadCustomers();
      setFormData(emptyForm);
      setEditingCustomer(null);
      setIsModalOpen(false);
    } catch (error) {
      const msg = error.response?.data?.message || "Unable to save customer.";
      setPageError(msg);
      toast.error(msg);
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (id) => {
    if (!window.confirm("Are you sure you want to delete this customer?")) return;
    try {
      await customerService.delete(id);
      setCustomers((previous) =>
        previous.filter((customer) => customer.id !== id)
      );
      toast.success("Customer deleted.");
    } catch (error) {
      const msg =
        error.response?.data?.message || "Unable to delete customer.";
      setPageError(msg);
      toast.error(msg);
    }
  };

  const getInitials = (name) =>
    String(name || "C")
      .split(" ")
      .filter(Boolean)
      .map((part) => part[0])
      .slice(0, 2)
      .join("")
      .toUpperCase();

  return (
    <div className="customers-page">
      <PageHeader
        title="Customers"
        description="Manage your customer directory, segmentation and purchase history."
        action={
          <Button onClick={openCreateModal} disabled={!activeBusinessId}>
            <Plus size={17} />
            Add Customer
          </Button>
        }
      />

      {pageError && (
        <div className="ai-error-banner" role="alert">
          <AlertCircle size={16} />
          <span>{pageError}</span>
        </div>
      )}

      <div className="customers-summary">
        <div className="customer-summary-card">
          <div className="customer-summary-icon">
            <Users size={21} />
          </div>
          <div>
            <span>Total Customers</span>
            <h3>{customers.length}</h3>
          </div>
        </div>

        <div className="customer-summary-card">
          <div className="customer-summary-icon">
            <UserRound size={21} />
          </div>
          <div>
            <span>Individuals</span>
            <h3>
              {
                customers.filter(
                  (customer) => (customer.type || "Individual") === "Individual"
                ).length
              }
            </h3>
          </div>
        </div>

        <div className="customer-summary-card">
          <div className="customer-summary-icon">
            <Users size={21} />
          </div>
          <div>
            <span>Business Customers</span>
            <h3>
              {
                customers.filter((customer) => customer.type === "Business")
                  .length
              }
            </h3>
          </div>
        </div>
      </div>

      <div className="customers-toolbar">
        <div className="customers-search">
          <Search size={18} />
          <input
            type="text"
            placeholder="Search customers..."
            value={search}
            onChange={(event) => {
              setSearch(event.target.value);
              setPage(1);
            }}
          />
        </div>

        <select
          className="customers-filter"
          aria-label="Filter by customer type"
          value={typeFilter}
          onChange={(event) => {
            setTypeFilter(event.target.value);
            setPage(1);
          }}
        >
          <option value="All">All Customer Types</option>
          <option value="Individual">Individual</option>
          <option value="Business">Business</option>
        </select>

        <select
          className="customers-filter"
          aria-label="Sort customers"
          value={sortBy}
          onChange={(event) => setSortBy(event.target.value)}
        >
          <option value="name-asc">Name (A–Z)</option>
          <option value="name-desc">Name (Z–A)</option>
          <option value="revenue-desc">Total Spent (High–Low)</option>
          <option value="orders-desc">Orders (High–Low)</option>
        </select>
      </div>

      <div className="customers-table-container">
        <table className="customers-table">
          <thead>
            <tr>
              <th>Customer</th>
              <th>Email Address</th>
              <th>Phone Number</th>
              <th>Location</th>
              <th>Type</th>
              <th>Orders</th>
              <th>Total Spent</th>
              <th>Action</th>
            </tr>
          </thead>

          <tbody>
            {paginatedCustomers.map((customer) => {
              const metric = getMetric(customer);
              return (
                <tr key={customer.id}>
                  <td>
                    <div className="customer-name-cell">
                      <div className="customer-avatar">
                        {getInitials(customer.name)}
                      </div>
                      <strong>{customer.name}</strong>
                    </div>
                  </td>

                  <td>
                    <div className="customer-contact">
                      <Mail size={14} />
                      {customer.email || "—"}
                    </div>
                  </td>

                  <td>
                    <div className="customer-contact">
                      <Phone size={14} />
                      {customer.phone || "—"}
                    </div>
                  </td>

                  <td>{customer.location || "—"}</td>

                  <td>
                    <span
                      className={`customer-type ${
                        customer.type === "Business" ? "business" : "individual"
                      }`}
                    >
                      {customer.type || "Individual"}
                    </span>
                  </td>

                  <td>{Number(metric?.totalOrders || 0)}</td>
                  <td>{formatCurrency(Number(metric?.totalRevenue || 0))}</td>

                  <td>
                    <div style={{ display: "inline-flex", gap: "4px" }}>
                      <button
                        type="button"
                        className="customer-delete-button"
                        style={{ color: "var(--color-navy)" }}
                        onClick={() => openHistoryModal(customer)}
                        aria-label={`History for ${customer.name}`}
                        title="Purchase history"
                      >
                        <History size={15} />
                      </button>
                      <button
                        type="button"
                        className="customer-delete-button"
                        style={{ color: "var(--color-slate)" }}
                        onClick={() => openEditModal(customer)}
                        aria-label={`Edit ${customer.name}`}
                      >
                        <Pencil size={15} />
                      </button>
                      <button
                        type="button"
                        className="customer-delete-button"
                        onClick={() => handleDelete(customer.id)}
                        aria-label={`Delete ${customer.name}`}
                      >
                        <Trash2 size={16} />
                      </button>
                    </div>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>

        {loading && (
          <div className="customers-empty">
            <p>Loading customers…</p>
          </div>
        )}

        {!loading && sortedCustomers.length === 0 && (
          <div className="customers-empty">
            <Users size={32} />
            <h3>No customers found</h3>
            <p>Try another search or add a new customer.</p>
          </div>
        )}

        {sortedCustomers.length > PAGE_SIZE && (
          <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "12px 16px", borderTop: "1px solid var(--color-border)", fontSize: "12px" }}>
            <span>
              Page {currentPage} of {totalPages} ({sortedCustomers.length} customers)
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
          setEditingCustomer(null);
        }}
        title={editingCustomer ? "Edit Customer" : "Add New Customer"}
      >
        <form onSubmit={handleSubmit}>
          <div className="form-group">
            <label className="form-label">Customer name</label>
            <input
              className="form-input"
              name="name"
              value={formData.name}
              onChange={handleChange}
              placeholder="Enter customer name"
              required
            />
          </div>

          <div className="form-group">
            <label className="form-label">Email address</label>
            <input
              className="form-input"
              type="email"
              name="email"
              value={formData.email}
              onChange={handleChange}
              placeholder="customer@example.com"
              required
            />
          </div>

          <div className="form-group">
            <label className="form-label">Phone number</label>
            <input
              className="form-input"
              type="tel"
              name="phone"
              value={formData.phone}
              onChange={handleChange}
              placeholder="Enter phone number"
              required
            />
          </div>

          <div className="form-group">
            <label className="form-label">Location</label>
            <input
              className="form-input"
              name="location"
              value={formData.location}
              onChange={handleChange}
              placeholder="City, State"
              maxLength={255}
            />
          </div>

          <div className="form-group">
            <label className="form-label">Customer type</label>
            <select
              className="form-select"
              name="type"
              value={formData.type}
              onChange={handleChange}
            >
              <option value="Individual">Individual</option>
              <option value="Business">Business</option>
            </select>
          </div>

          <Button type="submit" loading={saving}>
            {editingCustomer ? "Update Customer" : "Add Customer"}
          </Button>
        </form>
      </Modal>

      <Modal
        isOpen={Boolean(historyCustomer)}
        onClose={() => setHistoryCustomer(null)}
        title={historyCustomer ? `Purchase History — ${historyCustomer.name}` : "Purchase History"}
      >
        {historyLoading ? (
          <p>Loading purchase history…</p>
        ) : historyItems.length === 0 ? (
          <p>No transactions recorded for this customer yet.</p>
        ) : (
          <div style={{ overflowX: "auto" }}>
            <table className="customers-table" style={{ minWidth: "100%" }}>
              <thead>
                <tr>
                  <th>Order ID</th>
                  <th>Date</th>
                  <th>Product</th>
                  <th>Qty</th>
                  <th>Amount</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {historyItems.map((t) => (
                  <tr key={t.id}>
                    <td>{t.externalOrderId}</td>
                    <td>{t.transactionDate}</td>
                    <td>{t.productName || "—"}</td>
                    <td>{t.quantity}</td>
                    <td>{formatCurrency(Number(t.quantity || 0) * Number(t.unitPrice || 0))}</td>
                    <td>{t.status || "Completed"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Modal>
    </div>
  );
}

export default Customers;
