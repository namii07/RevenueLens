import React, { useEffect, useState } from "react";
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
import { toast } from "react-toastify";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import Modal from "../components/common/Modal";
import { useAuth } from "../context/AuthContext";
import authService from "../services/authService";
import "./Profile.css";

function Profile() {
  const { user, updateProfile } = useAuth();

  const [isEditing, setIsEditing] = useState(false);
  const [saving, setSaving] = useState(false);

  const [formData, setFormData] = useState({
    name: user?.name || "",
    email: user?.email || "",
  });

  const [message, setMessage] = useState("");
  const [isPasswordModalOpen, setIsPasswordModalOpen] = useState(false);
  const [passwordForm, setPasswordForm] = useState({
    currentPassword: "",
    newPassword: "",
    confirmPassword: "",
  });
  const [passwordSaving, setPasswordSaving] = useState(false);

  useEffect(() => {
    setFormData({
      name: user?.name || "",
      email: user?.email || "",
    });
  }, [user]);

  const handleChange = (event) => {
    setFormData({
      ...formData,
      [event.target.name]: event.target.value,
    });
  };

  const handleSave = async (event) => {
    event.preventDefault();
    setSaving(true);
    setMessage("");
    try {
      await updateProfile({
        name: formData.name.trim(),
        email: formData.email.trim(),
      });
      setMessage("Profile updated successfully.");
      toast.success("Profile updated.");
      setIsEditing(false);
    } catch (error) {
      const msg = error.response?.data?.message || "Unable to update profile.";
      setMessage(msg);
      toast.error(msg);
    } finally {
      setSaving(false);
    }
  };

  const handlePasswordChange = async (event) => {
    event.preventDefault();
    if (passwordForm.newPassword.length < 8) {
      toast.error("New password must contain at least 8 characters.");
      return;
    }
    if (passwordForm.newPassword !== passwordForm.confirmPassword) {
      toast.error("New password and confirmation do not match.");
      return;
    }
    setPasswordSaving(true);
    try {
      await authService.changePassword({
        currentPassword: passwordForm.currentPassword,
        newPassword: passwordForm.newPassword,
      });
      toast.success("Password updated successfully.");
      setMessage("Password updated successfully.");
      setPasswordForm({
        currentPassword: "",
        newPassword: "",
        confirmPassword: "",
      });
      setIsPasswordModalOpen(false);
    } catch (error) {
      toast.error(error.response?.data?.message || "Unable to change password.");
    } finally {
      setPasswordSaving(false);
    }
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
                  <Button type="submit" loading={saving}>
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
            onClick={() => setIsPasswordModalOpen(true)}
          >
            Change Password
          </Button>
        </div>
      </div>

      <Modal
        isOpen={isPasswordModalOpen}
        onClose={() => setIsPasswordModalOpen(false)}
        title="Change Password"
      >
        <form onSubmit={handlePasswordChange}>
          <div className="form-group">
            <label className="form-label">Current password</label>
            <input
              className="form-input"
              type="password"
              value={passwordForm.currentPassword}
              onChange={(e) =>
                setPasswordForm((p) => ({ ...p, currentPassword: e.target.value }))
              }
              required
            />
          </div>
          <div className="form-group">
            <label className="form-label">New password</label>
            <input
              className="form-input"
              type="password"
              minLength={8}
              value={passwordForm.newPassword}
              onChange={(e) =>
                setPasswordForm((p) => ({ ...p, newPassword: e.target.value }))
              }
              required
            />
          </div>
          <div className="form-group">
            <label className="form-label">Confirm new password</label>
            <input
              className="form-input"
              type="password"
              minLength={8}
              value={passwordForm.confirmPassword}
              onChange={(e) =>
                setPasswordForm((p) => ({ ...p, confirmPassword: e.target.value }))
              }
              required
            />
          </div>
          <Button type="submit" loading={passwordSaving}>
            Update Password
          </Button>
        </form>
      </Modal>
    </div>
  );
}

export default Profile;
