package com.example.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo

private val URL_REGEX = Regex("""https://[^\s<>"')\]]+""", RegexOption.IGNORE_CASE)

/**
 * Extracts safe HTTPS URLs from assistant responses so links/videos can open INSIDE the same screen.
 */
fun extractSafeUrlsFromText(text: String, maxCount: Int = 3): List<String> {
    if (text.isBlank()) return emptyList()
    return URL_REGEX.findAll(text)
        .map { it.value.trimEnd('.', ',', ';', ':') }
        .filter { isSafeInAppUrl(it) }
        .distinct()
        .take(maxCount)
        .toList()
}

/**
 * Strictly allows only public HTTPS URLs (blocks javascript:, file:, content:, intent:, localhost/private IPs).
 */
fun isSafeInAppUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return false
    return try {
        val uri = Uri.parse(trimmed)
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        if (host.isBlank() ||
            host == "localhost" ||
            host.endsWith(".local") ||
            host.startsWith("127.") ||
            host.startsWith("10.") ||
            host.startsWith("192.168.") ||
            host == "0.0.0.0" ||
            host == "169.254.169.254"
        ) {
            return false
        }
        true
    } catch (_: Exception) {
        false
    }
}

fun isDirectVideoUrl(url: String): Boolean {
    val lower = url.substringBefore('?').lowercase()
    return lower.endsWith(".mp4") ||
        lower.endsWith(".webm") ||
        lower.endsWith(".m3u8") ||
        lower.endsWith(".mkv") ||
        lower.endsWith(".mov")
}

fun shortDomainLabel(url: String): String {
    return try {
        Uri.parse(url).host?.removePrefix("www.").orEmpty().ifBlank { "Link" }
    } catch (_: Exception) {
        "Link"
    }
}

/**
 * Full-width in-screen viewer for HTTPS links and videos so Rani never opens a separate app/window.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InScreenWebAndVideoViewer(
    url: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safe = remember(url) { isSafeInAppUrl(url) }
    val isVideo = remember(url) { isDirectVideoUrl(url) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentTitle by remember(url) { mutableStateOf(shortDomainLabel(url)) }
    var loadError by remember(url) { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0E0E1A),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("in_screen_media_viewer")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimal header inside the viewer frame
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141427))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isVideo) {
                        IconButton(
                            onClick = {
                                if (webViewRef?.canGoBack() == true) {
                                    webViewRef?.goBack()
                                } else {
                                    onClose()
                                }
                            },
                            modifier = Modifier.testTag("in_screen_media_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.PlayCircle,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = currentTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("in_screen_media_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close viewer",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            when {
                !safe -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Sirf safe HTTPS links aur videos is screen par khul sakte hain.",
                            style = MaterialTheme.typography.titleMedium,
                            color = LotusCoral
                        )
                    }
                }
                loadError != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = loadError.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            color = LotusCoral
                        )
                    }
                }
                isVideo -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setVideoURI(Uri.parse(url))
                                    setOnPreparedListener { start() }
                                    setOnErrorListener { _, _, _ ->
                                        loadError = "Yeh video is screen par load nahi ho saka."
                                        true
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                else -> {
                    DisposableEffect(url) {
                        onDispose {
                            webViewRef?.stopLoading()
                            webViewRef?.destroy()
                            webViewRef = null
                        }
                    }
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                setBackgroundColor(0xFF0E0E1A.toInt())
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    mediaPlaybackRequiresUserGesture = false
                                    loadWithOverviewMode = true
                                    useWideViewPort = true
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val next = request?.url?.toString().orEmpty()
                                        return !isSafeInAppUrl(next)
                                    }

                                    override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                                        val pageTitle = view?.title?.trim().orEmpty()
                                        if (pageTitle.isNotBlank()) {
                                            currentTitle = pageTitle
                                        }
                                    }
                                }
                                loadUrl(url)
                                webViewRef = this
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MidnightIndigo)
                    )
                }
            }
        }
    }
}
