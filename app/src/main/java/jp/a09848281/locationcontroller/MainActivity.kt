package jp.a09848281.locationcontroller

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.location.*
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.text.DateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var info: TextView
    private lateinit var shizukuInfo: TextView
    private lateinit var routeInfo: TextView
    private lateinit var historyInfo: TextView
    private lateinit var map: WebView
    private lateinit var fields: List<EditText>
    private val handler = Handler(Looper.getMainLooper())
    private val lm by lazy { getSystemService(LOCATION_SERVICE) as LocationManager }
    private var mapReady = false
    private var running = false
    private var trackingRequested = false
    private var step = 0
    private var a = Pair(35.681236,139.767125)
    private var b = Pair(35.6895,139.6917)
    private var last: Location? = null
    private val listener = LocationListener { loc ->
        last = loc
        updateInfo()
        if (mapReady) map.evaluateJavascript("putMarker(" + loc.latitude + "," + loc.longitude + "," + loc.accuracy + ")",null)
    }
    private val shizukuListener = Shizuku.OnRequestPermissionResultListener { _, _ -> updateShizuku() }
    private var gnss: GnssStatus.Callback? = null
    private lateinit var mockController: MockLocationController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mockController = MockLocationController(this)
        val root = LinearLayout(this).apply { orientation=1; setPadding(18,18,18,24) }
        root.addView(label("Advanced Location Controller Pro",24f))
        root.addView(label("位置情報診断 / 地図 / ルート管理",14f))
        root.addView(section("地図（OpenStreetMap）"))
        map = WebView(this).apply {
            layoutParams=LinearLayout.LayoutParams(-1,340)
            settings.javaScriptEnabled=true
            webViewClient=object:WebViewClient(){
                override fun onPageFinished(view:WebView?,url:String?){
                    mapReady=true
                    last?.let { evaluateJavascript("putMarker(" + it.latitude + "," + it.longitude + "," + it.accuracy + ")",null) }
                    drawRoute()
                }
            }
            loadDataWithBaseURL("https://localhost/",mapPage(),"text/html","UTF-8",null)
        }
        root.addView(map)
        root.addView(button("現在地の取得を開始"){ startUpdates() })
        root.addView(button("位置情報の取得を停止"){ stopUpdates() })
        root.addView(button("現在地の座標をコピー"){ val l=last; if(l==null) toast("現在地がありません") else { val cb=getSystemService(CLIPBOARD_SERVICE) as ClipboardManager; cb.setPrimaryClip(ClipData.newPlainText("coordinates", String.format(Locale.US,"%.6f, %.6f",l.latitude,l.longitude))); toast("座標をコピーしました") } })
        root.addView(button("診断情報を共有"){ val send=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, info.text.toString()); startActivity(Intent.createChooser(send,"診断情報を共有")) })
        root.addView(button("地図を現在地へ移動"){
            val l=last
            if(l==null) toast("先に現在地を取得してください") else map.evaluateJavascript("centerAt(" + l.latitude + "," + l.longitude + ")",null)
        })
        root.addView(section("位置情報診断"))
        info=label("診断中…",14f); root.addView(info)
        root.addView(button("位置情報権限を許可"){ requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION),10) })
        root.addView(button("位置情報設定を開く"){ startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) })
        root.addView(button("模擬位置情報アプリの設定を開く"){ startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) })
        root.addView(button("診断を更新"){ updateInfo() })
        root.addView(section("Shizuku接続診断"))
        shizukuInfo=label("",14f); root.addView(shizukuInfo)
        root.addView(button("Shizuku権限を要求"){ askShizuku() })
        root.addView(button("Shizukuアプリを開く"){
            val i=packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            if(i==null) toast("Shizukuがインストールされていません") else startActivity(i)
        })
        root.addView(section("ルートプランナー（アプリ内専用）"))
        val s1=edit("開始緯度","35.681236"); val s2=edit("開始経度","139.767125")
        val e1=edit("終了緯度","35.689500"); val e2=edit("終了経度","139.691700")
        fields=listOf(s1,s2,e1,e2)
        root.addView(label("開始地点",13f)); root.addView(s1); root.addView(s2)
        root.addView(label("終了地点",13f)); root.addView(e1); root.addView(e2)
        root.addView(button("仮の現在地アプリ設定を開く"){ startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) })
        root.addView(button("模擬位置情報を開始（開始地点）"){
            if(readRoute()) runCatching { mockController.start(a.first,a.second); toast("Android標準の模擬位置情報を開始しました") }.onFailure { toast("開始できません。開発者向けオプションでこのアプリを選択してください: "+(it.message ?: "権限エラー")) }
        })
        root.addView(button("ルートを模擬位置情報として再生"){
            if(readRoute()) runCatching { if(!mockController.isRunning) mockController.start(a.first,a.second); startPreview() }.onFailure { toast("模擬位置情報を開始できません。設定を確認してください: "+(it.message ?: "権限エラー")) }
        })
        root.addView(button("模擬位置情報を停止"){ mockController.stop(); toast("模擬位置情報を停止しました") })
        routeInfo=label("停止中",14f); root.addView(routeInfo)
        root.addView(button("地図にルートを表示"){ readRoute() })
        root.addView(button("ルートプレビュー開始"){ startPreview() })
        root.addView(button("停止"){ stopPreview() })
        root.addView(button("ルートを端末に保存"){ saveRoute() })
        root.addView(button("ルートをGPXとして共有"){ shareGpx() })
        root.addView(section("保存済みルート"))
        historyInfo=label("",13f); root.addView(historyInfo)
        root.addView(button("履歴を更新"){ refreshHistory() })
        root.addView(button("履歴をすべて削除"){ getSharedPreferences("routes",0).edit().clear().apply(); refreshHistory() })
        root.addView(section("安全性・データ"))
        root.addView(label("地図表示にはインターネット通信が必要です。保存ルートはアプリ専用領域に保存されます。ルートプレビューは本アプリ内だけで座標を計算します。Androidや他アプリの位置情報を書き換えず、第三者アプリの偽装検知・アクセス制御・サーバー検証を回避しません。Shizukuは接続・権限状態の確認にのみ使用します。位置情報更新は画面が終了すると停止します。",13f))
        setContentView(ScrollView(this).apply { addView(root); isFillViewport=true })
        Shizuku.addRequestPermissionResultListener(shizukuListener)
        updateInfo(); updateShizuku(); refreshHistory()
    }

    private fun mapPage() = """
    <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
    <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">
    <style>html,body,#m{height:100%;margin:0}</style><script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script></head>
    <body><div id="m"></div><script>
    const m=L.map('m').setView([35.681236,139.767125],13);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'© OpenStreetMap'}).addTo(m);
    let marker=null,line=null;
    function putMarker(a,b,acc){if(marker)m.removeLayer(marker);marker=L.marker([a,b]).addTo(m).bindPopup('現在地 / 精度 '+Math.round(acc)+'m');}
    function centerAt(a,b){m.setView([a,b],16);}
    function putRoute(a,b,c,d){if(line)m.removeLayer(line);line=L.polyline([[a,b],[c,d]],{color:'#1565c0',weight:5}).addTo(m);m.fitBounds(line.getBounds(),{padding:[18,18]});}
    </script></body></html>
    """.trimIndent()

    private fun label(s:String,size:Float)=TextView(this).apply{text=s;textSize=size;setPadding(0,7,0,7)}
    private fun section(s:String)=TextView(this).apply{text=s;textSize=18f;setPadding(0,18,0,7)}
    private fun button(s:String,fn:()->Unit)=Button(this).apply{text=s;isAllCaps=false;setOnClickListener{fn()};layoutParams=LinearLayout.LayoutParams(-1,-2)}
    private fun edit(h:String,v:String)=EditText(this).apply{hint=h;setText(v);setSingleLine(true);inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED}
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    private fun permitted()=checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED

    private fun startUpdates(){
        if(!permitted()){requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION),10);return}
        trackingRequested = true
        runCatching { lm.removeUpdates(listener) }
        try{
            var requested = false
            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                if (runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)) {
                    runCatching { lm.requestLocationUpdates(provider, 2000L, 2f, listener, Looper.getMainLooper()); requested = true }
                    runCatching { lm.getLastKnownLocation(provider) }.getOrNull()?.let { cached ->
                        if (last == null || cached.time > last!!.time) listener.onLocationChanged(cached)
                    }
                }
            }
            if (!requested) toast("利用できる測位プロバイダーがありません")
            toast("位置情報の取得を開始しました")
        }catch(_:SecurityException){toast("位置情報権限がありません")}
    }
    private fun stopUpdates(){
        trackingRequested = false
        runCatching { lm.removeUpdates(listener) }
        gnss?.let { runCatching { lm.unregisterGnssStatusCallback(it) } }
        gnss = null
        updateInfo()
        toast("位置情報の取得を停止しました")
    }
    private fun updateInfo(){
        if(!::info.isInitialized)return
        val fine=checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
        val coarse=checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
        val gps=runCatching{lm.isProviderEnabled(LocationManager.GPS_PROVIDER)}.getOrDefault(false)
        val net=runCatching{lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)}.getOrDefault(false)
        val l=last ?: if(permitted()) listOf(LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER,LocationManager.PASSIVE_PROVIDER).mapNotNull{runCatching{lm.getLastKnownLocation(it)}.getOrNull()}.maxByOrNull{it.time} else null
        info.text=buildString{
            appendLine("端末: "+android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL)
            appendLine("Android: "+android.os.Build.VERSION.RELEASE+" / API "+android.os.Build.VERSION.SDK_INT)
            appendLine("精密位置: "+fine+" / 概略位置: "+coarse)
            appendLine("GPS: "+gps+" / Network: "+net)
            appendLine("継続取得: "+if(trackingRequested) "有効" else "停止")
            if(l!=null){
                appendLine("座標: "+String.format(Locale.US,"%.6f, %.6f",l.latitude,l.longitude))
                appendLine("精度: "+l.accuracy+" m / Provider: "+(l.provider ?: "不明"))
                if (l.hasAltitude()) appendLine("高度: "+String.format(Locale.US,"%.1f m",l.altitude))
                if (l.hasSpeed()) appendLine("速度: "+String.format(Locale.US,"%.2f m/s",l.speed))
                if (l.hasBearing()) appendLine("方位: "+String.format(Locale.US,"%.1f°",l.bearing))
                appendLine("時刻: "+DateFormat.getDateTimeInstance().format(Date(l.time)))
                if(android.os.Build.VERSION.SDK_INT>=18) append("Mock provider: "+l.isFromMockProvider)
            }else append("位置情報: 未取得")
        }
        updateGnss()
    }
    private fun updateGnss(){
        if(!permitted())return
        try{
            gnss?.let{lm.unregisterGnssStatusCallback(it)}
            val cb=object: GnssStatus.Callback(){
                override fun onSatelliteStatusChanged(s:GnssStatus){
                    var n=0;for(i in 0 until s.satelliteCount)if(s.usedInFix(i))n++
                    info.text=info.text.toString().substringBefore("\nGNSS:")+"\nGNSS: "+s.satelliteCount+" 基 / 使用中 "+n+" 基"
                }
            }
            gnss=cb;lm.registerGnssStatusCallback(cb,handler)
        }catch(_:Exception){}
    }
    private fun updateShizuku(){
        if(!::shizukuInfo.isInitialized)return
        val active=runCatching{Shizuku.pingBinder()}.getOrDefault(false)
        val grant=active&&runCatching{Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED}.getOrDefault(false)
        shizukuInfo.text=if(!active)"未接続" else if(grant)"接続済み・権限許可済み" else "接続済み・権限未許可"
    }
    private fun askShizuku(){
        if(!runCatching{Shizuku.pingBinder()}.getOrDefault(false)){toast("先にShizukuサービスを開始してください");return}
        if(runCatching{Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED}.getOrDefault(false))toast("権限は許可済みです")
        else runCatching{Shizuku.requestPermission(200)}.onFailure{toast("権限要求に失敗しました")}
    }
    private fun readRoute():Boolean{
        val v=fields.map{it.text.toString().toDoubleOrNull()}
        if(v.any{it==null}){toast("緯度・経度を入力してください");return false}
        val x=v.map{it!!}
        if (!RouteMath.validCoordinate(x[0], x[1]) || !RouteMath.validCoordinate(x[2], x[3])) { toast("座標の範囲が不正です"); return false }
        a=Pair(x[0],x[1]);b=Pair(x[2],x[3]);drawRoute()
        routeInfo.text="直線距離: "+String.format(Locale.US,"%.2f km",RouteMath.distanceKm(a.first,a.second,b.first,b.second))
        return true
    }
    private fun drawRoute(){if(mapReady)map.evaluateJavascript("putRoute("+a.first+","+a.second+","+b.first+","+b.second+")",null)}
    private fun startPreview(){if(!readRoute())return;step=0;running=true;handler.removeCallbacks(tick);handler.post(tick)}
    private val tick=object:Runnable{
        override fun run(){
            if(!running)return
            val point=RouteMath.interpolate(a.first,a.second,b.first,b.second,step/60.0)
            val lat=point.first;val lon=point.second
            if(mockController.isRunning) runCatching { mockController.publish(lat,lon,5f) }.onFailure { toast("模擬位置情報の更新に失敗: "+(it.message ?: "エラー")); running=false }
            routeInfo.text=(if(mockController.isRunning) "Android模擬位置 " else "アプリ内プレビュー ")+step+"/60\n"+String.format(Locale.US,"%.6f, %.6f",lat,lon)
            if(step>=60){running=false;routeInfo.text=routeInfo.text.toString()+"\n完了"}else{step++;handler.postDelayed(this,1000)}
        }
    }
    private fun stopPreview(){running=false;handler.removeCallbacks(tick);if(::routeInfo.isInitialized)routeInfo.text="停止中"}
    private fun saveRoute(){
        if(!readRoute())return
        val p=getSharedPreferences("routes",0);val arr=runCatching{JSONArray(p.getString("items","[]"))}.getOrDefault(JSONArray())
        arr.put(JSONObject().put("a1",a.first).put("a2",a.second).put("b1",b.first).put("b2",b.second).put("time",System.currentTimeMillis()))
        p.edit().putString("items",arr.toString()).apply();refreshHistory();toast("端末内に保存しました")
    }

    private fun shareGpx() {
        if (!readRoute()) return
        val gpx = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
            "<gpx version=\"1.1\" creator=\"Advanced Location Controller Pro\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n" +
            "  <rte><name>Local route plan</name>\n" +
            "    <rtept lat=\"" + a.first + "\" lon=\"" + a.second + "\"><name>Start</name></rtept>\n" +
            "    <rtept lat=\"" + b.first + "\" lon=\"" + b.second + "\"><name>End</name></rtept>\n" +
            "  </rte>\n</gpx>"
        val send = Intent(Intent.ACTION_SEND).setType("application/gpx+xml").putExtra(Intent.EXTRA_TEXT, gpx)
        startActivity(Intent.createChooser(send, "GPXルートを共有"))
    }
    private fun refreshHistory(){
        if(!::historyInfo.isInitialized)return
        val arr=runCatching{JSONArray(getSharedPreferences("routes",0).getString("items","[]"))}.getOrDefault(JSONArray())
        historyInfo.text=if(arr.length()==0)"保存されたルートはありません" else buildString{
            for(i in arr.length()-1 downTo 0){val o=arr.optJSONObject(i)?:continue
                appendLine(String.format(Locale.US,"%d. %.5f, %.5f → %.5f, %.5f",arr.length()-i,o.optDouble("a1"),o.optDouble("a2"),o.optDouble("b1"),o.optDouble("b2")))
                appendLine("   距離: "+String.format(Locale.US,"%.2f km",RouteMath.distanceKm(o.optDouble("a1"),o.optDouble("a2"),o.optDouble("b1"),o.optDouble("b2"))))
                appendLine("   "+DateFormat.getDateTimeInstance().format(Date(o.optLong("time"))))
            }
        }
    }
    override fun onRequestPermissionsResult(r:Int,p:Array<out String>,g:IntArray){super.onRequestPermissionsResult(r,p,g);if(r==10){updateInfo();if(permitted())startUpdates()}}
    override fun onResume(){
        super.onResume()
        if(::map.isInitialized)map.onResume()
        updateInfo()
        updateShizuku()
        if(trackingRequested) startUpdates()
    }
    override fun onPause(){
        runCatching { lm.removeUpdates(listener) }
        gnss?.let { runCatching { lm.unregisterGnssStatusCallback(it) } }
        gnss = null
        if(::map.isInitialized)map.onPause()
        super.onPause()
    }
    override fun onDestroy(){
        stopPreview();runCatching{mockController.stop()};runCatching{lm.removeUpdates(listener)};gnss?.let{runCatching{lm.unregisterGnssStatusCallback(it)}}
        Shizuku.removeRequestPermissionResultListener(shizukuListener);if(::map.isInitialized)map.destroy();super.onDestroy()
    }
}
