/*
 * 高德地图（旧版 3D SDK + 离线地图）首页地图组件。
 * 只负责显示与切换，不替代原有 Mapsforge 离线地图。
 */
package de.tadris.fitness.ui.map

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.MapsInitializer
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.MarkerOptions
import de.tadris.fitness.Instance
import de.tadris.fitness.R
import org.mapsforge.core.model.LatLong
import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/** 高德 SDK 初始化状态，保证隐私合规调用在任何地图接口之前。 */
object AmapMapSupport {
    private const val TAG = "AmapMapSupport"

    @Volatile
    private var initializedKey: String? = null

    @Synchronized
    fun ensureInitialized(context: Context, key: String): Boolean {
        val trimmed = key.trim()
        if (trimmed.isBlank()) return false
        if (initializedKey == trimmed) return true
        return try {
            val appContext = context.applicationContext
            MapsInitializer.updatePrivacyShow(appContext, true, true)
            MapsInitializer.updatePrivacyAgree(appContext, true)
            // 按高德文档：在初始化地图/下载离线地图前先设置独立存储目录
            val amapDir = File(appContext.filesDir, "amap").apply { mkdirs() }.absolutePath
            MapsInitializer.sdcardDir = amapDir
            prepareHttpsOfflineConfig(appContext, amapDir)
            // 高德要求 setApiKey 必须在 SDK 初始化之前；initialize 后再设一次，让 SDK 用应用上下文持久化保存
            MapsInitializer.setProtocol(MapsInitializer.HTTPS)
            MapsInitializer.setApiKey(trimmed)
            MapsInitializer.initialize(appContext)
            MapsInitializer.setApiKey(trimmed)
            initializedKey = trimmed
            Log.i(TAG, "高德地图 SDK 初始化完成，版本=${MapsInitializer.getVersion()}")
            true
        } catch (e: Throwable) {
            Log.e(TAG, "高德地图 SDK 初始化失败", e)
            false
        }
    }

    /**
     * 高德 11.x 内置离线城市表使用的下载地址是 http://offlinedata.alicdn.com。
     * 部分网络/系统会拦截明文 HTTP 或直接返回网络异常 101；这里把内置城市表解压后
     * 将下载地址改成 HTTPS，写入 SDK 优先读取的 data_v6/offlinemapv4.png。
     */
    private fun prepareHttpsOfflineConfig(appContext: Context, amapDir: String) {
        try {
            val configDir = File(amapDir, "data_v6").apply { mkdirs() }
            val configFile = File(configDir, "offlinemapv4.png")
            val json = appContext.assets.open("offlinemapv4.png").use { input ->
                GZIPInputStream(input).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            val httpsJson = json.replace("http://offlinedata.alicdn.com/", "https://offlinedata.alicdn.com/")
            configFile.writeText(httpsJson, Charsets.UTF_8)
            Log.i(TAG, "离线城市配置已切换为 HTTPS：${configFile.absolutePath}")
        } catch (e: Throwable) {
            // 写失败不阻断地图初始化，SDK 仍会回退读取内置配置
            Log.w(TAG, "准备 HTTPS 离线城市配置失败", e)
        }
    }

    fun ensureInitialized(context: Context): Boolean {
        val key = Instance.getInstance(context).userPreferences.amapSdkKey
        return ensureInitialized(context, key)
    }

    /** 当前安装包实际用于高德校验的 SHA1（来自 APK 签名证书）。 */
    @Suppress("DEPRECATION")
    fun signatureSha1(context: Context): String {
        return try {
            val pm = context.packageManager
            val pkg = context.packageName
            val cert = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                info.signingInfo?.apkContentsSigners?.firstOrNull()
                    ?: info.signingInfo?.signingCertificateHistory?.firstOrNull()
            } else {
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
            }
            cert?.let {
                MessageDigest.getInstance("SHA-1").digest(it.toByteArray())
                    .joinToString(":") { b -> String.format("%02X", b.toInt() and 0xFF) }
            } ?: "未知"
        } catch (t: Throwable) {
            "读取失败：${t.message ?: t.javaClass.simpleName}"
        }
    }

