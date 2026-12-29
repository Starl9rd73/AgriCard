import React from "react";
import { actionLabels, fmt } from "../lib/constants";
import { Badge, Empty } from "./Ui";

export function Logs({ rows }) {
  return (
    <section className="panel table-wrap">
      {rows.length ? (
        <table>
          <thead>
            <tr>
              <th>Thời gian</th>
              <th>Người thực hiện</th>
              <th>Area / Thiết bị</th>
              <th>Thao tác</th>
              <th>Kết quả</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((l) => (
              <tr key={l.id}>
                <td>{fmt(l.created_at)}</td>
                <td>{l.full_name || "Hệ thống tự động"}</td>
                <td>
                  {l.area_name || "—"}
                  <small>{l.device_name}</small>
                </td>
                <td>
                  <strong>{actionLabels[l.action] || l.action}</strong>
                  <small>{l.detail}</small>
                </td>
                <td>
                  <Badge status={l.status} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <Empty
          title="Chưa có lịch sử"
          text="Các thao tác tại khu vực sẽ được ghi nhận tại đây."
        />
      )}
    </section>
  );
}
