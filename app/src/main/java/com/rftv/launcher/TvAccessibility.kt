package com.rftv.launcher

import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.RadioButton

/** Accessibility semantics for custom-painted controls; native click/focus/enable behavior stays unchanged. */
internal object TvAccessibility {
    fun button(view: View, selected: (() -> Boolean)? = null) =
        role(view, Button::class.java.name, selected = selected)
    fun choice(view: View, checked: () -> Boolean) =
        role(view, RadioButton::class.java.name, checked = checked)
    fun membership(view: View, checked: () -> Boolean) =
        role(view, CheckBox::class.java.name, checked = checked)

    private fun role(view: View, className: String, selected: (() -> Boolean)? = null,
                     checked: (() -> Boolean)? = null) {
        view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        view.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = className
                selected?.let { info.isSelected = it() }
                checked?.let {
                    info.isCheckable = true
                    info.isChecked = it()
                }
            }
        }
    }
}
