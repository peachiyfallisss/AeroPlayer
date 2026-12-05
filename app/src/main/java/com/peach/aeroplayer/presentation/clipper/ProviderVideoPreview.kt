package com.peach.aeroplayer.presentation.clipper

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.peach.aeroplayer.data.concert.CatalogEntry
import com.peach.aeroplayer.data.concert.ProviderLinks

@Composable
internal fun ProviderVideoPreview(item: CatalogEntry, onOpen: () -> Unit, onStart: () -> Unit, onClose: () -> Unit) {
    val location = ProviderLinks.videoEmbed(item.url)
    var started by remember(item.url) { mutableStateOf(false) }
    var failure by remember(item.url) { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val background by rememberUpdatedState { started = false }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) background() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.widthIn(max = 660.dp).fillMaxWidth().padding(16.dp),
            shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (item.byline.isNotBlank()) Text(item.byline, style = MaterialTheme.typography.bodySmall)
                if (location != null && started && !failure) {
                    val ctx = LocalContext.current
                    val origin = remember(ctx) { "https://${ctx.packageName}/" }
                    AndroidView(factory = { context -> createProviderView(context, location.url, location.host, origin) { failure = true } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp).aspectRatio(16f / 9f),
                        onRelease = { view ->
                            if (view.tag != DEAD_RENDERER) view.stopLoading()
                            view.destroy()
                        })
                } else if (failure) Text("Couldn’t load this preview. Open it in the provider’s app or browser.")
                else if (location != null) {
                    Text("The provider loads the video and its own controls. Some videos cannot play in an embedded player.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { onStart(); started = true }) { Text("Load provider player") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onOpen) { Text("Open in provider") }
                    TextButton(onClick = onClose) { Text("Close") }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
private fun createProviderView(context: Context, url: String, host: String, origin: String, onError: () -> Unit): WebView =
    WebView(context).apply {
        setBackgroundColor(Color.BLACK)
        settings.apply {
            javaScriptEnabled = true // Provider player only; no JavaScript bridge or app data is exposed.
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mediaPlaybackRequiresUserGesture = true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                val providerPage = uri.scheme == "https" && uri.host == host && uri.port == -1 && uri.encodedUserInfo == null &&
                    (if (host == "www.youtube.com") uri.path?.startsWith("/embed/") == true else uri.path == "/player.html")
                return if (request.isForMainFrame) !providerPage else uri.scheme != "https"
            }
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) onError()
            }
            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame) onError()
            }
            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                view.tag = DEAD_RENDERER
                onError()
                return true // Compose removes and destroys this WebView once failure is rendered.
            }
        }
        // The app identity is the Referer for the YouTube embed, not a copied browser session.
        loadUrl(url, if (host == "www.youtube.com") mapOf("Referer" to origin) else emptyMap())
    }

private const val DEAD_RENDERER = "provider-preview-renderer-gone"
