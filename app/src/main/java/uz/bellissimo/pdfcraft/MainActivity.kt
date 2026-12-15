package uz.bellissimo.pdfcraft

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Parcelable
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import uz.bellissimo.pdfcraft.ui.AppRoot
import uz.bellissimo.pdfcraft.ui.theme.PdfCraftTheme

class MainActivity : ComponentActivity() {

    private val container: AppContainer get() = (application as PdfCraftApp).container
    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory(container) }

    override fun attachBaseContext(newBase: Context) {
        val app = newBase.applicationContext as PdfCraftApp
        super.attachBaseContext(app.container.locale.wrap(newBase, app.container.settings.settings.value.language))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openFrom(intent)
        setContent {
            PdfCraftTheme {
                AppRoot(viewModel = viewModel, signatures = container.signatures, creator = container.creator, onLanguage = { language ->
                    viewModel.updateSettings { it.copy(language = language) }
                    container.locale.apply(language, this)
                })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.usage.appShown()
    }

    override fun onStop() {
        container.usage.appHidden()
        // What was read or filed may have changed; the home-screen widgets show it.
        uz.bellissimo.pdfcraft.widget.WidgetRefresher.refreshAll(this)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    /**
     * Opens the document another app asked to view, or takes the files it shared.
     * Only `content:` URIs are accepted (and `file:` for viewing); everything else is ignored.
     */
    private fun openFrom(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                if (uri.scheme != "content" && uri.scheme != "file") return
                viewModel.open(uri.toString())
            }
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> viewModel.receiveShared(sharedUris(intent))
        }
    }

    /** The `content:` URIs of a share intent, whether they came as extras or as clip data. */
    private fun sharedUris(intent: Intent): List<String> {
        val found = LinkedHashSet<Uri>()
        try {
            @Suppress("DEPRECATION")
            if (intent.action == Intent.ACTION_SEND) {
                (intent.getParcelableExtra<Parcelable>(Intent.EXTRA_STREAM) as? Uri)?.let(found::add)
            } else {
                intent.getParcelableArrayListExtra<Parcelable>(Intent.EXTRA_STREAM)?.forEach { (it as? Uri)?.let(found::add) }
            }
            intent.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let(found::add) }
        } catch (_: RuntimeException) {
            // A share that cannot be unpacked carries nothing this app can use.
        }
        return found.filter { it.scheme == "content" }.map { it.toString() }
    }
}
