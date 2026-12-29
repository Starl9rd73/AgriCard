import React, { useState, useEffect, useCallback, useRef } from "react";
import { Search } from "lucide-react";
import { api } from "../../lib/api";
import { labels } from "../../lib/constants";
import { Modal } from "../../components/Ui";
import { Logs } from "../../components/LogsTable";
import {
  ADMIN_MENU,
  MODAL_TITLES,
  STATUS_FILTER_OPTIONS,
  WIDE_MODALS,
} from "./adminConfig";
import { AdminSidebar } from "./AdminSidebar";
import { AdminTopbar, AdminPageHeading } from "./AdminTopbar";
import { OverviewTab } from "./OverviewTab";
import { UsersTab, CreateUserModal, EditUserModal } from "./UsersTab";
import { RequestsTab, ReviewRequestModal } from "./RequestsTab";
import { GroupsTab, GroupEditorModal } from "./GroupsTab";
import {
  CardsTab,
  RevokeCardModal,
  ReadCardModal,
  CryptoInspectModal,
} from "./CardsTab";
import { AreasTab, AddAreaModal, SampleSensorModal } from "./AreasTab";

export default function AdminPage({ user, logout, notify, run }) {
  const [page, setPage] = useState("overview");
  const [data, setData] = useState(null);
  const [areas, setAreas] = useState([]);
  const [groups, setGroups] = useState([]);
  const [modal, setModal] = useState(null);
  const [busy, setBusy] = useState(false);
  const [query, setQuery] = useState("");
  const [status, setStatus] = useState("ALL");
  const currentPage = useRef(page);
  currentPage.current = page;

  function navigate(next) {
    setData(null);
    setPage(next);
  }

  const load = useCallback(
    () =>
      run(async () => {
        const [pageData, allAreas, allGroups] = await Promise.all([
          api("/admin/" + page),
          api("/admin/areas"),
          api("/admin/groups"),
        ]);
        if (currentPage.current !== page) return;
        setData(pageData);
        setAreas(allAreas);
        setGroups(allGroups);
      }),
    [page],
  );

  useEffect(() => {
    setData(null);
    setQuery("");
    setStatus("ALL");
    load();
  }, [page]);

  async function mutate(path, body, message, method = "POST") {
    setBusy(true);
    const result = await run(async () => {
      const response = await api(path, method, body);
      notify(message);
      setModal(null);
      await load();
      return response;
    });
    setBusy(false);
    return result;
  }

  const filteredList = Array.isArray(data)
    ? data.filter(
        (item) =>
          JSON.stringify(item).toLowerCase().includes(query.toLowerCase()) &&
          (status === "ALL" || item.status === status),
      )
    : [];

  const title = ADMIN_MENU.find((x) => x[0] === page)[1];
  const statusOptions = STATUS_FILTER_OPTIONS[page];

  function renderModalContent() {
    switch (modal.type) {
      case "users":
        return <CreateUserModal busy={busy} notify={notify} mutate={mutate} />;
      case "editUser":
        return (
          <EditUserModal
            user={modal.user}
            groups={groups}
            busy={busy}
            mutate={mutate}
          />
        );
      case "groups":
        return (
          <GroupEditorModal
            group={modal.group}
            areas={areas}
            busy={busy}
            onSave={(body) =>
              mutate(
                "/admin/groups",
                body,
                "Đã lưu bộ quyền. Áp dụng ngay cho nhân viên được gán.",
              )
            }
          />
        );
      case "areas":
        return <AddAreaModal busy={busy} mutate={mutate} />;
      case "review":
        return (
          <ReviewRequestModal
            request={modal.request}
            groups={groups}
            busy={busy}
            mutate={mutate}
          />
        );
      case "revoke":
        return <RevokeCardModal card={modal.card} busy={busy} mutate={mutate} />;
      case "readCard":
        return <ReadCardModal card={modal.card} />;
      case "crypto":
        return <CryptoInspectModal card={modal.card} />;
      case "sample":
        return (
          <SampleSensorModal sensor={modal.sensor} busy={busy} mutate={mutate} />
        );
      default:
        return null;
    }
  }

  return (
    <div className="admin-shell">
      <AdminSidebar page={page} onNavigate={navigate} onLogout={logout} />

      <main className="admin-main">
        <AdminTopbar title={title} userName={user.name} />

        <div className="content">
          <AdminPageHeading
            page={page}
            title={title}
            onRefresh={load}
            onCreate={() => setModal({ type: page })}
          />

          {!data ? (
            <div className="loading-panel">
              <span className="spinner" />
              Đang tải dữ liệu…
            </div>
          ) : page === "overview" ? (
            <OverviewTab data={data} areas={areas} onNavigate={navigate} />
          ) : (
            <>
              <div className="toolbar">
                <div className="search">
                  <Search size={17} />
                  <input
                    aria-label="Tìm kiếm"
                    placeholder="Tìm kiếm…"
                    value={query}
                    onChange={(e) => setQuery(e.target.value)}
                  />
                </div>
                {statusOptions && (
                  <select
                    aria-label="Lọc trạng thái"
                    value={status}
                    onChange={(e) => setStatus(e.target.value)}
                  >
                    <option value="ALL">Tất cả trạng thái</option>
                    {statusOptions.map((code) => (
                      <option key={code} value={code}>
                        {labels[code]}
                      </option>
                    ))}
                  </select>
                )}
                <span className="muted">{filteredList.length} kết quả</span>
              </div>

              {page === "users" && (
                <UsersTab
                  users={filteredList}
                  onManage={(u) => setModal({ type: "editUser", user: u })}
                />
              )}
              {page === "requests" && (
                <RequestsTab
                  requests={filteredList}
                  onReview={(q) => setModal({ type: "review", request: q })}
                />
              )}
              {page === "groups" && (
                <GroupsTab
                  groups={filteredList}
                  onEdit={(g) => setModal({ type: "groups", group: g })}
                />
              )}
              {page === "cards" && (
                <CardsTab
                  cards={filteredList}
                  run={run}
                  mutate={mutate}
                  onOpenModal={setModal}
                />
              )}
              {page === "areas" && (
                <AreasTab
                  areas={filteredList}
                  mutate={mutate}
                  onSampleSensor={(sensor) =>
                    setModal({ type: "sample", sensor })
                  }
                />
              )}
              {page === "logs" && <Logs rows={filteredList} />}
            </>
          )}
        </div>

        <footer className="page-footer">
          AgriCard Workspace{" "}
          <span>Thiết bị và thẻ trong môi trường mô phỏng</span>
        </footer>
      </main>

      {modal && (
        <Modal
          title={MODAL_TITLES[modal.type]}
          onClose={() => !busy && setModal(null)}
          wide={WIDE_MODALS.includes(modal.type)}
        >
          {renderModalContent()}
        </Modal>
      )}
    </div>
  );
}
