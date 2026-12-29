const MAX_SOURCE_BYTES = 10 * 1024 * 1024;
const TARGET_WIDTH = 160;
const TARGET_HEIGHT = 200;
const MAX_CARD_JPEG_BYTES = 12288;

/** Center-crops an uploaded image to 160x200 and compresses JPEG to <= 12 KB for Java Card EEPROM. */
export async function compressPortrait(file) {
  if (!file || !file.type.startsWith("image/")) {
    throw Error("Vui lòng chọn tệp ảnh.");
  }
  if (file.size > MAX_SOURCE_BYTES) {
    throw Error("Ảnh gốc tối đa 10 MB.");
  }

  const image = await createImageBitmap(file);
  const canvas = document.createElement("canvas");
  canvas.width = TARGET_WIDTH;
  canvas.height = TARGET_HEIGHT;

  const ctx = canvas.getContext("2d");
  ctx.fillStyle = "#eef3ed";
  ctx.fillRect(0, 0, TARGET_WIDTH, TARGET_HEIGHT);

  const scale = Math.max(TARGET_WIDTH / image.width, TARGET_HEIGHT / image.height);
  ctx.drawImage(
    image,
    (TARGET_WIDTH - image.width * scale) / 2,
    (TARGET_HEIGHT - image.height * scale) / 2,
    image.width * scale,
    image.height * scale,
  );
  image.close();

  for (let q = 0.85; q >= 0.15; q -= 0.1) {
    const dataUrl = canvas.toDataURL("image/jpeg", q);
    if (atob(dataUrl.split(",")[1]).length <= MAX_CARD_JPEG_BYTES) {
      return dataUrl;
    }
  }
  throw Error("Ảnh quá nhiều chi tiết. Vui lòng chọn ảnh khác.");
}
