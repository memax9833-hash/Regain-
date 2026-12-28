package com.regain.focus.service

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

data class MindfulPauseRequest(
    val packageName: String,
    val appLabel: String,
    val reasonTitle: String,
    val reasonSubtitle: String,
    val strictModeActive: Boolean,
    val isSettingsBlock: Boolean,
    val countdownSeconds: Int = 10,
    val rewardCoins: Int = 10,
    val triggerId: Long = System.nanoTime()
)

private class OverlayLifecycleOwner :
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    init {
        savedStateController.performRestore(null)
    }

    fun moveToResumed() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun destroy() {
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        store.clear()
    }
}

class OverlayManager(private val context: Context) {

    private val appContext: Context = context.applicationContext
    private val windowManager: WindowManager =
        appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var overlayRootView: View? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var activePackage: String? = null

    fun isShowing(): Boolean = overlayRootView != null

    fun currentPackage(): String? = activePackage

    fun show(
        request: MindfulPauseRequest,
        onGoBack: (shouldAwardCoins: Boolean) -> Unit,
        onUnlockTemporarily: (packageName: String, durationMinutes: Int) -> Unit
    ) {
        mainHandler.post {
            if (!Settings.canDrawOverlays(appContext)) return@post

            // Avoid re-inflating if already displayed for this exact package
            if (overlayRootView != null && activePackage == request.packageName) {
                return@post
            }

            dismissInternal()

            val owner = OverlayLifecycleOwner()
            val container = object : FrameLayout(appContext) {
                override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                    if (event.keyCode == KeyEvent.KEYCODE_BACK &&
                        event.action == KeyEvent.ACTION_UP
                    ) {
                        onGoBack(false)
                        return true
                    }
                    return super.dispatchKeyEvent(event)
                }
            }.apply {
                isFocusable = true
                isFocusableInTouchMode = true
            }

            val composeView = ComposeView(appContext).apply {
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
                )
                setContent {
                    MindfulPauseOverlayView(
                        request = request,
                        onBreathPhaseTick = { performGentleHaptic() },
                        onGoBack = { onGoBack(true) },
                        onUnlockFiveMinutes = { onUnlockTemporarily(request.packageName, 5) }
                    )
                }
            }

            container.setViewTreeLifecycleOwner(owner)
            container.setViewTreeViewModelStoreOwner(owner)
            container.setViewTreeSavedStateRegistryOwner(owner)

            container.addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.TRANSLUCENT
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }

            try {
                windowManager.addView(container, params)
                owner.moveToResumed()
                container.requestFocus()
                overlayRootView = container
                lifecycleOwner = owner
                activePackage = request.packageName
            } catch (_: Exception) {
                owner.destroy()
                overlayRootView = null
                lifecycleOwner = null
                activePackage = null
            }
        }
    }

    fun dismiss() {
        mainHandler.post {
            dismissInternal()
        }
    }

    private fun dismissInternal() {
        val view = overlayRootView
        val owner = lifecycleOwner
        overlayRootView = null
        lifecycleOwner = null
        activePackage = null

        if (view != null) {
            try {
                if (view.isAttachedToWindow) {
                    windowManager.removeViewImmediate(view)
                }
            } catch (_: Exception) {
                // Window already detached by system
            }
        }
        owner?.destroy()
    }

    private fun performGentleHaptic() {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager =
                    appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(25L, 70)
                )
            }
        } catch (_: Exception) {
            // Device may restrict vibration inside background context
        }
    }
}
