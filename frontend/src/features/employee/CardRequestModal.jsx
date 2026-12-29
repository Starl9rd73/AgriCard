import React from "react";
import { Camera, Upload, Lock, ArrowRight } from "lucide-react";
import { Button, Field, Modal } from "../../components/Ui";
import { compressPortrait } from "../../lib/portrait";

export function CardRequestModal({
  user,
  latestRequest,
  photo,
  setPhoto,
  busy,
  run,
  onSubmit,
  onClose,
}) {
  return (
    <Modal title="Yêu cầu cấp thẻ" onClose={() => !busy && onClose()}>
      <form onSubmit={onSubmit}>
        <div className="photo-upload">
          {photo ? <img src={photo} /> : <Camera size={32} />}
          <label className="btn secondary small">
            <Upload size={16} />
            Chọn ảnh
            <input
              type="file"
              accept="image/*"
              hidden
              onChange={(e) =>
                run(async () => setPhoto(await compressPortrait(e.target.files[0])))
              }
            />
          </label>
          <small>
            Tự cắt ảnh 160 × 200, nén JPEG dưới 12 KB để lưu trên thẻ.
          </small>
        </div>

        <Field label="Họ và tên">
          <input
            name="fullName"
            required
            maxLength={80}
            defaultValue={latestRequest?.full_name || user.name}
          />
        </Field>

        <div className="form-grid">
          <Field label="Ngày sinh">
            <input
              type="date"
              name="dob"
              required
              max={new Date().toISOString().slice(0, 10)}
              defaultValue={String(latestRequest?.dob || "").slice(0, 10)}
            />
          </Field>
          <Field label="CCCD">
            <input
              name="cccd"
              required
              inputMode="numeric"
              pattern="[0-9]{12}"
              maxLength={12}
              placeholder="12 chữ số"
              defaultValue={latestRequest?.cccd}
            />
          </Field>
        </div>

        <div className="form-grid">
          <Field label="PIN thẻ">
            <input
              name="pin"
              type="password"
              required
              inputMode="numeric"
              pattern="[0-9]{4,8}"
              maxLength={8}
              autoComplete="new-password"
            />
          </Field>
          <Field label="Nhập lại PIN">
            <input
              name="confirmPin"
              type="password"
              required
              inputMode="numeric"
              pattern="[0-9]{4,8}"
              maxLength={8}
              autoComplete="new-password"
            />
          </Field>
        </div>

        <div className="info-note">
          <Lock size={18} />
          Đây là PIN chính thức của thẻ. Không hiển thị cho admin; được nạp cùng
          hồ sơ khi cấp thẻ.
        </div>

        <Button type="submit" disabled={busy} variant="full">
          {busy ? "Đang gửi…" : "Gửi yêu cầu cấp thẻ"}
          <ArrowRight size={17} />
        </Button>
      </form>
    </Modal>
  );
}
