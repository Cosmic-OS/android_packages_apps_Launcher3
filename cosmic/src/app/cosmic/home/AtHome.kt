package app.cosmic.home

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.android.launcher3.uioverrides.QuickstepLauncher

/** Leaves another screen of ours and does something on the home screen. */
object AtHome {
    private var next: ((QuickstepLauncher) -> Unit)? = null

    fun open(context: Context, block: (QuickstepLauncher) -> Unit) {
        next = block
        context.startActivity(Intent(context, QuickstepLauncher::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        (context as? Activity)?.finish()
    }

    /** The home screen is in front again. */
    fun onResume(launcher: QuickstepLauncher) {
        val block = next ?: return
        next = null
        launcher.cosmicHome.env.sheet = null
        DockEditor.finish(launcher)
        launcher.dragLayer.post { block(launcher) }
    }
}
