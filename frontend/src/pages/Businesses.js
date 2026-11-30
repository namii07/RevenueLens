
import React, { useState } from "react";
import {
  Plus,
  Search,
  Building2,
  MapPin,
  CalendarDays,
  Trash2,
  Eye,
  Briefcase,
} from "lucide-react";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import Modal from "../components/common/Modal";
import "./Businesses.css";

const initialBusinesses = [
  {
    id: 1,
    name: "Apex Retail Solutions",
    industry: "Retail",
    location: "Coimbatore, Tamil Nadu",
    description: "Retail and consumer product business.",
    createdAt: "15 Nov 2026",
  },
  {
    id: 2,
    name: "GreenLeaf Organics",
    industry: "Food & Beverage",
    location: "Chennai, Tamil Nadu",
    description: "Organic food and grocery products.",
    createdAt: "20 Nov 2026",
  },
  {
    id: 3,
    name: "NovaTech Systems",
    industry: "Technology",
    location: "Bengaluru, Karnataka",
    description: "Technology products and services.",
    createdAt: "25 Nov 2026",
  },
];

const emptyForm = {
  name: "",
  industry: "",
  location: "",
  description: "",
};

function Businesses() {
  const [businesses, setBusinesses] = useState(initialBusinesses);
  const [search, setSearch] = useState("");
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [formData, setFormData] = useState(emptyForm);
  const [activeBusiness, setActiveBusiness] = useState(1);
  const [selectedBusiness, setSelectedBusiness] = useState(null);

  const filteredBusinesses = businesses.filter((business) =>
    `${business.name} ${business.industry} ${business.location}`
      .toLowerCase()
      .includes(search.toLowerCase())
  );

  const handleChange = (event) => {
    const { name, value } = event.target;

    setFormData((previous) => ({
      ...previous,
      [name]: value,
    }));
  };

  const handleCreate = (event) => {
    event.preventDefault();

    const newBusiness = {
      ...formData,
      id: Date.now(),
      createdAt: new Date().toLocaleDateString("en-IN"),
    };

    setBusinesses((previous) => [
      ...previous,
      newBusiness,
    ]);

    setFormData(emptyForm);
    setIsModalOpen(false);
  };

  const handleDelete = (id) => {
    const confirmed = window.confirm(
      "Are you sure you want to remove this business?"
    );

    if (!confirmed) return;

    setBusinesses((previous) =>
      previous.filter((business) => business.id !== id)
    );

    if (activeBusiness === id) {
      setActiveBusiness(null);
    }
  };

  return (
    <div className="businesses-page">

      <PageHeader
        title="Businesses"
        description="Manage your business profiles and workspaces."
        action={
          <Button onClick={() => setIsModalOpen(true)}>
            <Plus size={17} />
            Add Business
          </Button>
        }
      />

      <div className="businesses-toolbar">
        <div className="businesses-search">
          <Search size={18} />
          <input
            type="text"
            placeholder="Search businesses..."
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
        </div>

        <span className="businesses-count">
          {filteredBusinesses.length} businesses
        </span>
      </div>

      <div className="businesses-grid">
        {filteredBusinesses.map((business) => (
          <div
            className={`business-card ${
              activeBusiness === business.id ? "selected" : ""
            }`}
            key={business.id}
          >
            <div className="business-card-header">
              <div className="business-icon">
                <Building2 size={22} />
              </div>

              {activeBusiness === business.id && (
                <span className="business-active-badge">
                  Active
                </span>
              )}
            </div>

            <h3>{business.name}</h3>

            <span className="business-industry">
              {business.industry}
            </span>

            <p className="business-description">
              {business.description}
            </p>

            <div className="business-details">
              <div>
                <MapPin size={15} />
                <span>{business.location}</span>
              </div>

              <div>
                <CalendarDays size={15} />
                <span>Created {business.createdAt}</span>
              </div>
            </div>

            <div className="business-card-actions">
              <button
                className="business-view-button"
                onClick={() => setSelectedBusiness(business)}
              >
                <Eye size={15} />
                View details
              </button>

              <button
                className="business-delete-button"
                onClick={() => handleDelete(business.id)}
                aria-label={`Delete ${business.name}`}
              >
                <Trash2 size={16} />
              </button>
            </div>

            {activeBusiness !== business.id && (
              <button
                className="business-select-button"
                onClick={() => setActiveBusiness(business.id)}
              >
                Select workspace
              </button>
            )}
          </div>
        ))}
      </div>

      {filteredBusinesses.length === 0 && (
        <div className="businesses-empty">
          <Briefcase size={35} />
          <h3>No businesses found</h3>
          <p>Try another search or create a new business.</p>
        </div>
      )}

      {/* Create Business Modal */}
      <Modal
        isOpen={isModalOpen}
        onClose={() => setIsModalOpen(false)}
        title="Create a Business"
      >
        <form onSubmit={handleCreate}>
          <div className="form-group">
            <label className="form-label">Business name</label>
            <input
              className="form-input"
              name="name"
              value={formData.name}
              onChange={handleChange}
              placeholder="Enter business name"
              required
            />
          </div>

          <div className="form-group">
            <label className="form-label">Industry</label>
            <select
              className="form-select"
              name="industry"
              value={formData.industry}
              onChange={handleChange}
              required
            >
              <option value="">Select industry</option>
              <option value="Retail">Retail</option>
              <option value="Technology">Technology</option>
              <option value="Food & Beverage">Food & Beverage</option>
              <option value="Manufacturing">Manufacturing</option>
              <option value="Healthcare">Healthcare</option>
              <option value="Education">Education</option>
              <option value="Other">Other</option>
            </select>
          </div>

          <div className="form-group">
            <label className="form-label">Location</label>
            <input
              className="form-input"
              name="location"
              value={formData.location}
              onChange={handleChange}
              placeholder="City, State"
              required
            />
          </div>

          <div className="form-group">
            <label className="form-label">Description</label>
            <textarea
              className="form-textarea"
              name="description"
              value={formData.description}
              onChange={handleChange}
              placeholder="Describe your business"
              rows="3"
            />
          </div>

          <Button type="submit" className="business-submit">
            Create Business
          </Button>
        </form>
      </Modal>

      {/* Business Details Modal */}
      <Modal
        isOpen={Boolean(selectedBusiness)}
        onClose={() => setSelectedBusiness(null)}
        title="Business Details"
      >
        {selectedBusiness && (
          <div className="business-detail-content">
            <h3>{selectedBusiness.name}</h3>
            <p>{selectedBusiness.description || "No description provided."}</p>

            <div className="business-detail-row">
              <strong>Industry</strong>
              <span>{selectedBusiness.industry}</span>
            </div>

            <div className="business-detail-row">
              <strong>Location</strong>
              <span>{selectedBusiness.location}</span>
            </div>

            <div className="business-detail-row">
              <strong>Created</strong>
              <span>{selectedBusiness.createdAt}</span>
            </div>
          </div>
        )}
      </Modal>

    </div>
  );
}

export default Businesses;
