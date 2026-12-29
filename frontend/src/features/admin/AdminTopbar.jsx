import React from "react";
import { ChevronRight, RefreshCw, Plus } from "lucide-react";
import { Button } from "../../components/Ui";
import { CREATE_BUTTON_LABELS, PAGE_SUBTITLES } from "./adminConfig";

export function AdminTopbar({ title, userName }) {
  return (
    <header className="topbar">
      <span>
        Trang trại <ChevronRight size={14} /> <strong>{title}</strong>
      </span>
      <div>
        <span className="environment">
          <span className="live-dot" />
          Hệ thống ảo
        </span>
        <span className="avatar">AD</span>
        <div className="user-name">
          {userName}
          <small>Quản trị viên</small>
        </div>
      </div>
    </header>
  );
}

export function AdminPageHeading({ page, title, onRefresh, onCreate }) {
  const createLabel = CREATE_BUTTON_LABELS[page];
  return (
    <div className="page-heading">
      <div>
        <span className="eyebrow">AN NHIÊN WORKSPACE</span>
        <h1>{title}</h1>
        <p className="muted">{PAGE_SUBTITLES[page]}</p>
      </div>
      <div className="heading-actions">
        <Button variant="secondary" onClick={onRefresh}>
          <RefreshCw size={16} />
          Làm mới
        </Button>
        {createLabel && (
          <Button onClick={onCreate}>
            <Plus size={17} />
            {createLabel}
          </Button>
        )}
      </div>
    </div>
  );
}
