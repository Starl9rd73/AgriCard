import React from "react";
import { Sprout, CheckCircle2 } from "lucide-react";
import { Badge, Button, Empty } from "../../components/Ui";
import { api } from "../../lib/api";
import { fmt } from "../../lib/constants";

const PROFILE_FIELD_LABELS = [
  "Mã thẻ",
  "Mã nhân viên",
  "Họ tên không dấu",
  "Ngày sinh",
  "CCCD",
];

function ProfileFields({ profile, record }) {
  let offset = 0;
  return (
    <div className="crypto-fields">
      {profile.split("|").map((value, i) => {
        const start = offset;
        offset += value.length + 1;
        // GCM preserves message length. A field may cross a 200-byte record boundary.
        const fits = start + value.length <= 200;
        return (
          <div className="crypto-field" key={i}>
            <strong>{PROFILE_FIELD_LABELS[i] || "Trường " + (i + 1)}</strong>
            <span>{value}</span>
            <small>
              Byte {start}–{start + value.length - 1} trong hồ sơ ASCII
            </small>
            <code>
              {fits
                ? record.slice(24 + start * 2, 24 + (start + value.length) * 2)
                : "Nằm ở các bản ghi tiếp theo"}
            </code>
            <small>
              Đoạn ciphertext tương ứng; dùng chung nonce/tag của bản ghi.
            </small>
          </div>
        );
      })}
    </div>
  );
}

export function CardsTab({ cards, run, mutate, onOpenModal }) {
  return (
    <div className="group-grid">
      {cards.map((c) => (
        <section className="panel issued-card" key={c.id}>
          <div className="card-green">
            <div className="card-brand">
              <Sprout size={20} /> AGRICARD <Badge status={c.status} />
            </div>
            <div className="card-identity">
              <img src={c.photo} />
              <div>
                <small>THẺ NHÂN VIÊN</small>
                <h3>{c.full_name}</h3>
                <span>{c.serial}</span>
              </div>
            </div>
            <small>AN NHIÊN FARM · JAVA CARD</small>
          </div>
          <div className="issued-footer">
            <span>Cấp ngày {fmt(c.issued_at)}</span>
            <div>
              {c.status === "ACTIVE" && (
                <>
                  <Button
                    variant="small secondary"
                    onClick={() =>
                      mutate(
                        "/admin/cards/" + c.id + "/status",
                        { status: "LOCKED" },
                        "Đã khóa thẻ",
                      )
                    }
                  >
                    Khóa
                  </Button>
                  <Button
                    variant="small secondary"
                    onClick={async () => {
                      const d = await run(() =>
                        api("/admin/cards/" + c.id + "/read", "POST"),
                      );
                      if (d) onOpenModal({ type: "readCard", card: d });
                    }}
                  >
                    Đọc thẻ
                  </Button>
                  <Button
                    variant="small secondary"
                    disabled={c.crypto_version !== 2}
                    onClick={async () => {
                      const d = await run(() =>
                        api("/admin/cards/" + c.id + "/crypto", "POST"),
                      );
                      if (d) onOpenModal({ type: "crypto", card: d });
                    }}
                  >
                    Kiểm tra AES / RSA
                  </Button>
                </>
              )}
              {c.status === "LOCKED" && (
                <Button
                  variant="small secondary"
                  onClick={() =>
                    mutate(
                      "/admin/cards/" + c.id + "/status",
                      { status: "ACTIVE" },
                      "Đã mở thẻ",
                    )
                  }
                >
                  Mở khóa
                </Button>
              )}
              {["ACTIVE", "LOCKED", "PIN_BLOCKED"].includes(c.status) && (
                <Button
                  variant="small danger"
                  onClick={() => onOpenModal({ type: "revoke", card: c })}
                >
                  Thu hồi
                </Button>
              )}
            </div>
          </div>
        </section>
      ))}
      {!cards.length && (
        <Empty
          title="Chưa có thẻ"
          text="Duyệt yêu cầu để phát hành thẻ đầu tiên."
        />
      )}
    </div>
  );
}

export function RevokeCardModal({ card, busy, mutate }) {
  return (
    <>
      <p>
        Thu hồi thẻ <strong>{card.serial}</strong> của {card.full_name}? Nhân
        viên sẽ phải gửi yêu cầu cấp lại và phiên kiosk hiện tại bị hủy.
      </p>
      <Button
        variant="danger full"
        disabled={busy}
        onClick={() =>
          mutate(
            "/admin/cards/" + card.id + "/status",
            { status: "REVOKED" },
            "Đã thu hồi thẻ",
          )
        }
      >
        Xác nhận thu hồi
      </Button>
    </>
  );
}

export function ReadCardModal({ card }) {
  return (
    <>
      <img className="read-photo" src={card.photo} />
      <p className="info-note">
        <CheckCircle2 size={18} />
        {card.source}
      </p>
      <pre className="profile-text">{card.profile}</pre>
      <p className="muted">
        Ảnh và hồ sơ vừa được đọc trực tiếp qua APDU, không lấy từ bản ảnh trong
        DB.
      </p>
    </>
  );
}

export function CryptoInspectModal({ card }) {
  const evidenceItems = [
    ["AID của nhân viên", card.aid],
    ["Hồ sơ lưu trong thẻ — bản ghi mã hóa", card.profileRecord],
    ["Ảnh lưu trong thẻ — bản ghi mã hóa", card.photoRecord],
    ["Thử thách ngẫu nhiên — 32 byte", card.challenge],
    ["Chữ ký RSA từ thẻ — 256 byte", card.signature],
    ["Khóa công khai đã đăng ký — X.509 / Base64", card.publicKey],
  ];

  return (
    <div className="crypto-evidence">
      <p className="info-note">
        <CheckCircle2 size={18} /> RSA hợp lệ · Thử thách mới cho mỗi lần kiểm
        tra
      </p>
      <p>
        <strong>{card.serial}</strong> · {card.algorithm}
      </p>
      <p className="muted">
        Nguồn: {card.source}. Các bản ghi dưới đây được đọc trực tiếp từ vùng
        lưu mã hóa của applet, không phải mã hóa lại ở trình duyệt.
      </p>
      <div className="crypto-profile">
        <img className="read-photo" src={card.photo} alt="Ảnh giải mã từ thẻ" />
        <div>
          <strong>Hồ sơ sau khi applet giải mã AES</strong>
          <pre className="profile-text">{card.profile}</pre>
        </div>
      </div>
      <ProfileFields profile={card.profile} record={card.profileRecord} />
      <p className="muted">
        Các trường được ghép bằng dấu | rồi mã hóa theo đoạn, không mã hóa độc
        lập từng trường. Các byte đệm 0 cũng được mã hóa.
      </p>
      <p className="muted">
        Mỗi bản ghi: nonce 12 byte | ciphertext 200 byte | GCM tag 16 byte. Hiển
        thị bản ghi đầu của từng loại dữ liệu; hồ sơ và ảnh bên trên đã đọc đủ
        các đoạn.
      </p>
      {evidenceItems.map(([label, value]) => (
        <div key={label}>
          <strong>{label}</strong>
          <pre className="profile-text">{value}</pre>
        </div>
      ))}
      <p className="muted">
        Khóa AES và khóa riêng RSA không được xuất khỏi applet. Đây là bảo vệ dữ
        liệu lưu trữ và xác thực thẻ; chưa phải mã hóa đường truyền APDU.
      </p>
    </div>
  );
}
