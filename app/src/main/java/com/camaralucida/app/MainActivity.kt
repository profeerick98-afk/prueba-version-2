package com.camaralucida.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingWebPermission: PermissionRequest? = null

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val cameraGranted = grants[Manifest.permission.CAMERA] == true || hasCameraPermission()
        pendingWebPermission?.let { req ->
            if (cameraGranted) {
                req.grant(req.resources)
            } else {
                req.deny()
                Toast.makeText(
                    this,
                    "Se necesita permiso de cámara para usar prueba versión 2.",
                    Toast.LENGTH_LONG
                ).show()
            }
            pendingWebPermission = null
        }
        if (cameraGranted) {
            webView.loadUrl("file:///android_asset/index.html")
        }
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback ?: return@registerForActivityResult
        filePathCallback = null
        if (result.resultCode == RESULT_OK) {
            val data = result.data
            val clipData = data?.clipData
            val uris = when {
                clipData != null -> Array(clipData.itemCount) { i -> clipData.getItemAt(i).uri }
                data?.data != null -> arrayOf(data.data!!)
                else -> null
            }
            callback.onReceiveValue(uris)
        } else {
            callback.onReceiveValue(null)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ocultarBarrasSistema()

        webView = WebView(this)
        setContentView(webView)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            useWideViewPort = true
            loadWithOverviewMode = true
        }

        webView.addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    if (hasCameraPermission()) {
                        request.grant(request.resources)
                    } else {
                        pendingWebPermission = request
                        solicitarPermisos()
                    }
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
                return try {
                    pickImageLauncher.launch(Intent.createChooser(intent, "Seleccionar imagen"))
                    true
                } catch (e: Exception) {
                    filePathCallback = null
                    false
                }
            }
        }

        if (hasCameraPermission()) {
            webView.loadUrl("file:///android_asset/index.html")
        } else {
            solicitarPermisos()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) ocultarBarrasSistema()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private fun solicitarPermisos() {
        val perms = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        requestCameraPermission.launch(perms.toTypedArray())
    }

    private fun ocultarBarrasSistema() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    inner class AndroidBridge {

        private var videoOutputStream: OutputStream? = null
        private var videoUri: Uri? = null

        @JavascriptInterface
        fun iniciarVideo(nombreArchivo: String, mimeType: String): Boolean {
            return try {
                val safeMime = if (mimeType.contains("mp4")) "video/mp4" else "video/webm"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, nombreArchivo)
                        put(MediaStore.Video.Media.MIME_TYPE, safeMime)
                        put(
                            MediaStore.Video.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_MOVIES}/prueba-version-2"
                        )
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                    val uri = contentResolver.insert(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        values
                    ) ?: return false
                    videoUri = uri
                    videoOutputStream = contentResolver.openOutputStream(uri)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                        "prueba-version-2"
                    )
                    if (!dir.exists()) dir.mkdirs()
                    val file = File(dir, nombreArchivo)
                    videoUri = Uri.fromFile(file)
                    videoOutputStream = FileOutputStream(file)
                }
                videoOutputStream != null
            } catch (e: Exception) {
                videoOutputStream = null
                videoUri = null
                false
            }
        }

        @JavascriptInterface
        fun guardarChunkVideo(base64Chunk: String) {
            try {
                val bytes = Base64.decode(base64Chunk, Base64.DEFAULT)
                videoOutputStream?.write(bytes)
            } catch (_: Exception) {
            }
        }

        @JavascriptInterface
        fun finalizarVideo() {
            try {
                videoOutputStream?.flush()
                videoOutputStream?.close()
                videoOutputStream = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    videoUri?.let { uri ->
                        val values = ContentValues().apply {
                            put(MediaStore.Video.Media.IS_PENDING, 0)
                        }
                        contentResolver.update(uri, values, null, null)
                    }
                }
                videoUri = null
                runOnUiThread {
                    Toast.makeText(
                        this@MainActivity,
                        "Video guardado en Galería (Movies/prueba-version-2)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(
                        this@MainActivity,
                        "Error al finalizar video: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        @JavascriptInterface
        fun listarCamarasNativas(): String {
            val out = JSONArray()
            try {
                val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val vistos = LinkedHashSet<String>()
                for (id in cm.cameraIdList) {
                    vistos.add(id)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val ch = cm.getCameraCharacteristics(id)
                        for (pid in ch.physicalCameraIds) {
                            vistos.add(pid)
                        }
                    }
                }
                for (id in vistos) {
                    try {
                        val ch = cm.getCameraCharacteristics(id)
                        val facingVal = ch.get(CameraCharacteristics.LENS_FACING)
                        val facing = when (facingVal) {
                            CameraCharacteristics.LENS_FACING_BACK -> "Trasera"
                            CameraCharacteristics.LENS_FACING_FRONT -> "Frontal"
                            CameraCharacteristics.LENS_FACING_EXTERNAL -> "Externa"
                            else -> "Otra"
                        }
                        val focals = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                        val focalMm = focals?.firstOrNull() ?: 0f
                        val minDiopter = ch.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
                        val minFocusCm: Int? = if (minDiopter > 0f) (100f / minDiopter).roundToInt() else null

                        val role = when {
                            facingVal == CameraCharacteristics.LENS_FACING_FRONT -> "Frontal"
                            minFocusCm != null && minFocusCm <= 6 -> "Posible Macro"
                            focalMm in 0.1f..2.6f -> "Gran angular / Panorámica"
                            focalMm >= 6.0f -> "Telefoto / Zoom"
                            else -> "Normal / Principal"
                        }

                        val obj = JSONObject().apply {
                            put("id", id)
                            put("facing", facing)
                            put("focalMm", String.format("%.2f", focalMm))
                            if (minFocusCm != null) put("minFocusCm", minFocusCm) else put("minFocusCm", JSONObject.NULL)
                            put("role", role)
                        }
                        out.put(obj)
                    } catch (_: Exception) {
                    }
                }
            } catch (_: Exception) {
            }
            return out.toString()
        }

        @JavascriptInterface
        fun guardarImagen(dataUrl: String, nombreArchivo: String) {
            try {
                val base64Data = dataUrl.substringAfter("base64,", dataUrl)
                val bytes = Base64.decode(base64Data, Base64.DEFAULT)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, nombreArchivo)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/prueba-version-2"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = contentResolver.insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        values
                    ) ?: throw IllegalStateException("No se pudo crear el archivo en galería")

                    contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    contentResolver.update(uri, values, null, null)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "prueba-version-2"
                    )
                    if (!dir.exists()) dir.mkdirs()
                    val file = File(dir, nombreArchivo)
                    FileOutputStream(file).use { it.write(bytes) }
                }

                runOnUiThread {
                    Toast.makeText(
                        this@MainActivity,
                        "Guardado en Galería (Pictures/prueba-version-2)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(
                        this@MainActivity,
                        "Error al guardar captura: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
}
