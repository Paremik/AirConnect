package eu.darken.capod.reaction.ui.popup

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import eu.darken.capod.pods.core.apple.ble.DualBlePodSnapshot.Pod
import androidx.core.content.edit
import android.annotation.SuppressLint
import android.content.Context
import android.content.Context.WINDOW_SERVICE
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import eu.darken.capod.common.debug.logging.Logging.Priority.ERROR
import eu.darken.capod.common.debug.logging.Logging.Priority.INFO
import eu.darken.capod.common.debug.logging.asLog
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.theming.CapodTheme
import eu.darken.capod.main.core.GeneralSettings
import eu.darken.capod.main.core.currentThemeState
import eu.darken.capod.monitor.core.PodDevice
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PopUpWindow @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val generalSettings: GeneralSettings,
) {

    private val windowManager = appContext.getSystemService(WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    // Below API 30 the overlay window can't extend behind the navigation bar, so the shadow
    // needs its room inside the window.
    private val extraBottomPadding = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) 0.dp else 16.dp

    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var deviceState: MutableState<PodDevice?>? = null
    private var targetState: MutableState<PopUpTarget>? = null
    private var viewParams: WindowManager.LayoutParams? = null
    private var fallback: Runnable? = null

    private val dismissAfterDisplay: Runnable = Runnable { close() }

    private val popUpLifecycle = PopUpLifecycle(WindowEffects())

    @Volatile var isMainActivityVisible: Boolean = false

    private val foreground = mutableStateOf<Pair<PodDevice, PopUpTarget>?>(null)
    private var generation = 0L

    @androidx.compose.runtime.Composable
    internal fun ForegroundHost(modifier: androidx.compose.ui.Modifier) {
        val (device, target) = foreground.value ?: return
        androidx.compose.runtime.key(target.token) {
            PopUpOverlay(returned = returned, extracted = extracted, device = device, target = target, onClose = ::close,
                onExitFinished = { token ->
                    if (foreground.value?.second == PopUpTarget(false, token)) foreground.value = null
                }, extraBottomPadding = 0.dp, modifier = modifier)
        }
    }

    private fun scheduleDismiss() {
        val displayMs = popupSeconds(appContext) * 1000
        val timeout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appContext.getSystemService(AccessibilityManager::class.java).getRecommendedTimeoutMillis(
                displayMs,
                AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS or
                    AccessibilityManager.FLAG_CONTENT_ICONS,
            )
        } else displayMs
        mainHandler.removeCallbacks(dismissAfterDisplay)
        mainHandler.postDelayed(dismissAfterDisplay, timeout.toLong())
    }

    fun refreshVisible(device: PodDevice) {
        val id = device.profileId ?: return
        pending?.takeIf { it.device.profileId == id }?.let { pending = it.copy(device = device) }
        foreground.value?.let { (old, target) ->
            if (target.visible && old.profileId == id) foreground.value = device to target
        }
        deviceState?.let { if (it.value?.profileId == id) it.value = device }
    }

    private var paused = false
    private data class DeferredCard(val device: PodDevice, val sides: Set<Pod>, val lifted: Set<Pod>)
    private var pending: DeferredCard? = null
    private var extracted by mutableStateOf(emptySet<Pod>())
    private var returned by mutableStateOf(emptySet<Pod>())

    fun resumeActivity() {
        paused = false
        mainHandler.removeCallbacks(expire)
        isMainActivityVisible = true
        val delayed = pending
        pending = null
        if (delayed != null) showWindow(delayed.device, delayed.sides, delayed.lifted)
    }

    fun pauseActivity() {
        isMainActivityVisible = false
        paused = true
        // Only defer new events. An already visible popup must not reopen on every resume.
    }

    fun stopActivity() {
        paused = false
        val delayed = pending
        pending = null
        foreground.value = null
        if (delayed != null) {
            showWindow(delayed.device, delayed.sides, delayed.lifted)
        }
    }

    private val expire = Runnable { pending = null }

    private fun queue(device: PodDevice, sides: Set<Pod>, lifted: Set<Pod>) {
        pending = DeferredCard(device,sides,lifted)
        mainHandler.removeCallbacks(expire)
        mainHandler.postDelayed(expire, 15000L)
    }

    fun show(device: PodDevice, sides: Set<Pod> = emptySet(), lifted: Set<Pod> = emptySet()) {
        // Quick settings can pause the activity while the connection completes.
        if (paused) queue(device, sides, lifted) else showWindow(device, sides, lifted)
    }

    fun showWindow(device: PodDevice, sides: Set<Pod> = emptySet(), lifted: Set<Pod> = emptySet()): Boolean {
        extracted = lifted
        returned = sides
        if (isMainActivityVisible) {
            popUpLifecycle.close()
            foreground.value = device to PopUpTarget(true, ++generation)
            scheduleDismiss()
            return true
        }
        if (!android.provider.Settings.canDrawOverlays(appContext)) {
            log(TAG) { "Overlay permission missing" }
            return false
        }
        return try {
            log(TAG, INFO) { "open()" }
            popUpLifecycle.show(device)
            val visible = popUpLifecycle.state == PopUpLifecycle.State.SHOWN
            if (visible) scheduleDismiss()
            visible
        } catch (e: Exception) {
            log(TAG, ERROR) { "open() failed: ${e.asLog()}" }
            false
        }
    }

    // Use the ordinary slide/fade exit. Never delay it for a synthetic hinge pose.
    internal fun finishCase(device: PodDevice) {
        val visible = foreground.value?.takeIf { it.second.visible }?.first ?: deviceState?.value
        if (pending?.device?.profileId == device.profileId) pending = null
        if (visible != null && visible.profileId == device.profileId) close()
    }

    fun close(): Unit = try {
        pending = null
        log(TAG, INFO) { "close()" }
        mainHandler.removeCallbacks(dismissAfterDisplay)
        foreground.value?.let { (device, target) ->
            foreground.value = device to target.copy(visible = false)
        }
        popUpLifecycle.close()
    } catch (e: Exception) {
        log(TAG, ERROR) { "close() failed: ${e.asLog()}" }
    }

    // Fresh params per window, so the NOT_TOUCHABLE flag of an exit can't carry over to the next popup.
    private fun createLayoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        // NOT_FOCUSABLE implies NOT_TOUCH_MODAL, which outside touches need to reach the window.
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        val dm = appContext.resources.displayMetrics
        val margin = (24 * dm.density).toInt()
        width = minOf(dm.widthPixels - margin * 2, (400 * dm.density).toInt())
        y = 0
        title = "AirConnect"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            fitInsetsTypes = 0
        }
    }

    private inner class WindowEffects : PopUpLifecycle.Effects<PodDevice> {

        // The listener only observes outside touches, it never consumes a click.
        @SuppressLint("ClickableViewAccessibility")
        override fun attach(payload: PodDevice, target: PopUpTarget) {
            val device = mutableStateOf<PodDevice?>(payload)
            deviceState = device
            val targetHolder = mutableStateOf(target)
            targetState = targetHolder

            val owner = OverlayLifecycleOwner()
            lifecycleOwner = owner

            val view = ComposeView(appContext).apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                // ACTION_OUTSIDE only reaches the window's root view, not its children.
                setOnTouchListener { _, event ->
                    if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                        log(TAG) { "Touch outside the popup, closing" }
                        close()
                    }
                    false
                }
                setContent {
                    val currentDevice = device.value
                    if (currentDevice != null) {
                        CapodTheme(state = generalSettings.currentThemeState) {
                            PopUpOverlay(
                                returned = returned, extracted = extracted,
                                device = currentDevice,
                                target = targetHolder.value,
                                onClose = { close() },
                                // Posted, so the window isn't removed from inside its own composition.
                                onExitFinished = { token -> mainHandler.post { popUpLifecycle.onExitFinished(token) } },
                                extraBottomPadding = extraBottomPadding,
                            )
                        }
                    }
                }
            }
            composeView = view

            owner.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            owner.handleLifecycleEvent(Lifecycle.Event.ON_START)
            owner.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

            val params = createLayoutParams()
            viewParams = params
            windowManager.addView(view, params)
        }

        override fun update(payload: PodDevice) {
            deviceState?.value = payload
        }

        override fun setTarget(target: PopUpTarget) {
            targetState?.value = target
        }

        override fun setTouchable(touchable: Boolean) {
            val view = composeView ?: return
            val params = viewParams ?: return
            params.flags = if (touchable) {
                params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            } else {
                params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            windowManager.updateViewLayout(view, params)
        }

        override fun scheduleFallback(token: Long) {
            cancelFallback()
            val runnable = Runnable {
                fallback = null
                popUpLifecycle.onFallback(token)
            }
            fallback = runnable
            mainHandler.postDelayed(runnable, PopUpOverlayState.EXIT_DURATION_MS + EXIT_FALLBACK_MARGIN_MS)
        }

        override fun cancelFallback() {
            fallback?.let { mainHandler.removeCallbacks(it) }
            fallback = null
        }

        override fun destroyHost() {
            lifecycleOwner?.let { existing ->
                existing.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                existing.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                existing.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            }
        }

        override fun removeWindow() {
            val view = composeView ?: return
            if (view.parent != null) windowManager.removeView(view)
        }

        override fun release() {
            composeView = null
            lifecycleOwner = null
            deviceState = null
            targetState = null
            viewParams = null
        }
    }

    /**
     * Minimal [SavedStateRegistryOwner] for hosting a [ComposeView] inside a WindowManager overlay,
     * where no Activity or Fragment lifecycle is available.
     */
    private class OverlayLifecycleOwner : SavedStateRegistryOwner {
        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateRegistryController = SavedStateRegistryController.create(this)

        init {
            savedStateRegistryController.performRestore(null)
        }

        override val lifecycle: Lifecycle get() = lifecycleRegistry
        override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

        fun handleLifecycleEvent(event: Lifecycle.Event) {
            lifecycleRegistry.handleLifecycleEvent(event)
        }
    }

    companion object {

        private const val EXIT_FALLBACK_MARGIN_MS = 1000L
        private val TAG = logTag("Reaction", "PopUp", "Window")
    }
}


internal val popupDurations = listOf(3, 5, 8, 12)
internal fun popupSeconds(context: android.content.Context): Int =
    context.getSharedPreferences("airconnect_ui", 0).getInt("popup_seconds", 5)
        .takeIf { it in popupDurations } ?: 5

internal fun savePopupSeconds(context: android.content.Context, seconds: Int) {
    require(seconds in popupDurations)
    context.getSharedPreferences("airconnect_ui", 0).edit { putInt("popup_seconds", seconds) }
}
