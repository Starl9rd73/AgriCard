package vn.agricard.mobile.ui

import android.widget.LinearLayout

/** Polymorphic screen contract rendered inside EmployeeShellView. */
interface EmployeeScreen {
    val title: String
    val subtitle: String
    val showNavigation: Boolean
        get() = true

    fun render(container: LinearLayout)
}
