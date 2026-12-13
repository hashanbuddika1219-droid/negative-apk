package com.example.negative

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.webkit.*
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.webkit.WebViewAssetLoader
import java.io.File

class MainActivity : ComponentActivity() {
    private val host = "hashanbuddika1219-droid.github.io"
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        fileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        fileCallback = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val web = WebView(this)
        setContentView(web)

        val loader = WebViewAssetLoader.Builder()
            .setDomain(host)
            .addPathHandler("/New-si-seet/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.useWideViewPort = true
        web.settings.textZoom = 100
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.addJavascriptInterface(Saver(), "AndroidSave")

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame || request.url.host == host) return false
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, request.url))
                } catch (e: Exception) {
                    toast("Open කරන්න app එකක් නෑ")
                }
                return true
            }

            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript(
                    """
                    (function(){
                      var old = HTMLAnchorElement.prototype.click;
                      HTMLAnchorElement.prototype.click = function(){
                        var name = this.download, href = this.href;
                        if (name && /^(blob|data):/.test(href)) {
                          fetch(href).then(function(r){return r.blob()}).then(function(b){
                            var f = new FileReader();
                            f.onload = function(){ AndroidSave.save(name, b.type, f.result.split(',')[1]) };
                            f.readAsDataURL(b);
                          });
                          return;
                        }
                        old.call(this);
                      };
                    })();
                    """, null
                )
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = filePathCallback
                picker.launch("*/*")
                return true
            }
        }

        web.loadUrl("https://$host/New-si-seet/index.html")
    }

    private fun toast(text: String) = runOnUiThread {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    inner class Saver {
        @JavascriptInterface
        fun save(name: String, mime: String, data: String) {
            try {
                val bytes = Base64.decode(data, Base64.DEFAULT)
                if (Build.VERSION.SDK_INT >= 29) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, name)
                        put(MediaStore.Downloads.MIME_TYPE, mime)
                    }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
                    contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
                } else {
                    File(getExternalFilesDir(null), name).writeBytes(bytes)
                }
                toast("Saved: $name")
            } catch (e: Exception) {
                toast("Save failed: ${e.message}")
            }
        }
    }
}
