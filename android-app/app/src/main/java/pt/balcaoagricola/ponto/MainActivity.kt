package pt.balcaoagricola.ponto

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.messaging.FirebaseMessaging
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    companion object {
        private const val APP_URL = "https://balcaoagricola.github.io/ponto/"
        private const val CHANNEL_ID = "ponto_balcao_alertas_v1"
        private const val REQ_PERMS = 1001
    }

    private lateinit var rootLayout: FrameLayout
    private lateinit var webView: WebView
    private var splashView: View? = null
    private var splashStartedAt: Long = 0L
    private var splashHiding = false
    private var splashDone = false
    private var biometricPromptActive = false
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var cameraImageUri: Uri? = null
    private var notifCounter = 100
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback
        filePathCallback = null
        if (callback == null) return@registerForActivityResult

        if (result.resultCode != Activity.RESULT_OK) {
            callback.onReceiveValue(null)
            return@registerForActivityResult
        }

        val data = result.data
        val uris = mutableListOf<Uri>()

        if (data?.clipData != null) {
            val clip = data.clipData!!
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let { uris.add(it) }
            }
        } else if (data?.data != null) {
            uris.add(data.data!!)
        } else if (cameraImageUri != null) {
            uris.add(cameraImageUri!!)
        }

        callback.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        /* Edge-to-Edge limpo com ajuste real do teclado virtual (IME) para Android 7 até Android 17 */
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        rootLayout = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#FAF7F2"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#FAF7F2"))
        }

        rootLayout.addView(webView)
        splashView = criarSplashView()
        rootLayout.addView(splashView)
        setContentView(rootLayout)
        Handler(Looper.getMainLooper()).postDelayed({ esconderSplash() }, 4500)

        /* Aplica os insets reais da barra de estado + barra de navegação + teclado virtual (IME).
         * Consome os insets para que a WebView não volte a somar env(safe-area-inset-top) por cima. */
        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { view, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomPadding = max(sysBars.bottom, ime.bottom)
            view.setPadding(sysBars.left, sysBars.top, sysBars.right, bottomPadding)
            WindowInsetsCompat.CONSUMED
        }

        criarCanalNotificacoes()
        inicializarTokenFcm()
        pedirPermissoesEssenciais()
        configurarWebView()
        configurarBotaoVoltar()
        registarMonitorRede()

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            webView.loadUrl(APP_URL)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) {
            webView.onResume()
            webView.settings.cacheMode = if (temInternet()) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ELSE_NETWORK
        }
    }

    override fun onPause() {
        if (::webView.isInitialized) {
            webView.onPause()
        }
        super.onPause()
    }

    override fun onDestroy() {
        desregistarMonitorRede()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configurarWebView() {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.setGeolocationEnabled(true)
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        /* Com internet usa versão mais recente; sem internet abre imediatamente da cache local (Modo Offline) */
        settings.cacheMode = if (temInternet()) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ELSE_NETWORK
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(false)
        /* Mantém o layout e teclado numérico sempre proporcionais mesmo com fonte grande nas definições do Android */
        settings.textZoom = 100

        /* Garante que marca e modelo reais do smartphone aparecem sempre no User-Agent */
        val marca = Build.MANUFACTURER.orEmpty().trim()
        val modelo = Build.MODEL.orEmpty().trim()
        val infoEquip = if (modelo.startsWith(marca, ignoreCase = true)) modelo else "$marca $modelo".trim()
        if (infoEquip.isNotEmpty() && !settings.userAgentString.contains(modelo, ignoreCase = true)) {
            settings.userAgentString = settings.userAgentString + " ($infoEquip)"
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        /* Ponte nativa ligada ao index.html (window.Android.showNotification) */
        webView.addJavascriptInterface(AndroidBridge(this), "Android")

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                esconderSplash()
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                if (url.startsWith("https://balcaoagricola.github.io") ||
                    url.startsWith("https://script.google.com") ||
                    url.startsWith("https://script.googleusercontent.com")
                ) {
                    return false
                }
                /* Links externos (Google Drive, PDFs, mailto, tel) abrem na app adequada do Android */
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    true
                } catch (_: Exception) {
                    false
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    /* Se falhou por falta de rede, tenta 1 vez carregar a versão em cache offline antes de mostrar aviso */
                    if (!temInternet() && view != null && view.settings.cacheMode != WebSettings.LOAD_CACHE_ELSE_NETWORK) {
                        view.settings.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
                        view.loadUrl(APP_URL)
                        return
                    }
                    val offlineHtml = """
                        <!DOCTYPE html><html lang="pt"><head><meta charset="UTF-8">
                        <meta name="viewport" content="width=device-width,initial-scale=1">
                        <style>
                          body{font-family:sans-serif;background:#faf7f2;color:#1e293b;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;padding:24px;text-align:center;}
                          .card{background:#fff;border-radius:18px;padding:28px 22px;max-width:340px;box-shadow:0 8px 24px rgba(0,0,0,.08);}
                          h2{margin:0 0 10px;color:#0f2942;font-size:1.15rem;}
                          p{margin:0 0 18px;color:#64748b;font-size:.92rem;line-height:1.5;}
                          button{background:#b45309;color:#fff;border:none;border-radius:12px;padding:13px 22px;font-weight:700;font-size:.95rem;width:100%;}
                        </style></head><body><div class="card">
                          <h2>Sem ligação à internet</h2>
                          <p>Verifique o Wi-Fi ou dados móveis e toque abaixo para abrir o Registo de Ponto.</p>
                          <button onclick="location.href='$APP_URL'">Tentar novamente</button>
                        </div></body></html>
                    """.trimIndent()
                    view?.loadDataWithBaseURL(APP_URL, offlineHtml, "text/html", "UTF-8", null)
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin, true, false)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                runOnUiThread {
                    request?.grant(request.resources)
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback

                val intentsExtra = mutableListOf<Intent>()

                /* Opção de tirar fotografia diretamente com a câmara para comprovativos */
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED
                ) {
                    try {
                        val photoFile = criarFicheiroFotoTemporario()
                        val photoUri = FileProvider.getUriForFile(
                            this@MainActivity,
                            "${packageName}.fileprovider",
                            photoFile
                        )
                        cameraImageUri = photoUri
                        val camIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                            putExtra(MediaStore.EXTRA_OUTPUT, photoUri)
                            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        intentsExtra.add(camIntent)
                    } catch (_: Exception) {
                        cameraImageUri = null
                    }
                } else {
                    cameraImageUri = null
                }

                val contentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "application/pdf"))
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }

                val chooser = Intent(Intent.ACTION_CHOOSER).apply {
                    putExtra(Intent.EXTRA_INTENT, contentIntent)
                    putExtra(Intent.EXTRA_TITLE, "Escolher comprovativo ou tirar foto")
                    if (intentsExtra.isNotEmpty()) {
                        putExtra(Intent.EXTRA_INITIAL_INTENTS, intentsExtra.toTypedArray())
                    }
                }

                return try {
                    fileChooserLauncher.launch(chooser)
                    true
                } catch (_: Exception) {
                    this@MainActivity.filePathCallback = null
                    false
                }
            }
        }
    }

    private fun criarSplashView(): View {
        splashStartedAt = SystemClock.elapsedRealtime()
        splashHiding = false
        val density = resources.displayMetrics.density
        val screenW = resources.displayMetrics.widthPixels

        val bgDrawable = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.parseColor("#FCF9F5"),
                Color.parseColor("#FAF7F2"),
                Color.parseColor("#F2E9DC")
            )
        )

        val container = FrameLayout(this).apply {
            background = bgDrawable
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val topAccent = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.parseColor("#78350F"),
                    Color.parseColor("#B45309"),
                    Color.parseColor("#15803D")
                )
            )
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                (4 * density).toInt(),
                Gravity.TOP
            )
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val sidePad = (28 * density).toInt()
            setPadding(sidePad, 0, sidePad, (28 * density).toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val logo = ImageView(this).apply {
            setImageResource(R.drawable.splash_logo)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            maxHeight = (225 * density).toInt()
            val w = min((325 * density).toInt(), (screenW * 0.80f).toInt())
            layoutParams = LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (22 * density).toInt()
            }
            alpha = 0f
            scaleX = 0.92f
            scaleY = 0.92f
        }

        val divider = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.parseColor("#B45309"),
                    Color.parseColor("#15803D")
                )
            ).apply {
                cornerRadius = 4 * density
            }
            layoutParams = LinearLayout.LayoutParams(
                (64 * density).toInt(),
                (3 * density).toInt()
            ).apply {
                bottomMargin = (18 * density).toInt()
            }
            alpha = 0f
            scaleX = 0.4f
        }

        val titulo = TextView(this).apply {
            text = "REGISTO DE PONTO"
            textSize = 21f
            letterSpacing = 0.16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E293B"))
            gravity = Gravity.CENTER
            alpha = 0f
            translationY = 12 * density
        }

        box.addView(logo)
        box.addView(divider)
        box.addView(titulo)
        container.addView(box)
        container.addView(topAccent)

        logo.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(520)
            .setInterpolator(DecelerateInterpolator())
            .start()

        divider.animate()
            .alpha(1f)
            .scaleX(1f)
            .setStartDelay(160)
            .setDuration(420)
            .setInterpolator(DecelerateInterpolator())
            .start()

        titulo.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(220)
            .setDuration(480)
            .setInterpolator(DecelerateInterpolator())
            .start()

        return container
    }

    private fun esconderSplash() {
        val sv = splashView ?: return
        if (splashHiding) return
        splashHiding = true

        val elapsed = SystemClock.elapsedRealtime() - splashStartedAt
        val remaining = max(0L, 2600L - elapsed)

        Handler(Looper.getMainLooper()).postDelayed({
            val current = splashView ?: return@postDelayed
            splashView = null
            current.animate()
                .alpha(0f)
                .scaleX(1.03f)
                .scaleY(1.03f)
                .setDuration(600)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction {
                    splashDone = true
                    try { rootLayout.removeView(current) } catch (_: Exception) {}
                    try {
                        webView.evaluateJavascript(
                            "window._onAndroidSplashDone && window._onAndroidSplashDone();",
                            null
                        )
                    } catch (_: Exception) {}
                }
                .start()
        }, remaining)
    }

    private fun registarMonitorRede() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    runOnUiThread {
                        if (::webView.isInitialized) {
                            webView.settings.cacheMode = WebSettings.LOAD_DEFAULT
                            webView.evaluateJavascript("window.dispatchEvent(new Event('online'));", null)
                        }
                    }
                }
            }
            cm.registerNetworkCallback(req, cb)
            networkCallback = cb
        } catch (_: Exception) {}
    }

    private fun desregistarMonitorRede() {
        try {
            val cb = networkCallback ?: return
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.unregisterNetworkCallback(cb)
            networkCallback = null
        } catch (_: Exception) {}
    }

    private fun temInternet(): Boolean {
        return try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    private fun criarFicheiroFotoTemporario(): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File.createTempFile("COMPROVATIVO_${stamp}_", ".jpg", cacheDir)
    }

    private fun configurarBotaoVoltar() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    moveTaskToBack(true)
                }
            }
        })
    }

    private fun pedirPermissoesEssenciais() {
        val lista = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            lista.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val faltam = lista.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (faltam.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, faltam.toTypedArray(), REQ_PERMS)
        }
    }

    private fun inicializarTokenFcm() {
        try {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    getSharedPreferences("ponto_fcm", Context.MODE_PRIVATE)
                        .edit()
                        .putString("fcm_token", token)
                        .apply()
                    val tQ = JSONObject.quote(token)
                    runOnUiThread {
                        try {
                            if (::webView.isInitialized) {
                                webView.evaluateJavascript(
                                    "window._onAndroidFcmToken && window._onAndroidFcmToken($tQ);",
                                    null
                                )
                            }
                        } catch (_: Exception) {}
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun criarCanalNotificacoes() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Alertas de Ponto · Balcão Agrícola",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notificações em tempo real de picagens e pedidos de ausência"
                enableVibration(true)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    inner class AndroidBridge(private val ctx: Context) {
        private val bioPrefs by lazy {
            ctx.getSharedPreferences("ponto_bio_secure", Context.MODE_PRIVATE)
        }

        @JavascriptInterface
        fun isSplashFinished(): Boolean = splashDone

        @JavascriptInterface
        fun getFcmToken(): String {
            val saved = try {
                ctx.getSharedPreferences("ponto_fcm", Context.MODE_PRIVATE)
                    .getString("fcm_token", "") ?: ""
            } catch (_: Exception) {
                ""
            }
            if (saved.isBlank()) {
                inicializarTokenFcm()
            }
            return saved
        }

        @JavascriptInterface
        fun isBiometricAvailable(): Boolean {
            return try {
                val bm = BiometricManager.from(ctx)
                val res = bm.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                )
                res == BiometricManager.BIOMETRIC_SUCCESS
            } catch (_: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun getBiometricInfo(): String {
            return try {
                val obj = JSONObject()
                obj.put("available", isBiometricAvailable())
                val enabled = bioPrefs.getBoolean("bio_enabled", false) &&
                    !bioPrefs.getString("bio_pin", "").isNullOrBlank()
                obj.put("enabled", enabled)
                obj.put("nome", if (enabled) (bioPrefs.getString("bio_nome", "") ?: "") else "")
                obj.toString()
            } catch (_: Exception) {
                "{\"available\":false,\"enabled\":false,\"nome\":\"\"}"
            }
        }

        @JavascriptInterface
        fun bindBiometric(nome: String?, pin: String?) {
            val nomeLimpo = (nome ?: "").trim()
            val pinLimpo = (pin ?: "").trim()
            if (nomeLimpo.isBlank() || !Regex("^[0-9]{4}$").matches(pinLimpo)) {
                notificarBindBiometriaJs(false, "", "Dados inválidos para associar biometria.")
                return
            }
            if (!isBiometricAvailable()) {
                notificarBindBiometriaJs(false, "", "Este smartphone não tem impressão digital configurada.")
                return
            }
            runOnUiThread {
                if (biometricPromptActive) return@runOnUiThread
                biometricPromptActive = true
                try {
                    val executor = ContextCompat.getMainExecutor(this@MainActivity)
                    val prompt = BiometricPrompt(
                        this@MainActivity,
                        executor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                biometricPromptActive = false
                                bioPrefs.edit()
                                    .putBoolean("bio_enabled", true)
                                    .putString("bio_nome", nomeLimpo)
                                    .putString("bio_pin", pinLimpo)
                                    .apply()
                                notificarBindBiometriaJs(true, nomeLimpo, "")
                            }

                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                biometricPromptActive = false
                                notificarBindBiometriaJs(false, "", errString.toString())
                            }
                        }
                    )
                    val info = BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Ativar Impressão Digital")
                        .setSubtitle("Confirmar biometria para $nomeLimpo")
                        .setNegativeButtonText("Cancelar")
                        .setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                BiometricManager.Authenticators.BIOMETRIC_WEAK
                        )
                        .build()
                    prompt.authenticate(info)
                } catch (e: Exception) {
                    biometricPromptActive = false
                    notificarBindBiometriaJs(false, "", e.message ?: "Erro ao iniciar biometria.")
                }
            }
        }

        @JavascriptInterface
        fun authenticateBiometric() {
            val enabled = bioPrefs.getBoolean("bio_enabled", false)
            val nome = bioPrefs.getString("bio_nome", "") ?: ""
            val pin = bioPrefs.getString("bio_pin", "") ?: ""
            if (!enabled || !Regex("^[0-9]{4}$").matches(pin) || !isBiometricAvailable()) {
                notificarAuthBiometriaJs(false, "", "unavailable")
                return
            }
            runOnUiThread {
                if (biometricPromptActive) return@runOnUiThread
                biometricPromptActive = true
                try {
                    val executor = ContextCompat.getMainExecutor(this@MainActivity)
                    val prompt = BiometricPrompt(
                        this@MainActivity,
                        executor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                biometricPromptActive = false
                                notificarAuthBiometriaJs(true, pin, "")
                            }

                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                biometricPromptActive = false
                                notificarAuthBiometriaJs(false, "", "cancelled")
                            }
                        }
                    )
                    val horaAtual = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                    val saudacao = when {
                        horaAtual in 5..12 -> "Bom dia"
                        horaAtual in 13..19 -> "Boa tarde"
                        else -> "Boa noite"
                    }
                    val tituloBio = if (nome.isNotBlank()) "$saudacao, $nome" else saudacao
                    val info = BiometricPrompt.PromptInfo.Builder()
                        .setTitle(tituloBio)
                        .setSubtitle("Escolha uma das opções para registar o ponto")
                        .setNegativeButtonText("Usar PIN")
                        .setConfirmationRequired(false)
                        .setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                BiometricManager.Authenticators.BIOMETRIC_WEAK
                        )
                        .build()
                    prompt.authenticate(info)
                } catch (_: Exception) {
                    biometricPromptActive = false
                    notificarAuthBiometriaJs(false, "", "error")
                }
            }
        }

        @JavascriptInterface
        fun clearBiometric(): Boolean {
            return try {
                bioPrefs.edit().clear().apply()
                true
            } catch (_: Exception) {
                false
            }
        }

        private fun notificarBindBiometriaJs(ok: Boolean, nome: String, erro: String) {
            val nQ = JSONObject.quote(nome)
            val eQ = JSONObject.quote(erro)
            runOnUiThread {
                try {
                    webView.evaluateJavascript(
                        "window._onAndroidBiometricBind && window._onAndroidBiometricBind($ok, $nQ, $eQ);",
                        null
                    )
                } catch (_: Exception) {}
            }
        }

        private fun notificarAuthBiometriaJs(ok: Boolean, pin: String, motivo: String) {
            val pQ = JSONObject.quote(pin)
            val mQ = JSONObject.quote(motivo)
            runOnUiThread {
                try {
                    webView.evaluateJavascript(
                        "window._onAndroidBiometricAuth && window._onAndroidBiometricAuth($ok, $pQ, $mQ);",
                        null
                    )
                } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun openLocationSettings() {
            runOnUiThread {
                try {
                    val i = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    ctx.startActivity(i)
                } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun isGpsEnabled(): Boolean {
            return try {
                val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            } catch (_: Exception) {
                true
            }
        }

        @JavascriptInterface
        fun showNotification(title: String?, body: String?) {
            val titulo = if (title.isNullOrBlank()) "Ponto Digital" else title
            val texto = body.orEmpty()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            val intent = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            val pending = PendingIntent.getActivity(ctx, 0, intent, pendingFlags)

            val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_ponto)
                .setContentTitle(titulo)
                .setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build()

            try {
                NotificationManagerCompat.from(ctx).notify(notifCounter++, notif)
            } catch (_: SecurityException) {
            }
        }
    }
}
