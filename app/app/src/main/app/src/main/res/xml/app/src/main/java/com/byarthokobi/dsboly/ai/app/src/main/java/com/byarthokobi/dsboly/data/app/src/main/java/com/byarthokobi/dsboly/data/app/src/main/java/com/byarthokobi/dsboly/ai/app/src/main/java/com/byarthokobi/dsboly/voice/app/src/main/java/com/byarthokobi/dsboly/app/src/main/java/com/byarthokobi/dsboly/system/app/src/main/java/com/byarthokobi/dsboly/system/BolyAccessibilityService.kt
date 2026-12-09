package com.byarthokobi.dsboly.system

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class BolyAccessibilityService : AccessibilityService() {
    companion object {
        var instance: BolyAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    fun goHome() {
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    fun goBack() {
        performGlobalAction(GLOBAL_ACTION_BACK)
    }
}