    /** 读取高德 SDK 最近一次鉴权结果（兼容 10.x 和 11.x 的内部字段）。 */
    fun lastAuthDiagnostic(): String {
        for (className in listOf("com.amap.api.col.3sl.im", "com.amap.api.col.3sl.o9")) {
            try {
                val clazz = Class.forName(className)
                val status = clazz.getField("a").getInt(null)
                val message = (clazz.getField("b").get(null) as? String).orEmpty()
                return when (status) {
                    1 -> "已通过"
                    0 -> "未通过${if (message.isBlank()) "（无返回说明）" else "：$message"}"
                    else -> "尚未完成${if (message.isBlank()) "" else "：$message"}"
                }
            } catch (_: Throwable) {
            }
        }
        return "暂时读不到"
    }

    /** 调用高德 SDK 自己的算法生成它实际发给服务器的安全码（SHA1:包名）。 */
    private fun sdkScode(context: Context): String {
        val candidates = listOf(
            "com.amap.api.col.3sl.il" to "e",
            "com.amap.api.col.3sl.n9" to "g"
        )
        for ((className, methodName) in candidates) {
            try {
                val clazz = Class.forName(className)
                val value = clazz.getMethod(methodName, Context::class.java).invoke(null, context) as? String
                if (!value.isNullOrBlank()) return value
            } catch (_: Throwable) {
            }
        }
        return "${signatureSha1(context)}:${context.packageName}"
    }

    fun buildDiagnostic(context: Context, key: String): String {
        val debuggable = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val sb = StringBuilder()
        sb.appendLine("当前包名：${context.packageName}")
        sb.appendLine("签名SHA1：${signatureSha1(context)}")
        sb.appendLine("高德SDK安全码：${sdkScode(context)}")
        sb.appendLine("安装包类型：${if (debuggable) "调试版（高德校验调试版SHA1）" else "正式版（高德校验发布版SHA1）"}")
        sb.appendLine("高德SDK版本：${MapsInitializer.getVersion()}")
        sb.appendLine("Android平台Key：${if (key.isBlank()) "未填写" else "已填写（${key.trim().length}位）"}")
        sb.appendLine("高德鉴权状态：${lastAuthDiagnostic()}")
        return sb.toString().trim()
    }
}

/**
 * 首页使用的高德 3D 地图。没有填写有效 Android 平台 Key 时显示提示，不崩溃。
 */
@Composable
fun AmapHomeMapView(
    currentPosition: LatLong?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = remember { Instance.getInstance(context).userPreferences }
    val sdkKey = prefs.amapSdkKey.trim()
    val ready = remember(sdkKey) {
        AmapMapSupport.ensureInitialized(context, sdkKey)
    }

    if (!ready) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFFEFF3F1)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(
                    if (sdkKey.isBlank()) R.string.amapMapNoKeyHint
                    else R.string.amapMapInitFailedHint
                ),
                color = Color(0xFF52605A),
                modifier = Modifier.padding(24.dp),
            )
        }
        return
    }

    val mapView = remember {
        MapView(context).apply { onCreate(null) }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var centered by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, mapView) {
        val aMap = mapView.map
        aMap.setMapType(AMap.MAP_TYPE_NORMAL)
        aMap.setMyLocationEnabled(false)
        aMap.uiSettings.setMyLocationButtonEnabled(false)
        aMap.uiSettings.setZoomControlsEnabled(false)
        aMap.uiSettings.setCompassEnabled(false)
        aMap.uiSettings.setScaleControlsEnabled(true)
        aMap.uiSettings.setRotateGesturesEnabled(true)
        aMap.uiSettings.setTiltGesturesEnabled(false)

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(currentPosition, mapView) {
        val position = currentPosition ?: return@LaunchedEffect
        val latLng = LatLng(position.latitude, position.longitude)
        val aMap = mapView.map
        aMap.clear()
        aMap.addMarker(MarkerOptions().position(latLng).title("当前位置"))
        if (!centered) {
            aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(latLng, 17f))
            centered = true
        } else {
            aMap.animateCamera(CameraUpdateFactory.newLatLng(latLng), 300L, null)
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
    )
}