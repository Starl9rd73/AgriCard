package vn.agricard.mobile.model

/** Status values for employee card requests and provisioned Java Cards. */
enum class CardStatus(val code: String, val displayLabel: String) {
    PENDING("PENDING", "Chờ duyệt"),
    REVISION("REVISION", "Cần bổ sung"),
    REJECTED("REJECTED", "Từ chối"),
    ISSUED("ISSUED", "Đã cấp"),
    PROVISIONING("PROVISIONING", "Đang ghi thẻ"),
    FAILED("FAILED", "Thất bại"),
    ACTIVE("ACTIVE", "Hoạt động"),
    LOCKED("LOCKED", "Đã khóa"),
    PIN_BLOCKED("PIN_BLOCKED", "PIN đã khóa"),
    REVOKED("REVOKED", "Đã thu hồi");

    val isLiveCard: Boolean
        get() = this == ACTIVE || this == LOCKED || this == PIN_BLOCKED

    val blocksNewRequest: Boolean
        get() = this == PENDING || this == PROVISIONING || this == FAILED

    companion object {
        fun fromCode(code: String): CardStatus? = entries.firstOrNull { it.code == code }

        fun displayLabelOf(code: String): String = fromCode(code)?.displayLabel ?: code
    }
}

/** RBAC permission actions granted per area to an employee group. */
enum class PermissionAction(val code: String, val displayLabel: String) {
    VIEW("VIEW", "Xem khu vực"),
    PUMP("PUMP", "Điều khiển bơm"),
    LIGHT("LIGHT", "Điều khiển đèn"),
    AUTO("AUTO", "Cấu hình tự động");

    companion object {
        fun displayLabelOf(code: String): String =
            entries.firstOrNull { it.code == code }?.displayLabel ?: VIEW.displayLabel
    }
}

/** Farm environmental sensor metrics. */
enum class SensorType(val code: String, val displayName: String) {
    TEMP("TEMP", "Nhiệt độ"),
    HUMIDITY("HUMIDITY", "Độ ẩm không khí"),
    SOIL("SOIL", "Độ ẩm đất"),
    LIGHT("LIGHT", "Ánh sáng");

    companion object {
        fun displayNameOf(code: String): String =
            entries.firstOrNull { it.code == code }?.displayName ?: code
    }
}

/** Audit log action labels shown in Kiosk history views. */
enum class AuditAction(val code: String, val displayLabel: String) {
    ON("ON", "Bật"),
    OFF("OFF", "Tắt"),
    AUTO("AUTO", "Cấu hình tự động"),
    IRRIGATE("IRRIGATE", "Tưới hẹn giờ"),
    IRRIGATION_END("IRRIGATION_END", "Kết thúc tưới"),
    AUTO_START("AUTO_START", "Bắt đầu tưới tự động"),
    AUTO_END("AUTO_END", "Kết thúc tưới tự động"),
    DENIED("DENIED", "Từ chối quyền");

    companion object {
        fun displayLabelOf(code: String): String =
            entries.firstOrNull { it.code == code }?.displayLabel ?: code
    }
}

/** Execution status of a device command or audit log record. */
enum class CommandStatus(val code: String, val displayLabel: String) {
    SUCCESS("SUCCESS", "Thành công"),
    FAILED("FAILED", "Thất bại"),
    SENT("SENT", "Đã gửi"),
    REJECTED("REJECTED", "Từ chối"),
    SUPERSEDED("SUPERSEDED", "Đã thay thế");

    val isFailure: Boolean
        get() = this == FAILED || this == REJECTED

    companion object {
        fun fromCode(code: String): CommandStatus? = entries.firstOrNull { it.code == code }

        fun displayLabelOf(code: String): String = fromCode(code)?.displayLabel ?: code
    }
}
