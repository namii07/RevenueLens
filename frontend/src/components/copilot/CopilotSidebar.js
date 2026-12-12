import React, { useState } from "react";
import { Check, MessageSquare, Pencil, Plus, Search, Trash2, X } from "lucide-react";

function formatShortDate(iso) {
  if (!iso) return "";
  const dt = new Date(iso);
  if (Number.isNaN(dt.getTime())) return "";
  return dt.toLocaleDateString(undefined, { month: "short", day: "numeric" });
}

function CopilotSidebar({
  conversations,
  activeConversationId,
  searchQuery,
  loadingConversations,
  onSearchChange,
  onNewChat,
  onSelectConversation,
  onRenameConversation,
  onDeleteConversation,
  mobileOpen,
  onCloseMobile,
}) {
  const [editingId, setEditingId] = useState(null);
  const [editingTitle, setEditingTitle] = useState("");
  const [confirmDeleteId, setConfirmDeleteId] = useState(null);

  const beginRename = (conv, event) => {
    event.stopPropagation();
    setConfirmDeleteId(null);
    setEditingId(conv.id);
    setEditingTitle(conv.title || "");
  };

  const commitRename = async (event) => {
    if (event) event.stopPropagation();
    if (!editingId) return;
    const trimmed = editingTitle.trim();
    if (trimmed) {
      await onRenameConversation(editingId, trimmed);
    }
    setEditingId(null);
    setEditingTitle("");
  };

  const handleRenameKeyDown = (event) => {
    if (event.key === "Enter") {
      event.preventDefault();
      commitRename(event);
    } else if (event.key === "Escape") {
      event.stopPropagation();
      setEditingId(null);
      setEditingTitle("");
    }
  };

  const requestDelete = (convId, event) => {
    event.stopPropagation();
    setEditingId(null);
    setConfirmDeleteId(convId);
  };

  const confirmDelete = async (convId, event) => {
    event.stopPropagation();
    await onDeleteConversation(convId);
    setConfirmDeleteId(null);
  };

  return (
    <aside className={`copilot-sidebar ${mobileOpen ? "is-mobile-open" : ""}`}>
      <div className="copilot-sidebar-top">
        <button
          type="button"
          className="copilot-sidebar-new-btn"
          onClick={() => {
            onNewChat();
            if (onCloseMobile) onCloseMobile();
          }}
        >
          <Plus size={15} />
          <span>New chat</span>
        </button>

        <div className="copilot-sidebar-search">
          <Search size={14} className="copilot-sidebar-search-icon" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => onSearchChange(e.target.value)}
            placeholder="Search conversations..."
            aria-label="Search conversations"
          />
          {searchQuery && (
            <button
              type="button"
              className="copilot-sidebar-search-clear"
              onClick={() => onSearchChange("")}
              aria-label="Clear search"
            >
              <X size={13} />
            </button>
          )}
        </div>
      </div>

      <div className="copilot-sidebar-list">
        {loadingConversations && conversations.length === 0 ? (
          <div className="copilot-sidebar-empty">Loading conversations...</div>
        ) : conversations.length === 0 ? (
          <div className="copilot-sidebar-empty">
            {searchQuery
              ? "No conversations match your search."
              : "No saved conversations yet. Start a new chat above."}
          </div>
        ) : (
          conversations.map((conv) => {
            const isActive = String(conv.id) === String(activeConversationId);
            const isEditing = String(editingId) === String(conv.id);
            const isConfirming = String(confirmDeleteId) === String(conv.id);

            return (
              <div
                key={conv.id}
                role="button"
                tabIndex={0}
                className={`copilot-sidebar-item ${isActive ? "is-active" : ""}`}
                onClick={() => {
                  if (!isEditing) {
                    onSelectConversation(conv.id);
                    if (onCloseMobile) onCloseMobile();
                  }
                }}
                onKeyDown={(e) => {
                  if (e.key === "Enter" && !isEditing) {
                    onSelectConversation(conv.id);
                    if (onCloseMobile) onCloseMobile();
                  }
                }}
              >
                <div className="copilot-sidebar-item-row">
                  <MessageSquare size={14} className="copilot-sidebar-item-icon" />
                  {isEditing ? (
                    <div
                      className="copilot-sidebar-rename-box"
                      onClick={(e) => e.stopPropagation()}
                    >
                      <input
                        type="text"
                        value={editingTitle}
                        onChange={(e) => setEditingTitle(e.target.value)}
                        onKeyDown={handleRenameKeyDown}
                        maxLength={150}
                        autoFocus
                      />
                      <button
                        type="button"
                        onClick={commitRename}
                        aria-label="Save title"
                      >
                        <Check size={13} />
                      </button>
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setEditingId(null);
                        }}
                        aria-label="Cancel rename"
                      >
                        <X size={13} />
                      </button>
                    </div>
                  ) : (
                    <>
                      <span className="copilot-sidebar-item-title" title={conv.title}>
                        {conv.title}
                      </span>
                      <div className="copilot-sidebar-item-actions">
                        <button
                          type="button"
                          onClick={(e) => beginRename(conv, e)}
                          title="Rename conversation"
                          aria-label="Rename conversation"
                        >
                          <Pencil size={12} />
                        </button>
                        <button
                          type="button"
                          onClick={(e) => requestDelete(conv.id, e)}
                          title="Delete conversation"
                          aria-label="Delete conversation"
                        >
                          <Trash2 size={12} />
                        </button>
                      </div>
                    </>
                  )}
                </div>

                {isConfirming ? (
                  <div
                    className="copilot-sidebar-confirm"
                    onClick={(e) => e.stopPropagation()}
                  >
                    <span>Delete this chat?</span>
                    <div className="copilot-sidebar-confirm-btns">
                      <button
                        type="button"
                        className="is-danger"
                        onClick={(e) => confirmDelete(conv.id, e)}
                      >
                        Delete
                      </button>
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setConfirmDeleteId(null);
                        }}
                      >
                        Cancel
                      </button>
                    </div>
                  </div>
                ) : (
                  <div className="copilot-sidebar-item-meta">
                    <span>{conv.messageCount || 0} msgs</span>
                    <span>{formatShortDate(conv.updatedAt)}</span>
                  </div>
                )}
              </div>
            );
          })
        )}
      </div>
    </aside>
  );
}

export default CopilotSidebar;
