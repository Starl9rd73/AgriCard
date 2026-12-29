package vn.agricard.mobile.service

import org.json.JSONObject
import vn.agricard.mobile.ApiClient
import vn.agricard.mobile.ApiFailure
import vn.agricard.mobile.model.AuthResult
import vn.agricard.mobile.model.CardRequestSubmission
import vn.agricard.mobile.model.EmployeeOverview

/** Service layer encapsulating all Employee REST endpoints and mapping JSON to domain models. */
class EmployeeService(private val client: ApiClient) {

    val serverUrl: String
        get() = client.server

    val isAuthenticated: Boolean
        get() = client.token.isNotEmpty()

    fun updateServerUrl(serverUrl: String) {
        client.server = serverUrl
        client.token = ""
    }

    fun clearToken() {
        client.token = ""
    }

    fun login(username: String, password: String): AuthResult {
        val payload = JSONObject()
            .put("username", username)
            .put("password", password)
        val result = AuthResult.fromJson(client.call("/auth/login", payload))
        if (result.role != ROLE_EMPLOYEE) {
            throw ApiFailure(403, "App này dành cho nhân viên. Admin sử dụng giao diện web.")
        }
        client.token = result.token
        return result
    }

    fun fetchOverview(): EmployeeOverview =
        EmployeeOverview.fromJson(client.call("/employee/overview"))

    fun submitCardRequest(submission: CardRequestSubmission) {
        client.call("/employee/requests", submission.toJson())
    }

    fun changePassword(oldPassword: String, newPassword: String) {
        val payload = JSONObject()
            .put("oldPassword", oldPassword)
            .put("newPassword", newPassword)
        client.call("/me/password", payload)
    }

    fun logout() {
        client.call("/auth/logout", JSONObject())
    }

    private companion object {
        const val ROLE_EMPLOYEE = "NV"
    }
}
