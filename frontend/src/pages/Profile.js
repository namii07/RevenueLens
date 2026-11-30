
import React, { useState } from "react";
import {
  User,
  Mail,
  CalendarDays,
  ShieldCheck,
  Edit3,
  Save,
  X,
  Lock,
} from "lucide-react";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import { useAuth } from "../context/AuthContext";
import "./Profile.css";

function Profile() {
  const { user } = useAuth();

  const [isEditing, setIsEditing] = useState(false);

  const [formData, setFormData] = useState({
    name: user?.name || "",
    email: user?.email || "",
  });

  const [message, setMessage] = useState("");

  const handleChange = (event) => {
    setFormData({
      ...formData,
      [event.target.name]: event.target.value,
    });
  };

  const handleSave = (event) => {
    event.preventDefault();

    // Backend profile update will be connected later.
    setMessage(
      "Profile update will be enabled after backend integration."
    );

    setIsEditing(false);
  };

  return (
    <div className="profile-page">
      <PageHeader
        title="My Profile"
        description="Manage your personal information and account settings."
      />

      <div className="profile-layout">
        <div className="profile-main-card">
          <div className="profile-banner">
            <div className="profile-avatar">
              {formData.name
                ? formData.name.charAt(0).toUpperCase()
                : "U"}
            </div>

            <div className="profile-banner-info">
              <h2>{formData.name || "User"}</h2>
              <p>{formData.email || "No email available"}</p>
              <span>
                <ShieldCheck size={13} />
                RevenueLens Account
              </span>
            </div>
          </div>

          <div className="profile-details">
            <div className="profile-details-header">
              <div>
                <h3>Personal Information</h3>
                <p>Update your account details.</p>
              </div>

              {!isEditing && (
                <Button
                  variant="secondary"
                  onClick={() => {
                    setMessage("");
                    setIsEditing(true);
                  }}
                >
                  <Edit3 size={14} />
                  Edit Profile
                </Button>
              )}
            </div>

            {message && (
              <div className="profile-message">
                {message}
              </div>
            )}

            {isEditing ? (
              <form
                className="profile-form"
                onSubmit={handleSave}
              >
                <div className="profile-field">
                  <label htmlFor="profile-name">Full Name</label>
                  <div className="profile-input-wrapper">
                    <User size={16} />
                    <input
                      id="profile-name"
                      type="text"
                      name="name"
                      value={formData.name}
                      onChange={handleChange}
                      required
                    />
                  </div>
                </div>

                <div className="profile-field">
                  <label htmlFor="profile-email">Email Address</label>
                  <div className="profile-input-wrapper">
                    <Mail size={16} />
                    <input
                      id="profile-email"
                      type="email"
                      name="email"
                      value={formData.email}
                      onChange={handleChange}
                      required
                    />
                  </div>
                </div>

                <div className="profile-actions">
                  <Button type="submit">
                    <Save size={14} />
                    Save Changes
                  </Button>

                  <Button
                    type="button"
                    variant="secondary"
                    onClick={() => {
                      setFormData({
                        name: user?.name || "",
                        email: user?.email || "",
                      });
                      setIsEditing(false);
                    }}
                  >
                    <X size={14} />
                    Cancel
                  </Button>
                </div>
              </form>
            ) : (
              <div className="profile-information-grid">
                <div className="profile-information-item">
                  <span>Full Name</span>
                  <div>
                    <User size={16} />
                    <strong>{formData.name || "Not provided"}</strong>
                  </div>
                </div>

                <div className="profile-information-item">
                  <span>Email Address</span>
                  <div>
                    <Mail size={16} />
                    <strong>{formData.email || "Not provided"}</strong>
                  </div>
                </div>

                <div className="profile-information-item">
                  <span>Account Type</span>
                  <div>
                    <ShieldCheck size={16} />
                    <strong>Registered User</strong>
                  </div>
                </div>

                <div className="profile-information-item">
                  <span>Platform</span>
                  <div>
                    <CalendarDays size={16} />
                    <strong>RevenueLens</strong>
                  </div>
                </div>
              </div>
            )}
          </div>
        </div>

        <div className="profile-security-card">
          <div className="profile-security-icon">
            <Lock size={21} />
          </div>

          <h3>Account Security</h3>

          <p>
            Keep your account secure by using a strong password
            and protecting your login credentials.
          </p>

          <div className="profile-security-status">
            <ShieldCheck size={16} />
            Authentication enabled
          </div>

          <Button
            variant="secondary"
            block
            onClick={() =>
              setMessage(
                "Password management will be enabled after backend integration."
              )
            }
          >
            Change Password
          </Button>
        </div>
      </div>
    </div>
  );
}

export default Profile;
