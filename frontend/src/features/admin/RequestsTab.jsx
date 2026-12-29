import React, { useState } from "react";
import { ChevronRight, CreditCard, Lock } from "lucide-react";
import { Badge, Button, Empty, Field } from "../../components/Ui";
import { fmt } from "../../lib/constants";

export function RequestsTab({ requests, onReview }) {
  return (
    <section className="panel table-wrap">
      {requests.length ? (
        <table>
          <thead>
            <tr>
              <th>Nhân viên</th>
              <th>CCCD</th>
              <th>Ngày gửi</th>
              <th>Trạng thái</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {requests.map((q) => (
              <tr key={q.id}>
                <td>
                  <div className="person">
                    <img className="avatar" src={q.photo} />
                    <div>
                      <strong>{q.full_name}</strong>
                      <small>@{q.username}</small>
                    </div>
                  </div>
                </td>
                <td>••••••••{q.cccd.slice(-4)}</td>
                <td>{fmt(q.created_at)}</td>
                <td>
                  <Badge status={q.status} />
                </td>
                <td>
                  <Button variant="small secondary" onClick={() => onReview(q)}>
                    Xem hồ sơ <ChevronRight size={14} />
                  </Button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <Empty
          title="Chưa có yêu cầu"
          text="Hồ sơ nhân viên gửi từ app sẽ xuất hiện tại đây."
        />
      )}
    </section>
  );
}

export function ReviewRequestModal({ request: q, groups, busy, mutate }) {
  const [group, setGroup] = useState("");
  const [note, setNote] = useState("");
  const actionable = ["PENDING", "FAILED"].includes(q.status);
  const description = groups
    .find((g) => String(g.id) === group)
    ?.description?.trim();

  return (
    <>
      <div className="review-layout">
        <div>
          <img className="review-photo" src={q.photo} />
          <h3>{q.full_name}</h3>
          <dl>
            <dt>Tài khoản</dt>
            <dd>{q.username}</dd>
            <dt>Ngày sinh</dt>
            <dd>{String(q.dob).slice(0, 10)}</dd>
            <dt>CCCD</dt>
            <dd>{q.cccd}</dd>
            <dt>Ngày gửi</dt>
            <dd>{fmt(q.created_at)}</dd>
          </dl>
          <Badge status={q.status} />
        </div>
        <div>
          <div className="info-note">
            <Lock size={18} />
            PIN đã được cung cấp và mã hóa. Admin không xem được PIN.
          </div>
          {q.note && <div className="warning-note">{q.note}</div>}
          {actionable && (
            <>
              <Field label="Bộ quyền cấp cho nhân viên">
                <select value={group} onChange={(e) => setGroup(e.target.value)}>
                  <option value="">Chọn bộ quyền</option>
                  {groups.map((g) => (
                    <option key={g.id} value={g.id}>
                      {g.name}
                    </option>
                  ))}
                </select>
              </Field>
              {description && (
                <div className="permission-preview">{description}</div>
              )}
              <Field
                label="Ghi chú xử lý"
                hint="Bắt buộc khi từ chối hoặc yêu cầu bổ sung."
              >
                <textarea
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder="Nhập lý do hoặc thông tin cần bổ sung"
                />
              </Field>
            </>
          )}
        </div>
      </div>

      {actionable && (
        <>
          <div className="modal-actions">
            <Button
              variant="secondary"
              disabled={busy || !note.trim()}
              onClick={() =>
                mutate(
                  "/admin/requests/" + q.id + "/review",
                  { status: "REVISION", note },
                  "Đã yêu cầu bổ sung",
                )
              }
            >
              Yêu cầu bổ sung
            </Button>
            <Button
              variant="danger"
              disabled={busy || !note.trim()}
              onClick={() =>
                mutate(
                  "/admin/requests/" + q.id + "/review",
                  { status: "REJECTED", note },
                  "Đã từ chối yêu cầu",
                )
              }
            >
              Từ chối
            </Button>
            <Button
              disabled={busy || !group}
              onClick={() =>
                mutate(
                  "/admin/requests/" + q.id + "/issue",
                  { groupId: Number(group) },
                  "Đã ghi và kiểm tra thẻ thành công!",
                )
              }
            >
              <CreditCard size={17} />
              {busy ? "Đang ghi và kiểm tra thẻ…" : "Duyệt và cấp thẻ"}
            </Button>
          </div>
          {busy && (
            <p className="muted">
              Tạo instance → nạp PIN, hồ sơ, ảnh → đọc lại xác minh. Vui lòng
              không đóng cửa sổ.
            </p>
          )}
        </>
      )}
    </>
  );
}
