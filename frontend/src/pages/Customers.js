
import React, { useState } from "react";
import {
  Plus,
  Search,
  Users,
  Mail,
  Phone,
  Trash2,
  UserRound,
} from "lucide-react";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import Modal from "../components/common/Modal";
import "./Customers.css";

const initialCustomers = [
  {
    id: 1,
    name: "Arun Kumar",
    email: "arun@example.com",
    phone: "+91 98765 43210",
    type: "Individual",
  },
  {
    id: 2,
    name: "Priya Sharma",
    email: "priya@example.com",
    phone: "+91 98765 12345",
    type: "Individual",
  },
  {
    id: 3,
    name: "TechWorld Solutions",
    email: "contact@techworld.com",
    phone: "+91 91234 56789",
    type: "Business",
  },
  {
    id: 4,
    name: "Rahul Enterprises",
    email: "rahul@example.com",
    phone: "+91 99887 66554",
    type: "Business",
  },
];

const emptyForm = {
  name: "",
  email: "",
  phone: "",
  type: "Individual",
};

function Customers() {
  const [customers, setCustomers] = useState(initialCustomers);
  const [search, setSearch] = useState("");
  const [typeFilter, setTypeFilter] = useState("All");
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [formData, setFormData] = useState(emptyForm);

  const filteredCustomers = customers.filter((customer) => {
    const matchesSearch =
      `${customer.name} ${customer.email} ${customer.phone}`
        .toLowerCase()
        .includes(search.toLowerCase());

    const matchesType =
      typeFilter === "All" || customer.type === typeFilter;

    return matchesSearch && matchesType;
  });

  const handleChange = (event) => {
    const { name, value } = event.target;

    setFormData((previous) => ({
      ...previous,
      [name]: value,
    }));
  };

  const handleCreate = (event) => {
    event.preventDefault();

    const newCustomer = {
      ...formData,
      id: Date.now(),
    };

    setCustomers((previous) => [...previous, newCustomer]);
    setFormData(emptyForm);
    setIsModalOpen(false);
  };

  const handleDelete = (id) => {
    if (!window.confirm("Are you sure you want to delete this customer?")) {
      return;
    }

    setCustomers((previous) =>
      previous.filter((customer) => customer.id !== id)
    );
  };

  const getInitials = (name) =>
    name
      .split(" ")
      .map((part) => part[0])
      .slice(0, 2)
      .join("")
      .toUpperCase();

  return (
    <div className="customers-page">
      <PageHeader
        title="Customers"
        description="Manage your customer directory and contact information."
        action={
          <Button onClick={() => setIsModalOpen(true)}>
            <Plus size={17} />
            Add Customer
          </Button>
        }
      />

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
              {customers.filter((customer) => customer.type === "Individual").length}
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
              {customers.filter((customer) => customer.type === "Business").length}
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
            onChange={(event) => setSearch(event.target.value)}
          />
        </div>

        <select
          className="customers-filter"
          value={typeFilter}
          onChange={(event) => setTypeFilter(event.target.value)}
        >
          <option value="All">All Customer Types</option>
          <option value="Individual">Individual</option>
          <option value="Business">Business</option>
        </select>
      </div>

      <div className="customers-table-container">
        <table className="customers-table">
          <thead>
            <tr>
              <th>Customer</th>
              <th>Email Address</th>
              <th>Phone Number</th>
              <th>Customer Type</th>
              <th>Action</th>
            </tr>
          </thead>

          <tbody>
            {filteredCustomers.map((customer) => (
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
                    {customer.email}
                  </div>
                </td>

                <td>
                  <div className="customer-contact">
                    <Phone size={14} />
                    {customer.phone}
                  </div>
                </td>

                <td>
                  <span
                    className={`customer-type ${
                      customer.type === "Business" ? "business" : "individual"
                    }`}
                  >
                    {customer.type}
                  </span>
                </td>

                <td>
                  <button
                    className="customer-delete-button"
                    onClick={() => handleDelete(customer.id)}
                    aria-label={`Delete ${customer.name}`}
                  >
                    <Trash2 size={16} />
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>

        {filteredCustomers.length === 0 && (
          <div className="customers-empty">
            <Users size={32} />
            <h3>No customers found</h3>
            <p>Try another search or add a new customer.</p>
          </div>
        )}
      </div>

      <Modal
        isOpen={isModalOpen}
        onClose={() => setIsModalOpen(false)}
        title="Add New Customer"
      >
        <form onSubmit={handleCreate}>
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

          <Button type="submit" block>
            Add Customer
          </Button>
        </form>
      </Modal>
    </div>
  );
}

export default Customers;
