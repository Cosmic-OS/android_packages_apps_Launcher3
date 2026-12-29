package app.cosmic.home

import android.app.Activity
import android.app.Application.ActivityLifecycleCallbacks
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.os.RemoteException
import android.view.MotionEvent
import android.view.View
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR
import com.android.launcher3.util.SimpleBroadcastReceiver
import com.android.launcher3.util.SimpleBroadcastReceiver.Companion.packageFilter
import com.android.systemui.plugins.shared.LauncherOverlayManager
import com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlayCallbacks
import com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlayTouchProxy
import com.google.android.libraries.launcherclient.ILauncherOverlay
import com.google.android.libraries.launcherclient.ILauncherOverlayCallback

/**
 * Discover, left of the first page. The Google app draws it in a window of its own over this one and
 * is told how far the finger has come. Where it doesn't offer that, [DiscoverSwipe] opens the app
 * instead, and without the app there is nothing to the left, as in stock.
 */
class DiscoverPanel(private val launcher: QuickstepLauncher) :
    LauncherOverlayManager, LauncherOverlayTouchProxy, ActivityLifecycleCallbacks, View.OnAttachStateChangeListener {

    private val decor = launcher.window!!.decorView
    private val swipe = DiscoverSwipe(launcher)
    private var panel: ILauncherOverlay? = null
    private var version = 0
    private var state = 0
    private var attached = false
    private var closed = false
    private var workspace: LauncherOverlayCallbacks? = null

    /** Keeps the panel loaded, without making it any more important to Android. */
    private val lasting = Link(Context.BIND_AUTO_CREATE or Context.BIND_WAIVE_PRIORITY, main = true)

    /** Keeps it running while home is in view. */
    private val visible = Link(Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT, main = false)

    private val google = SimpleBroadcastReceiver(launcher, UI_HELPER_EXECUTOR, MAIN_EXECUTOR) { reconnect() }

    init {
        google.register(
            packageFilter(DiscoverSwipe.GOOGLE, Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REMOVED, Intent.ACTION_PACKAGE_CHANGED),
        )
        launcher.registerActivityLifecycleCallbacks(this)
        decor.addOnAttachStateChangeListener(this)
        if (launcher.isStarted) state = state or STARTED
        if (launcher.hasBeenResumed()) state = state or RESUMED
        // The pages aren't there yet when the launcher is only being made.
        MAIN_EXECUTOR.post { reconnect() }
    }

    private fun reconnect() {
        if (closed) return
        drop()
        lasting.unbind()
        visible.unbind()
        val service = launcher.packageManager.resolveService(intent(), PackageManager.GET_META_DATA)?.serviceInfo
        version = service?.metaData?.getInt("service.api.version", 1) ?: 0
        if (version >= OLDEST) {
            lasting.bind()
            if (state and STARTED != 0) visible.bind()
        }
        choose()
    }

    /** Hands the swipe to whoever can do something with it. */
    private fun choose() {
        if (closed) return
        launcher.setLauncherOverlay(
            when {
                attached -> this
                launcher.packageManager.getLaunchIntentForPackage(DiscoverSwipe.GOOGLE) != null -> swipe
                else -> null
            },
        )
    }

    private fun intent() = Intent(ACTION).setPackage(DiscoverSwipe.GOOGLE).setData(
        Uri.parse("app://${launcher.packageName}:${Process.myUid()}").buildUpon()
            .appendQueryParameter("v", "7").appendQueryParameter("cv", "9").build(),
    )

    private fun ask(call: ILauncherOverlay.() -> Unit) {
        try {
            panel?.call()
        } catch (gone: RemoteException) {
            // The link says so as well, and sees to it.
        }
    }

    private fun introduce() {
        if (!decor.isAttachedToWindow) return
        val window = Bundle().apply {
            putParcelable("layout_params", launcher.window!!.attributes)
            putParcelable("configuration", launcher.resources.configuration)
            putInt("client_options", OPTIONS)
        }
        ask {
            windowAttached2(window, answers.asBinder())
            setActivityState(state)
        }
    }

    private fun drop() {
        panel = null
        show(false)
    }

    private fun show(ready: Boolean) {
        if (attached == ready) return
        attached = ready
        // Home must not stay moved aside for a panel that is gone.
        if (!ready) workspace?.onOverlayScrollChanged(0f)
        choose()
    }

    private val answers = object : ILauncherOverlayCallback.Stub() {
        override fun overlayScrollChanged(progress: Float) = MAIN_EXECUTOR.execute {
            if (attached && !closed) workspace?.onOverlayScrollChanged(progress)
        }

        override fun overlayStatusChanged(status: Int) = MAIN_EXECUTOR.execute {
            if (panel != null && !closed) show(status and 1 != 0)
        }
    }

    override fun setOverlayCallbacks(callbacks: LauncherOverlayCallbacks) {
        workspace = callbacks
    }

    override fun onFlingVelocity(velocity: Float) = Unit

    override fun onOverlayMotionEvent(event: MotionEvent, scrollProgress: Float) = ask {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> startScroll()
            MotionEvent.ACTION_MOVE -> onScroll(scrollProgress)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> endScroll()
        }
    }

    override fun openOverlay() = ask { openOverlay(1) }

    override fun hideOverlay(duration: Int) = ask { closeOverlay(if (duration > 0) 1 or (duration.coerceAtMost(2047) shl 2) else 0) }

    override fun onActivityStarted(activity: Activity) {
        if (version >= OLDEST) visible.bind()
        change(state or STARTED)
    }

    override fun onActivityResumed(activity: Activity) = change(state or RESUMED)

    override fun onActivityPaused(activity: Activity) = change(state and RESUMED.inv())

    override fun onActivityStopped(activity: Activity) {
        change(state and STARTED.inv())
        visible.unbind()
    }

    private fun change(to: Int) {
        state = to
        ask { setActivityState(to) }
    }

    override fun onViewAttachedToWindow(view: View) = introduce()

    override fun onViewDetachedFromWindow(view: View) = ask { windowDetached(launcher.isChangingConfigurations) }

    override fun onActivityCreated(activity: Activity, saved: Bundle?) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, out: Bundle) = Unit

    /** Also called when another of these takes over from this one, and by the activity itself. */
    override fun onActivityDestroyed() {
        if (closed) return
        ask { windowDetached(launcher.isChangingConfigurations) }
        drop()
        closed = true
        launcher.unregisterActivityLifecycleCallbacks(this)
        decor.removeOnAttachStateChangeListener(this)
        google.close()
        lasting.unbind()
        visible.unbind()
    }

    override fun onActivityDestroyed(activity: Activity) = onActivityDestroyed()

    private inner class Link(private val flags: Int, private val main: Boolean) : ServiceConnection {
        private var bound = false

        fun bind() {
            if (bound || closed) return
            // Even a refused one has to be let go of.
            bound = true
            runCatching { launcher.bindService(intent(), this, flags) }
        }

        fun unbind() {
            if (!bound) return
            bound = false
            runCatching { launcher.unbindService(this) }
        }

        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (!main || closed || !bound) return
            panel = ILauncherOverlay.Stub.asInterface(service)
            introduce()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            if (main) drop()
        }

        override fun onBindingDied(name: ComponentName) {
            if (main) reconnect()
        }
    }

    private companion object {
        const val ACTION = "com.android.launcher3.WINDOW_OVERLAY"

        /** The first version that takes the window in a bundle and the state in one call. */
        const val OLDEST = 4
        const val STARTED = 1
        const val RESUMED = 2

        /** Show the feed, and let it draw behind the bars. */
        const val OPTIONS = 1 or 2 or 4 or 8
    }
}
