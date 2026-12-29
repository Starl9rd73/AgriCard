import React from "react";
import { Badge, Button, Field } from "../../components/Ui";

export function UsersTab({ users, onManage }) {
  return (
    <section className="panel table-wrap">
      <table>
        <thead>
          <tr>
            <th>Nhân viên</th>
            <th>Tài khoản</th>
            <th>Bộ quyền</th>
            <th>Trạng thái</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {users.map((u) => (
            <tr key={u.id}>
              <td>
                <div className="person">
                  <span className="avatar pale">{u.full_name.slice(0, 1)}</span>
                  <div>
                    <strong>{u.full_name}</strong>
                    <small>
                      {u.role === "ADMIN"
                        ? "Quản trị viên"
                        : "NV" + String(u.id).padStart(3, "0")}
                    </small>
                  </div>
                </div>
              </td>
              <td>{u.username}</td>
              <td>{u.group_name || "Chưa cấp"}</td>
              <td>
                <Badge status={u.active ? "ACTIVE" : "LOCKED"} />
              </td>
              <td>
                {u.role !== "ADMIN" && (
                  <Button variant="small secondary" onClick={() => onManage(u)}>
                    Quản lý
                  </Button>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
}

export function CreateUserModal({ busy, notify, mutate }) {
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        const form = e.currentTarget;
        const { fullName, username, password, confirmPassword } =
          Object.fromEntries(new FormData(form));
        if (confirmPassword !== password) {
          form.elements.confirmPassword.focus();
          return notify("Mật khẩu xác nhận chưa khớp.", true);
        }
        mutate(
          "/admin/users",
          { fullName, username, password },
          "Đã tạo tài khoản nhân viên",
        );
      }}
    >
      <Field label="Họ và tên">
        <input name="fullName" required maxLength={80} />
      </Field>
      <Field label="Tên tài khoản">
        <input name="username" required pattern="[a-zA-Z0-9_.-]{3,40}" />
      </Field>
      <Field
        label="Mật khẩu ban đầu"
        hint="Tối thiểu 8 ký tự. Bàn giao riêng cho nhân viên."
      >
        <input
          name="password"
          type="password"
          autoComplete="new-password"
          required
          minLength={8}
        />
      </Field>
      <Field label="Xác nhận mật khẩu">
        <input
          name="confirmPassword"
          type="password"
          autoComplete="new-password"
          required
        />
      </Field>
      <Button type="submit" disabled={busy} variant="full">
        Tạo tài khoản
      </Button>
    </form>
  );
}

export function EditUserModal({ user, groups, busy, mutate }) {
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        const f = new FormData(e.target);
        mutate(
          "/admin/users/" + user.id,
          {
            groupId: f.get("groupId") ? Number(f.get("groupId")) : null,
            active: f.has("active"),
          },
          "Đã cập nhật nhân viên",
          "PUT",
        );
      }}
    >
      <p>
        <strong>{user.full_name}</strong> · @{user.username}
      </p>
      <Field label="Bộ quyền">
        <select name="groupId" defaultValue={user.group_id || ""}>
          <option value="">Chưa cấp quyền</option>
          {groups.map((g) => (
            <option key={g.id} value={g.id}>
              {g.name}
            </option>
          ))}
        </select>
      </Field>
      <label className="check-label">
        <input type="checkbox" name="active" defaultChecked={user.active} />
        Tài khoản đang hoạt động
      </label>
      <Button type="submit" disabled={busy} variant="full">
        Lưu thay đổi
      </Button>
    </form>
  );
}
