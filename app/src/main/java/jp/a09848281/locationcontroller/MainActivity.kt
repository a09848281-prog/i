package jp.a09848281.locationcontroller

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var diagnostics: TextView
    private lateinit var shizukuStatus: TextView
    private lateinit var routeStatus: TextView
    private lateinit var startLat: EditText
    private lateinit var startLon: EditText
    private lateinit var endLat: EditText
    private lateinit var endLon: EditText
    private val handler = Handler(Looper.getMainLooper())
    private var routeRunning = false
    private var routeStep = 0
    private val routeSteps = 60
    private var routeA = Pair(35.681236, 139.767125)
    private var routeB = Pair(35.6895, 139.6917)
    private var gnssCallback: GnssStatus.Callback? = null
    private val shizukuPermissionListener =
        Shizuku.OnRequestPermissionResultListener { _, _ -> refreshShizuku() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 28)
        }
        root.addView(label("Advanced Location Controller Pro", 24f))
        root.addView(label("位置情報テスト・端末診断", 14f))
        root.addView(section("端末・位置情報診断"))
        diagnostics = label("診断中…", 14f)
        root.addView(diagnostics)
        root.addView(button("位置情報の権限を許可") { requestLocationPermission() })
        root.addView(button("Android位置情報設定を開く") {
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        })
        root.addView(button("診断を更新") { refreshDiagnostics() })

        root.addView(section("Shizuku連携（追加診断用）"))
        shizukuStatus = label("接続状態を確認中…", 14f)
        root.addView(shizukuStatus)
        root.addView(button("Shizukuの権限を要求") { requestShizukuPermission() })
        root.addView(button("Shizukuアプリを開く") {
            val launch = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            if (launch != null) startActivity(launch)
            else Toast.makeText(this, "Shizukuがインストールされていません", Toast.LENGTH_LONG).show()
        })

        root.addView(section("ルートシミュレーター（アプリ内プレビュー専用）"))
        root.addView(label("開始地点", 13f))
        startLat = edit("開始 緯度", "35.681236")
        startLon = edit("開始 経度", "139.767125")
        endLat = edit("終了 緯度", "35.689500")
        endLon = edit("終了 経度", "139.691700")
        root.addView(startLat)
        root.addView(startLon)
        root.addView(label("終了地点", 13f))
        root.addView(endLat)
        root.addView(endLon)
        routeStatus = label("停止中", 14f)
        root.addView(routeStatus)
        root.addView(button("ルートプレビュー開始") { startRoutePreview() })
        root.addView(button("停止") { stopRoutePreview() })

        root.addView(section("利用上の注意"))
        root.addView(label(
            "このシミュレーターはアプリ内で座標を計算して表示するだけです。Android全体の位置情報を書き換えたり、Bumpなど第三者アプリの偽装検知・サーバー検証を回避したりする機能はありません。模擬位置情報が必要な場合は、開発者向けオプションで利用者自身がテスト用アプリを選択し、自分が管理するアプリで検証してください。",
            13f
        ))
        setContentView(ScrollView(this).apply {
            addView(root)
            isFillViewport = true
        })
        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        refreshDiagnostics()
        refreshShizuku()
    }

    private fun label(value: String, size: Float) = TextView(this).apply {
        text = value
        textSize = size
        setPadding(0, 8, 0, 8)
    }

    private fun section(value: String) = TextView(this).apply {
        text = value
        textSize = 18f
        setPadding(0, 22, 0, 8)
    }

    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun edit(hintText: String, initial: String) = EditText(this).apply {
        hint = hintText
        setText(initial)
        maxLines = 1
        setSingleLine(true)
        inputType = android.text.InputType.TYPE_CLASS_NUMBER or
            android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or
            android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
    }

    private fun hasLocationPermission(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun requestLocationPermission() {
        requestPermissions(arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ), REQUEST_LOCATION)
    }

    private fun refreshDiagnostics() {
        val manager = getSystemService(LOCATION_SERVICE) as LocationManager
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val gps = runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val network = runCatching { manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        val last = if (hasLocationPermission()) {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
                .maxByOrNull { it.time }
        } else null

        diagnostics.text = buildString {
            appendLine("端末: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
            appendLine("Android: ${android.os.Build.VERSION.RELEASE} / API ${android.os.Build.VERSION.SDK_INT}")
            appendLine("正確な位置情報: ${if (fine) "許可" else "未許可"}")
            appendLine("おおよその位置情報: ${if (coarse) "許可" else "未許可"}")
            appendLine("GPSプロバイダー: ${if (gps) "有効" else "無効"}")
            appendLine("ネットワークプロバイダー: ${if (network) "有効" else "無効"}")
            if (last != null) {
                appendLine("最終取得座標: ${"%.6f".format(Locale.US, last.latitude)}, ${"%.6f".format(Locale.US, last.longitude)}")
                appendLine("精度: ${last.accuracy} m")
                append("取得時刻: ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(last.time))}")
            } else {
                append("最終取得座標: ${if (hasLocationPermission()) "まだありません" else "権限が必要です"}")
            }
        }
        refreshGnss(manager)
    }

    private fun refreshGnss(manager: LocationManager) {
        if (!hasLocationPermission()) return
        try {
            gnssCallback?.let { manager.unregisterGnssStatusCallback(it) }
            val callback = object : GnssStatus.Callback() {
                override fun onSatelliteStatusChanged(status: GnssStatus) {
                    var inUse = 0
                    for (i in 0 until status.satelliteCount) if (status.usedInFix(i)) inUse++
                    diagnostics.text = diagnostics.text.toString() +
                        "\nGNSS衛星: ${status.satelliteCount} 基 / 測位使用中: ${inUse} 基"
                }
            }
            gnssCallback = callback
            manager.registerGnssStatusCallback(callback, Handler(Looper.getMainLooper()))
        } catch (_: SecurityException) {
            // Permission can be revoked while the screen is open.
        } catch (_: Exception) {
            // GNSS status is not available on every device.
        }
    }

    private fun refreshShizuku() {
        val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = running && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        shizukuStatus.text = when {
            !running -> "状態: 未接続（Shizukuアプリでサービスを開始してください）"
            granted -> "状態: 接続済み・権限許可済み"
            else -> "状態: 接続済み・追加権限が必要"
        }
    }

    private fun requestShizukuPermission() {
        val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!running) {
            Toast.makeText(this, "先にShizukuアプリでサービスを開始してください", Toast.LENGTH_LONG).show()
            refreshShizuku()
            return
        }
        if (runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)) {
            Toast.makeText(this, "Shizuku権限は許可済みです", Toast.LENGTH_SHORT).show()
        } else {
            runCatching { Shizuku.requestPermission(SHIZUKU_REQUEST) }
                .onFailure { Toast.makeText(this, "権限要求に失敗しました: ${it.message}", Toast.LENGTH_LONG).show() }
        }
        refreshShizuku()
    }

    private fun startRoutePreview() {
        val aLat = startLat.text.toString().toDoubleOrNull()
        val aLon = startLon.text.toString().toDoubleOrNull()
        val bLat = endLat.text.toString().toDoubleOrNull()
        val bLon = endLon.text.toString().toDoubleOrNull()
        if (aLat == null || aLon == null || bLat == null || bLon == null ||
            aLat !in -90.0..90.0 || bLat !in -90.0..90.0 ||
            aLon !in -180.0..180.0 || bLon !in -180.0..180.0
        ) {
            Toast.makeText(this, "緯度・経度を正しく入力してください", Toast.LENGTH_LONG).show()
            return
        }
        routeA = Pair(aLat, aLon)
        routeB = Pair(bLat, bLon)
        routeStep = 0
        routeRunning = true
        handler.removeCallbacks(routeTick)
        handler.post(routeTick)
    }

    private val routeTick = object : Runnable {
        override fun run() {
            if (!routeRunning) return
            val t = routeStep.toDouble() / routeSteps.toDouble()
            val lat = routeA.first + (routeB.first - routeA.first) * t
            val lon = routeA.second + (routeB.second - routeA.second) * t
            routeStatus.text = "プレビュー ${routeStep}/${routeSteps}\n緯度: ${"%.6f".format(Locale.US, lat)}\n経度: ${"%.6f".format(Locale.US, lon)}"
            if (routeStep >= routeSteps) {
                routeRunning = false
                routeStatus.text = routeStatus.text.toString() + "\n完了"
            } else {
                routeStep++
                handler.postDelayed(this, 1000L)
            }
        }
    }

    private fun stopRoutePreview() {
        routeRunning = false
        handler.removeCallbacks(routeTick)
        routeStatus.text = "停止中"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_LOCATION) refreshDiagnostics()
    }

    override fun onResume() {
        super.onResume()
        if (::diagnostics.isInitialized) refreshDiagnostics()
        if (::shizukuStatus.isInitialized) refreshShizuku()
    }

    override fun onDestroy() {
        stopRoutePreview()
        gnssCallback?.let { callback ->
            runCatching { (getSystemService(LOCATION_SERVICE) as LocationManager).unregisterGnssStatusCallback(callback) }
        }
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_LOCATION = 100
        private const val SHIZUKU_REQUEST = 200
    }
}
