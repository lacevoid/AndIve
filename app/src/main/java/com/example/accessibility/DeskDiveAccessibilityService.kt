package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

class DeskDiveAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            _activePackage.value = pkg
        }
    }

    override fun onInterrupt() {
        halted.set(true)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
    }

    fun performTapNorm(xNorm: Int, yNorm: Int, onResult: (Boolean) -> Unit = {}) {
        if (halted.get()) {
            onResult(false)
            return
        }
        val metrics = resources.displayMetrics
        val x = (xNorm.coerceIn(0, 1000) / 1000f) * metrics.widthPixels
        val y = (yNorm.coerceIn(0, 1000) / 1000f) * metrics.heightPixels
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onResult(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                onResult(false)
            }
        }, null)
    }

    fun performSwipeNorm(
        startXNorm: Int,
        startYNorm: Int,
        endXNorm: Int,
        endYNorm: Int,
        onResult: (Boolean) -> Unit = {}
    ) {
        if (halted.get()) {
            onResult(false)
            return
        }
        val metrics = resources.displayMetrics
        val sx = (startXNorm.coerceIn(0, 1000) / 1000f) * metrics.widthPixels
        val sy = (startYNorm.coerceIn(0, 1000) / 1000f) * metrics.heightPixels
        val ex = (endXNorm.coerceIn(0, 1000) / 1000f) * metrics.widthPixels
        val ey = (endYNorm.coerceIn(0, 1000) / 1000f) * metrics.heightPixels
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 260L))
            .build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onResult(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                onResult(false)
            }
        }, null)
    }

    fun executeGlobalBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun executeGlobalHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun executeGlobalRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    companion object {
        @Volatile
        private var instance: DeskDiveAccessibilityService? = null

        private val halted = AtomicBoolean(false)

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activePackage = MutableStateFlow("com.example")
        val activePackage: StateFlow<String> = _activePackage.asStateFlow()

        fun current(): DeskDiveAccessibilityService? = instance

        fun resetHalt() {
            halted.set(false)
        }

        fun emergencyHalt() {
            halted.set(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Service remains bound; future dispatches are blocked immediately until reset.
            }
        }
    }
}
