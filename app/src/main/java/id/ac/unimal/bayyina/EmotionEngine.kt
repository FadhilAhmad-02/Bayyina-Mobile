package id.ac.unimal.bayyina

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.util.Base64
import android.webkit.*
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Uses the original TF.js graph locally, behind native Android UI. */
@SuppressLint("SetJavaScriptEnabled")
class EmotionEngine(
    private val activity: Activity,
    private val state: (Boolean, String) -> Unit,
    private val result: (String) -> Unit
) {
    private var destroyed = false
    private val origin = "https://appassets.androidplatform.net"
    val view = WebView(activity).apply {
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.domStorageEnabled = false
        addJavascriptInterface(Bridge(), "BayyinaResult")
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest): WebResourceResponse {
                val u = request.url
                if (u.scheme != "https" || u.host != "appassets.androidplatform.net" || !u.path.orEmpty().startsWith("/assets/") || u.path.orEmpty().contains("..")) return denied()
                return try {
                    val path = u.path!!.removePrefix("/assets/")
                    val mime = when { path.endsWith(".html") -> "text/html"; path.endsWith(".js") -> "application/javascript"; path.endsWith(".json") -> "application/json"; else -> "application/octet-stream" }
                    WebResourceResponse(mime, "UTF-8", activity.assets.open(path))
                } catch (_: Exception) { denied() }
            }
        }
        loadUrl("$origin/assets/emotion/index.html")
    }
    private fun denied() = WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(byteArrayOf()))
    inner class Bridge {
        @JavascriptInterface fun ready() { activity.runOnUiThread { if (!destroyed) state(true, "Model siap. Ambil atau pilih foto.") } }
        @JavascriptInterface fun error(message: String) { activity.runOnUiThread { if (!destroyed) state(true, "Analisis gagal. Coba foto lain atau buka ulang halaman.") } }
        @JavascriptInterface fun result(label: String) {
            if (label !in listOf("anger", "contempt", "disgust", "fear", "happy", "neutral", "sad", "surprise")) return
            activity.runOnUiThread { if (!destroyed) result(label) }
        }
    }
    fun predict(bitmap: Bitmap) {
        val scaled = Bitmap.createScaledBitmap(bitmap, 192, 192, true)
        val output = ByteArrayOutputStream(); scaled.compress(Bitmap.CompressFormat.PNG, 100, output)
        val data = "data:image/png;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        view.evaluateJavascript("window.predictPhoto(${JSONObject.quote(data)})", null)
        if (scaled !== bitmap) scaled.recycle()
    }
    fun destroy() { destroyed = true; view.stopLoading(); view.removeJavascriptInterface("BayyinaResult"); view.destroy() }
}
