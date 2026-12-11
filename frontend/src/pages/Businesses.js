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
  Pencil,
} from "lucide-react";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import Modal from "../components/common/Modal";
import businessService from "../services/businessService";
import { useBusiness } from "../context/BusinessContext";
import { toast } from "react-toastify";
import "./Businesses.css";

const emptyForm = {
  name: "",
  industry: "",
  location: "",
  description: "",
};

function Businesses() {
  const [search, setSearch] = useState("");
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingBusiness, setEditingBusiness] = useState(null);
  const [formData, setFormData] = useState(emptyForm);
  const [selectedBusiness, setSelectedBusiness] = useState(null);
  const [saving, setSaving] = useState(false);
  const [pageError, setPageError] = useState("");
  const {
    businesses,
    activeBusinessId,
    loading,
    error,
    refreshBusinesses,
    selectBusiness,
  } = useBusiness();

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

  const openCreateModal = () => {
    setEditingBusiness(null);
    setFormData(emptyForm);
    setIsModalOpen(true);
  };

  const openEditModal = (business) => {
    setEditingBusiness(business);
    setFormData({
      name: business.name || "",
      industry: business.industry || "",
      location: business.location || "",
      description: business.description || "",
    });
    setIsModalOpen(true);
  };

  const handleCreate = async (event) => {
    event.preventDefault();

    try {
      setSaving(true);
      setPageError("");
      if (editingBusiness) {
        await businessService.update(editingBusiness.id, formData);
        toast.success("Business updated.");
      } else {
        await businessService.create(formData);
        toast.success("Business created.");
      }

      await refreshBusinesses();

      setFormData(emptyForm);
      setEditingBusiness(null);
      setIsModalOpen(false);
    } catch (error) {
      const msg = error.response?.data?.message || "Failed to save business. Please try again.";
      setPageError(msg);
      toast.error(msg);
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (id) => {
    const confirmed = window.confirm(
      "Are you sure you want to remove this business?"
    );

    if (!confirmed) return;

    try {
      await businessService.delete(id);

      await refreshBusinesses();
      toast.success("Business removed.");

      if (String(activeBusinessId) === String(id)) {
        selectBusiness(null);
      }
    } catch (error) {
      toast.error(error.response?.data?.message || "Failed to delete business.");
    }
  };

  return (
    <div className="businesses-page">
      <PageHeader
        title="Businesses"
        description="Manage your business profiles and workspaces."
        action={
          <Button onClick={openCreateModal}>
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
              String(activeBusinessId) === String(business.id) ? "selected" : ""
            }`}
            key={business.id}
          >
            <div className="business-card-header">
              <div className="business-icon">
                <Building2 size={22} />
              </div>

              {String(activeBusinessId) === String(business.id) && (
                <span className="business-active-badge">Active</span>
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
                className="business-view-button"
                onClick={() => openEditModal(business)}
                aria-label={`Edit ${business.name}`}
              >
                <Pencil size={15} />
                Edit
              </button>

              <button
                className="business-delete-button"
                onClick={() => handleDelete(business.id)}
                aria-label={`Delete ${business.name}`}
              >
                <Trash2 size={16} />
              </button>
            </div>

            {String(activeBusinessId) !== String(business.id) && (
              <button
                className="business-select-button"
                onClick={() => selectBusiness(business.id)}
              >
                Select workspace
              </button>
            )}
          </div>
        ))}
      </div>

      {(error || pageError) && (
        <div className="businesses-empty"><p>{pageError || error}</p></div>
      )}

      {loading && <div className="businesses-empty"><p>Loading businesses…</p></div>}

      {filteredBusinesses.length === 0 && !loading && (
        <div className="businesses-empty">
          <Briefcase size={35} />
          <h3>No businesses found</h3>
          <p>Try another search or create a new business.</p>
        </div>
      )}

      {/* Create / Edit Business Modal */}
      <Modal
        isOpen={isModalOpen}
        onClose={() => {
          setIsModalOpen(false);
          setEditingBusiness(null);
        }}
        title={editingBusiness ? "Edit Business" : "Create a Business"}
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
              maxLength={255}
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
              maxLength={255}
              required
            />
          </div>

          <div className="form-group">
            <label className="form-label">Description ({(formData.description || "").length}/1000)</label>
            <textarea
              className="form-textarea"
              name="description"
              value={formData.description}
              onChange={handleChange}
              placeholder="Describe your business"
              maxLength={1000}
              rows="3"
            />
          </div>

          <Button type="submit" className="business-submit" loading={saving}>
            {editingBusiness ? "Save Changes" : "Create Business"}
          </Button>

          {pageError && (
            <div className="form-error">
              {pageError}
            </div>
          )}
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
