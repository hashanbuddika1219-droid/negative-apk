package com.example.negative

import android.annotation.SuppressLint
import android.content.ClipData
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
import org.json.JSONArray
import java.io.File

class MainActivity : ComponentActivity() {
    private val host = "hashanbuddika1219-droid.github.io"
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    @Volatile private var offline = false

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
            .addPathHandler("/negative-apk/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.useWideViewPort = true
        web.settings.textZoom = 100
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.addJavascriptInterface(Saver(), "AndroidSave")

        web.webViewClient = object : WebViewClient() {
            // Online: website එකෙන් load වෙනවා. Offline: APK එක ඇතුළේ තියෙන copy එක.
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                if (offline) loader.shouldInterceptRequest(request.url) else null

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) useBundled(view, request.url)
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                if (request.isForMainFrame) useBundled(view, request.url)
            }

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
                      function read(blob){
                        return new Promise(function(ok, no){
                          var f = new FileReader();
                          f.onload = function(){ ok(f.result.split(',')[1]) };
                          f.onerror = no;
                          f.readAsDataURL(blob);
                        });
                      }
                      var old = HTMLAnchorElement.prototype.click;
                      HTMLAnchorElement.prototype.click = function(){
                        var name = this.download, href = this.href;
                        if (name && /^(blob|data):/.test(href)) {
                          fetch(href).then(function(r){return r.blob()}).then(function(b){
                            read(b).then(function(d){ AndroidSave.save(name, b.type, d) });
                          });
                          return;
                        }
                        old.call(this);
                      };
                      if (AndroidSave.canShare()) {
                        navigator.canShare = function(o){ return !!(o && o.files && o.files.length) };
                        navigator.share = function(o){
                          return Promise.all(Array.from(o.files).map(function(x){
                            return read(x).then(function(d){ return {name: x.name, type: x.type, data: d} });
                          })).then(function(list){
                            AndroidSave.share(JSON.stringify(list), o.text || '');
                          });
                        };
                      }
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

        web.loadUrl("https://$host/negative-apk/index.html")
    }

    private fun useBundled(view: WebView, url: Uri) {
        if (offline) return
        offline = true
        view.loadUrl(url.toString())
    }

    private fun toast(text: String) = runOnUiThread {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    private fun writeFile(name: String, mime: String, bytes: ByteArray): Uri? {
        if (Build.VERSION.SDK_INT < 29) {
            File(getExternalFilesDir(null), name).writeBytes(bytes)
            return null
        }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
        contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
        return uri
    }

    inner class Saver {
        @JavascriptInterface
        fun canShare(): Boolean = Build.VERSION.SDK_INT >= 29

        @JavascriptInterface
        fun save(name: String, mime: String, data: String) {
            try {
                writeFile(name, mime, Base64.decode(data, Base64.DEFAULT))
                toast("Saved: $name")
            } catch (e: Exception) {
                toast("Save failed: ${e.message}")
            }
        }

        @JavascriptInterface
        fun share(json: String, text: String) {
            try {
                val list = JSONArray(json)
                val uris = ArrayList<Uri>()
                var mime = "*/*"
                for (i in 0 until list.length()) {
                    val item = list.getJSONObject(i)
                    mime = item.getString("type")
                    val bytes = Base64.decode(item.getString("data"), Base64.DEFAULT)
                    uris.add(writeFile(item.getString("name"), mime, bytes)!!)
                }
                val send = if (uris.size == 1) {
                    Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
                } else {
                    Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
                send.type = mime
                if (text.isNotEmpty()) send.putExtra(Intent.EXTRA_TEXT, text)
                val clip = ClipData.newRawUri("report", uris[0])
                uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                send.clipData = clip
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(Intent.createChooser(send, "Share report"))
            } catch (e: Exception) {
                toast("Share failed: ${e.message}")
            }
        }
    }
}
