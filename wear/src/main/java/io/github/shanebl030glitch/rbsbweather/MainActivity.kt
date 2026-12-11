// RBSB-Weather for Galaxy Watch. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.mutableStateOf
import java.util.concurrent.atomic.AtomicInteger
import android.view.KeyEvent
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import io.github.shanebl030glitch.rbsbweather.datalayer.PhoneLink
import kotlinx.coroutines.launch
import androidx.core.view.ViewConfigurationCompat
import io.github.shanebl030glitch.rbsbweather.sky.RotaryInput
import io.github.shanebl030glitch.rbsbweather.ui.DebugOptions
import io.github.shanebl030glitch.rbsbweather.ui.WatchApp

/**
 * The weather app (Stage 3): the first screen scrolls from the animated sky through the forecast
 * (decision D1). Debug builds accept launch options for the emulator tests (see DebugOptions);
 * release builds ignore them.
 */
class MainActivity : ComponentActivity() {
    /** The debug launch options; a new request to an open app can change them (see onNewIntent). */
    private val debug = mutableStateOf(DebugOptions())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        debug.value = DebugOptions.from(intent)
        lifecycleLog("create", live.incrementAndGet())
        setContent { WatchApp(BuildConfig.VERSION_NAME, debug.value) }
    }

    /**
     * 0.1.6-dev Stage 2b: the app is "singleTop" (AndroidManifest.xml), so opening it again while
     * it is already in front comes here instead of stacking another copy (the pile-up found on
     * Shane's watch, documents 29 and 30). Debug builds take any new test options it carries; a
     * plain reopening (no options) keeps what is shown.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        lifecycleLog("newIntent", live.get())
        debug.value = DebugOptions.afterNewIntent(debug.value, intent)
    }

    override fun onDestroy() {
        lifecycleLog("destroy", live.decrementAndGet())
        super.onDestroy()
    }

    /** Debug builds: each copy of the screen opened and closed, and how many are alive (Stage 2a). */
    private fun lifecycleLog(what: String, alive: Int) {
        if (!BuildConfig.DEBUG) return
        try { android.util.Log.i("RBSBInput", "ACTIVITY $what task=$taskId live=$alive") } catch (e: Throwable) { }
    }

    companion object {
        /** Copies of this screen alive in the process (one is expected). */
        val live = AtomicInteger(0)
    }

    /** Each time the app comes to the front: the phone link's start-up check (PhoneLink). */
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { try { PhoneLink.onAppStarted(applicationContext) } catch (e: Exception) { } }
        window.callback = BackKeyFirst(window.callback, ::onBackKey)
    }

    /** Back button released (see BackKeyFirst): close the open detail screen, or leave from the first screen. */
    private fun onBackKey(event: KeyEvent) {
        if (BuildConfig.DEBUG) android.util.Log.i("RBSBInput", "KEY back action=${event.action}")
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) onBackPressedDispatcher.onBackPressed()
    }

    /** Debug and perfcheck builds (0.1.7: INPUT_LOGS): every rotary event that reaches the window is logged, to tell "not delivered" from "not handled". */
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (BuildConfig.INPUT_LOGS && event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) {
            android.util.Log.i("RBSBInput", "ROTARY window action=${event.action} scroll=${event.getAxisValue(MotionEvent.AXIS_SCROLL)}")
        }
        return super.dispatchGenericMotionEvent(event)
    }

    /** Rotary (bezel or crown) events that no view used go to the open list (see RotaryInput). */
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_SCROLL && event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) {
            val factor = ViewConfigurationCompat.getScaledVerticalScrollFactor(ViewConfiguration.get(this), this)
            RotaryInput.send(-event.getAxisValue(MotionEvent.AXIS_SCROLL) * factor, event.eventTime)   // 0.1.7: and when the bezel made it
            return true
        }
        return super.onGenericMotionEvent(event)
    }
}

/**
 * Gives the watch's Back button to [onBack] before the screen's input focus sees it; every other
 * event goes to the activity unchanged. Found on the Wear OS 4 emulator: otherwise the first press
 * only cleared the scrolling list's focus and did nothing visible. Handling it inside the Compose
 * screen instead left a blank screen on Wear OS 6, and overriding the activity's own key dispatch
 * calls a restricted library method (lint RestrictedApi), so it sits on the window callback.
 */
internal class BackKeyFirst(
    private val inner: android.view.Window.Callback,
    private val onBack: (KeyEvent) -> Unit,
) : android.view.Window.Callback by inner {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return inner.dispatchKeyEvent(event)
        onBack(event)
        return true
    }
    override fun onPointerCaptureChanged(hasCapture: Boolean) = inner.onPointerCaptureChanged(hasCapture)
    override fun onProvideKeyboardShortcuts(
        data: MutableList<android.view.KeyboardShortcutGroup>?, menu: android.view.Menu?, deviceId: Int,
    ) = inner.onProvideKeyboardShortcuts(data, menu, deviceId)
}
