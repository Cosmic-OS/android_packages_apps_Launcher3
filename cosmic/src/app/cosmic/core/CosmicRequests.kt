package app.cosmic.core

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import app.cosmic.ui.shrinkPicture
import app.cosmic.base.isDefaultLauncher
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Runs the system screens Cosmic needs (permissions, picking a picture or font) and reports back. */
object CosmicRequests {

    internal sealed interface Request {
        class Permission(val name: String, val onResult: (Boolean) -> Unit) : Request

        class Home(val onResult: (Boolean) -> Unit) : Request

        /** [name] is what the copy is called, and [isUsable] rejects files that aren't what they should be. */
        class PickFile(
            val name: String,
            val font: Boolean,
            val isUsable: (File) -> Boolean,
            val onPicked: (String?) -> Unit,
        ) : Request
    }

    internal val pending = HashMap<Int, Request>()
    private val ids = AtomicInteger()

    fun permission(context: Context, name: String, onResult: (Boolean) -> Unit) =
        start(context, Request.Permission(name, onResult))

    /** Lets Android ask which app should be the home screen. Whoever holds the phone answers. */
    fun home(context: Context, onResult: (Boolean) -> Unit) = start(context, Request.Home(onResult))

    /**
     * Copies the picked picture into [CosmicFiles], so it stays available, no larger than is needed to
     * cover [width] by [height]. Returns its name there, or null if it can't be read.
     */
    fun image(context: Context, name: String, width: Int, height: Int, onPicked: (String?) -> Unit) =
        start(context, Request.PickFile(name, font = false, isUsable = { shrinkPicture(it, width, height) }, onPicked))

    /** As [image], for a font file. Null means the file could not be used as a font. */
    fun font(context: Context, name: String, isUsable: (File) -> Boolean, onPicked: (String?) -> Unit) =
        start(context, Request.PickFile(name, font = true, isUsable, onPicked))

    private fun start(context: Context, request: Request) {
        val id = ids.incrementAndGet()
        pending[id] = request
        context.startActivity(Intent(context, CosmicRequestActivity::class.java).putExtra(EXTRA_ID, id))
    }

    internal const val EXTRA_ID = "request"
}

/** Invisible host for [CosmicRequests]; the launcher activity itself cannot use result contracts. */
class CosmicRequestActivity : ComponentActivity() {

    private var request: CosmicRequests.Request? = null

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        (request as? CosmicRequests.Request.Permission)?.onResult?.invoke(granted)
        finish()
    }

    private val home = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        (request as? CosmicRequests.Request.Home)?.onResult?.invoke(isDefaultLauncher())
        finish()
    }

    private val image = registerForActivityResult(ActivityResultContracts.PickVisualMedia(), ::onPicked)

    private val font = registerForActivityResult(ActivityResultContracts.OpenDocument(), ::onPicked)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        request = CosmicRequests.pending[intent.getIntExtra(CosmicRequests.EXTRA_ID, 0)]
        if (request == null) {
            // The process was restarted while a system screen was open: nobody is waiting any more.
            finish()
            return
        }
        if (savedInstanceState != null) return
        when (val current = request) {
            is CosmicRequests.Request.Permission -> permission.launch(current.name)

            is CosmicRequests.Request.Home -> home.launch(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME)
                } else {
                    Intent(Settings.ACTION_HOME_SETTINGS)
                },
            )

            is CosmicRequests.Request.PickFile -> if (current.font) {
                // Font files often come without a proper type.
                font.launch(arrayOf("font/*", "application/x-font-ttf", "application/octet-stream"))
            } else {
                image.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }

            null -> Unit
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) CosmicRequests.pending.remove(intent.getIntExtra(CosmicRequests.EXTRA_ID, 0))
    }

    private fun onPicked(uri: Uri?) {
        val current = request as? CosmicRequests.Request.PickFile
        if (uri == null || current == null) {
            finish()
            return
        }
        // Reading a large photo takes a moment. The screen behind is the launcher's, so nothing seems stuck.
        lifecycleScope.launch {
            val name = withContext(Dispatchers.IO) { copy(uri, current) }
            current.onPicked(name)
            finish()
        }
    }

    private fun copy(uri: Uri, current: CosmicRequests.Request.PickFile): String? {
        // A new name each time, so whatever is showing the old file reloads.
        val target = CosmicFiles.of(this, "${current.name}_${System.currentTimeMillis()}")
        return runCatching {
            CosmicFiles.folder(this).mkdirs()
            contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use(input::copyTo) }
            require(current.isUsable(target)) { "Not a usable file" }
            target.name
        }.onFailure {
            Log.w("CosmicRequests", "Could not use the picked file", it)
            target.delete()
        }.getOrNull()
    }
}
