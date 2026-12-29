import React, { useState } from "react";
import { ShieldCheck, Users, MapPin, ArrowUpRight } from "lucide-react";
import { Button, Empty, Field } from "../../components/Ui";
import { actions } from "../../lib/constants";

export function GroupsTab({ groups, onEdit }) {
  return (
    <div className="group-grid">
      {groups.map((g) => (
        <section className="panel group-card" key={g.id}>
          <span className="circle-icon">
            <ShieldCheck />
          </span>
          <h2>{g.name}</h2>
          <p className="muted">
            {g.description || "Bộ quyền theo ma trận khu vực và thao tác."}
          </p>
          <div className="group-metrics">
            <span>
              <Users size={16} />
              {g.members} nhân viên
            </span>
            <span>
              <MapPin size={16} />
              {new Set(g.entries.map((e) => e.area_id)).size} area
            </span>
          </div>
          <Button variant="secondary full" onClick={() => onEdit(g)}>
            Xem & sửa ma trận <ArrowUpRight size={16} />
          </Button>
        </section>
      ))}
      {!groups.length && <Empty title="Chưa có bộ quyền" />}
    </div>
  );
}

export function GroupEditorModal({ group, areas, busy, onSave }) {
  const [selected, setSelected] = useState(
    () =>
      new Set((group?.entries || []).map((e) => e.area_id + ":" + e.action)),
  );

  function toggle(key) {
    setSelected((old) => {
      const next = new Set(old);
      next.has(key) ? next.delete(key) : next.add(key);
      return next;
    });
  }

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        const form = Object.fromEntries(new FormData(e.target));
        onSave({
          ...form,
          id: group?.id,
          entries: [...selected].map((k) => {
            const [areaId, action] = k.split(":");
            return { areaId: Number(areaId), action };
          }),
        });
      }}
    >
      <Field label="Tên bộ quyền">
        <input name="name" required defaultValue={group?.name} />
      </Field>
      <Field label="Mô tả">
        <input name="description" defaultValue={group?.description} />
      </Field>
      <div className="info-note">
        <ShieldCheck size={18} />
        Có ít nhất một quyền tại area thì nhân viên thấy được area và toàn bộ
        lịch sử của area đó.
      </div>
      <div className="table-wrap">
        <table className="matrix">
          <thead>
            <tr>
              <th>Area</th>
              {Object.entries(actions).map(([k, v]) => (
                <th key={k}>{v}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {areas.map((a) => (
              <tr key={a.id}>
                <td>
                  <strong>{a.name}</strong>
                </td>
                {Object.keys(actions).map((op) => (
                  <td key={op}>
                    <input
                      aria-label={a.name + " " + actions[op]}
                      type="checkbox"
                      checked={selected.has(a.id + ":" + op)}
                      onChange={() => toggle(a.id + ":" + op)}
                    />
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="muted">
        Sửa bộ quyền áp dụng ngay cho {group?.members || 0} nhân viên đang sử
        dụng.
      </p>
      <Button type="submit" disabled={busy} variant="full">
        Lưu bộ quyền
      </Button>
    </form>
  );
}
