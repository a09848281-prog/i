package jp.a09848281.locationcontroller

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
        }
        content.addView(TextView(this).apply {
            text = "Advanced Location Controller Pro"
            textSize = 23f
        })
        status = TextView(this).apply {
            textSize = 15f
            setPadding(0, 20, 0, 20)
        }
        content.addView(status)
        content.addView(actionButton("位置情報の権限を許可") { requestLocationPermission() })
        content.addView(actionButton("位置情報設定を開く") {
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        })
        content.addView(actionButton("開発者向けオプションを開く") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        })
        content.addView(actionButton("診断を更新") { refreshDiagnostics() })
        content.addView(TextView(this).apply {
            text = "\nこのアプリは、自分が管理するアプリや許可を得たテスト環境向けの位置情報テスト・診断ツールです。Androidの模擬位置情報は模擬データとして識別される場合があり、第三者アプリの検証を回避するものではありません。"
            textSize = 13f
        })
        setContentView(ScrollView(this).apply { addView(content) })
        refreshDiagnostics()
    }

    private fun actionButton(label: String, action: () -> Unit) =
        Button(this).apply {
            text = label
            setOnClickListener { action() }
        }

    private fun requestLocationPermission() {
        if (Build.VERSION.SDK_INT >= 23 &&
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ), 100
            )
        } else {
            refreshDiagnostics()
        }
    }

    private fun refreshDiagnostics() {
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val manager = getSystemService(LOCATION_SERVICE) as LocationManager
        val gps = runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val network = runCatching { manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        status.text = buildString {
            appendLine("端末: " + Build.MANUFACTURER + " " + Build.MODEL)
            appendLine("Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")")
            appendLine("正確な位置情報権限: " + if (fine) "許可" else "未許可")
            appendLine("おおよその位置情報権限: " + if (coarse) "許可" else "未許可")
            appendLine("GPSプロバイダー: " + if (gps) "有効" else "無効")
            append("ネットワークプロバイダー: " + if (network) "有効" else "無効")
        }
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) refreshDiagnostics()
    }
}
