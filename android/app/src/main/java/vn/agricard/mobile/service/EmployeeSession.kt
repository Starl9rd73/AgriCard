package vn.agricard.mobile.service

import vn.agricard.mobile.model.EmployeeOverview

enum class EmployeeTab {
    HOME,
    CARD,
    ACCOUNT,
    REQUEST
}

data class CardRequestDraft(
    val fullName: String = "",
    val dob: String = "",
    val cccd: String = "",
    val portraitDataUrl: String = ""
)

/** In-memory session and navigation state holder for the authenticated Employee workflow. */
class EmployeeSession {
    var username: String = ""
    var employeeName: String = ""
    var currentTab: EmployeeTab = EmployeeTab.HOME
    var overview: EmployeeOverview? = null
    var draft: CardRequestDraft = CardRequestDraft()

    fun startDraftFromLatest() {
        val latest = overview?.latestRequest
        draft = CardRequestDraft(
            fullName = latest?.fullName?.ifBlank { employeeName } ?: employeeName,
            dob = latest?.dob.orEmpty(),
            cccd = latest?.cccd.orEmpty(),
            portraitDataUrl = ""
        )
    }

    fun clearDraftPortrait() {
        draft = draft.copy(portraitDataUrl = "")
    }

    fun clearSession() {
        overview = null
        draft = CardRequestDraft()
        currentTab = EmployeeTab.HOME
    }

    fun shortGreetingName(): String =
        employeeName.split(' ').takeLast(2).joinToString(" ")
}
