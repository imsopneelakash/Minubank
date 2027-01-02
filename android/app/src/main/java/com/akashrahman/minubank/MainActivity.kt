package com.akashrahman.minubank

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * MinuBank Android app: a thin WebView wrapper around the live web app,
 * so the APK and the web version always update together. Google sign-in
 * is native (Credential Manager): the page calls
 * MinuBankAndroid.signInWithGoogle(), Android shows the account picker
 * and returns a Google ID token via window.__minubankGoogleIdToken(),
 * which the page exchanges for a Firebase session.
 */
class MainActivity : FragmentActivity() {

    companion object {
        const val APP_URL = "https://imsopneelakash.github.io/Minubank/"
    }

    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var splash: View
    private var splashHidden = false
    private var showingErrorPage = false
    private val splashHandler = android.os.Handler(android.os.Looper.getMainLooper())

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Dark status/navigation bars to match the deep-green theme:
        // light (white) bar icons on #04150d, never a white bar.
        window.statusBarColor = android.graphics.Color.parseColor("#04150D")
        window.navigationBarColor = android.graphics.Color.parseColor("#04150D")
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.setSystemBarsAppearance(
                0,
                android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                window.decorView.systemUiVisibility and
                    android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() and
                    android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        }

        // Keep the web header and bottom nav clear of the phone's
        // status/navigation bars (edge-to-edge would merge them).
        val root = findViewById<android.view.View>(R.id.rootLayout)
        root.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(
                android.view.WindowInsets.Type.systemBars()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        webView = findViewById(R.id.webView)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        splash = findViewById(R.id.splash)
        // Safety net: never trap the user on the splash, even if the
        // page or network misbehaves. Normally the pageReady bridge
        // hides it as soon as the first real screen is shown.
        splashHandler.postDelayed({ hideSplash() }, 10000)

        swipeRefresh.setColorSchemeResources(R.color.brand_teal)
        swipeRefresh.setOnRefreshListener {
            showingErrorPage = false
            webView.reload()
        }

        webView.setBackgroundColor(android.graphics.Color.parseColor("#04150D"))
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            // HTTP cache on: Firebase modules/fonts come from cache on
            // repeat opens. The page itself stays fresh because the
            // service worker fetches it no-store.
            cacheMode = WebSettings.LOAD_DEFAULT
            loadsImagesAutomatically = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val url = request.url.toString()
                return if (isExternalScheme(url)) {
                    openExternal(url)
                    true
                } else {
                    false // load inside the WebView
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                swipeRefresh.isRefreshing = false
                // Grace period for the page to show its first screen and
                // call pageReady; after that reveal whatever it has
                // (branded loading screen at worst, never blank).
                splashHandler.postDelayed({ hideSplash() }, 2500)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame && !showingErrorPage) {
                    showingErrorPage = true
                    hideSplash()
                    swipeRefresh.isRefreshing = false
                    view.loadDataWithBaseURL(
                        APP_URL, errorPageHtml(), "text/html", "UTF-8", null
                    )
                }
            }
        }
        webView.webChromeClient = WebChromeClient()

        // Plain http(s) downloads go to the system browser/downloader.
        // The JSON backup uses the saveBackup bridge instead (blob: URLs
        // cannot be downloaded by WebView directly).
        webView.setDownloadListener { url, _, _, _, _ ->
            if (url.startsWith("http")) openExternal(url)
        }

        webView.addJavascriptInterface(MinuBankBridge(), "MinuBankAndroid")

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            webView.loadUrl(APP_URL)
        }
    }

    /** JS bridge exposed to the web app as window.MinuBankAndroid. */
    inner class MinuBankBridge {

        @JavascriptInterface
        fun getPlatform(): String = "android"

        /** First real screen is visible: drop the native splash. */
        @JavascriptInterface
        fun pageReady() {
            runOnUiThread { hideSplash() }
        }

        /** Opens the native Google account picker. */
        @JavascriptInterface
        fun signInWithGoogle() {
            runOnUiThread { startNativeGoogleSignIn() }
        }

        /** Saves the JSON backup into the Downloads folder (legacy). */
        @JavascriptInterface
        fun saveBackup(filename: String, content: String) {
            saveFileBytes(filename, "application/json",
                content.toByteArray(Charsets.UTF_8))
        }

        /**
         * Saves a base64 file (report PNG/CSV, backup JSON) into
         * Downloads. WebView cannot download blob: URLs itself, so the
         * page sends the bytes here. Returns true only when saved.
         */
        @JavascriptInterface
        fun saveFile(filename: String, mimeType: String, base64: String): Boolean {
            val bytes = decodeBase64(base64) ?: return false
            return saveFileBytes(filename, mimeType, bytes)
        }

        /** Shares a base64 file via the Android share chooser. */
        @JavascriptInterface
        fun shareFile(filename: String, mimeType: String, base64: String): Boolean {
            val bytes = decodeBase64(base64) ?: return false
            return try {
                val dir = File(cacheDir, "shared").apply { mkdirs() }
                val file = File(dir, safeFilename(filename))
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(
                    this@MainActivity, "$packageName.fileprovider", file
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType.ifBlank { "application/octet-stream" }
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runOnUiThread {
                    startActivity(Intent.createChooser(intent, "Share MinuBank file"))
                }
                true
            } catch (e: Exception) {
                false
            }
        }

        /** Daily reminder settings from the web app. */
        @JavascriptInterface
        fun setReminder(enabled: Boolean, hour: Int, minute: Int, depositedToday: Boolean) {
            runOnUiThread {
                if (enabled && Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissions(
                        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 4204
                    )
                }
                ReminderReceiver.update(this@MainActivity, enabled, hour, minute, depositedToday)
            }
        }

        /** Fingerprint / face unlock for the PIN lock screen. */
        @JavascriptInterface
        fun unlockWithBiometric() {
            runOnUiThread { startBiometricUnlock() }
        }
    }

    private fun hideSplash() {
        if (splashHidden) return
        splashHidden = true
        splashHandler.removeCallbacksAndMessages(null)
        splash.animate().alpha(0f).setDuration(180).withEndAction {
            splash.visibility = View.GONE
        }.start()
    }

    private fun startBiometricUnlock() {
        val can = BiometricManager.from(this).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        if (can != BiometricManager.BIOMETRIC_SUCCESS) {
            sendBiometricResult(false, "Fingerprint is not set up on this phone — use your PIN.")
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    sendBiometricResult(true, "")
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        sendBiometricResult(false, "Fingerprint did not work — use your PIN.")
                    }
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock MinuBank")
            .setSubtitle("Use your fingerprint")
            .setNegativeButtonText("Use PIN")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()
        prompt.authenticate(info)
    }

    private fun sendBiometricResult(ok: Boolean, message: String) {
        webView.evaluateJavascript(
            "window.__minubankBiometricResult && " +
                "window.__minubankBiometricResult($ok, ${JSONObject.quote(message)})",
            null
        )
    }

    private fun startNativeGoogleSignIn() {
        val webClientId = getString(R.string.google_web_client_id)
        if (webClientId.startsWith("REPLACE_ME")) {
            sendSignInError(
                "Google sign-in is not set up in this build yet. " +
                    "(Owner: paste the Web client ID into strings.xml.)"
            )
            return
        }
        // Button flow: lets the user sign in with an account that is not
        // yet added to this phone (e.g. minubank365@gmail.com).
        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        val credentialManager = CredentialManager.create(this)
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val result = credentialManager.getCredential(this@MainActivity, request)
                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    webView.evaluateJavascript(
                        "window.__minubankGoogleIdToken && " +
                            "window.__minubankGoogleIdToken(${JSONObject.quote(idToken)})",
                        null
                    )
                } else {
                    sendSignInError("Google sign-in returned an unexpected credential. Please try again.")
                }
            } catch (e: GetCredentialCancellationException) {
                sendSignInError("Sign-in was cancelled. Tap Continue with Google when you are ready.")
            } catch (e: NoCredentialException) {
                sendSignInError(
                    "No Google account was available on this phone. " +
                        "Add your Google account in phone Settings, then try again."
                )
            } catch (e: Exception) {
                sendSignInError("Google sign-in failed: ${e.message ?: "please try again."}")
            }
        }
    }

    private fun sendSignInError(message: String) {
        webView.evaluateJavascript(
            "window.__minubankGoogleSignInError && " +
                "window.__minubankGoogleSignInError(${JSONObject.quote(message)})",
            null
        )
    }

    private fun decodeBase64(base64: String): ByteArray? = try {
        Base64.decode(base64, Base64.DEFAULT)
    } catch (e: Exception) {
        null
    }

    private fun safeFilename(filename: String): String =
        filename.substringAfterLast('/').substringAfterLast('\\')
            .ifBlank { "minubank-file" }

    /** Writes bytes to Downloads (MediaStore on API 29+). */
    private fun saveFileBytes(filename: String, mimeType: String, bytes: ByteArray): Boolean {
        val name = safeFilename(filename)
        val mime = mimeType.ifBlank { "application/octet-stream" }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
                ) ?: throw IllegalStateException("Could not create the file")
                try {
                    contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("Could not open the file")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    contentResolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    contentResolver.delete(uri, null, null)
                    throw e
                }
            } else {
                // Pre-Android 10: app-specific Downloads dir (no permission).
                val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: filesDir
                dir.mkdirs()
                File(dir, name).writeBytes(bytes)
            }
            runOnUiThread {
                Toast.makeText(this, "Saved to Downloads", Toast.LENGTH_SHORT).show()
            }
            true
        } catch (e: Exception) {
            runOnUiThread {
                Toast.makeText(
                    this, "Could not save the file: ${e.message}", Toast.LENGTH_LONG
                ).show()
            }
            false
        }
    }

    private fun isExternalScheme(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.startsWith("tel:") ||
            lower.startsWith("mailto:") ||
            lower.startsWith("sms:") ||
            lower.startsWith("geo:") ||
            lower.startsWith("intent:")
    }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No app found to open this link", Toast.LENGTH_SHORT).show()
        }
    }

    private fun errorPageHtml(): String = """
        <!DOCTYPE html>
        <html><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>
          body{background:#eaf4f0;color:#17332c;font-family:sans-serif;
               display:flex;flex-direction:column;align-items:center;
               justify-content:center;min-height:100vh;margin:0;padding:24px;
               text-align:center;box-sizing:border-box}
          h1{font-size:22px;margin:0 0 8px}
          p{color:#5d7a71;margin:0 0 24px;line-height:1.5}
          a{background:#0f766e;color:#fff;text-decoration:none;
            font-weight:bold;padding:14px 36px;border-radius:999px}
        </style></head>
        <body>
          <h1>🐱 No internet connection</h1>
          <p>MinuBank could not load. Check your connection and try again.</p>
          <a href="$APP_URL">Retry</a>
        </body></html>
    """.trimIndent()

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onDestroy() {
        splashHandler.removeCallbacksAndMessages(null)
        webView.destroy()
        super.onDestroy()
    }
}
