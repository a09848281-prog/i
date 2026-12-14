package jp.a09848281.voiceclone

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : Activity() {
    companion object {
        private const val REQUEST_RECORD_PERMISSION = 4101
        private const val REQUEST_IMPORT_AUDIO = 4102
        private const val REQUEST_EXPORT_AUDIO = 4103
    }

    private val repository by lazy { VoiceRepository(this) }
    private val secretStore by lazy { SecretStore(this) }
    private val cloudClient by lazy { CloudTtsClient() }
    private val recorder by lazy { PcmWavRecorder() }
    private val worker = Executors.newSingleThreadExecutor()

    private lateinit var root: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var voiceSpinner: Spinner
    private lateinit var promptInput: EditText
    private lateinit var speedText: TextView
    private lateinit var speedBar: SeekBar
    private lateinit var recordButton: Button
    private lateinit var playButton: Button
    private lateinit var exportButton: Button
    private lateinit var shareButton: Button
    private lateinit var generateButton: Button

    private var profiles: List<VoiceProfile> = emptyList()
    private var latestOutput: File? = null
    private var pendingExport: File? = null
    private var mediaPlayer: MediaPlayer? = null
    private var settingsUrl: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(246, 248, 252)
        window.navigationBarColor = Color.WHITE
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        settingsUrl = getSharedPreferences("app_settings", MODE_PRIVATE)
            .getString("space_url", "").orEmpty()
        buildScreen()
        refreshProfiles()
        updateOutputButtons()
        status("準備完了。最初にクラウド接続を設定してください。")
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(246, 248, 252))
            isFillViewport = true
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
        }
        scroll.addView(root)
        setContentView(scroll)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(18))
        }
        header.addView(text("🎙️ Voice Clone Studio", 25f, true, Color.rgb(26, 43, 69)))
        header.addView(text("声を保存して、文章をその声で読み上げます。", 14f, false, Color.rgb(94, 110, 132)))
        root.addView(header)

        val connectionCard = section("クラウドAI接続")
        connectionCard.addView(text(
            "無料枠のあるHugging Face SpaceでQwen3-TTS 1.7Bを実行します。",
            13f, false, Color.DKGRAY
        ))
        connectionCard.addView(actionButton("接続設定", Color.rgb(42, 120, 232)) {
            showSettingsDialog()
        })
        root.addView(connectionCard)

        val voiceCard = section("ボイスライブラリ")
        voiceSpinner = Spinner(this)
        voiceCard.addView(voiceSpinner, matchWrap())
        voiceCard.addView(text(
            "録音またはWAVファイルを登録できます。サンプルの内容を正確に文字起こししてください。",
            12f, false, Color.rgb(95, 108, 127)
        ))
        val voiceActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        recordButton = actionButton("● 録音開始", Color.rgb(25, 139, 111)) {
            toggleRecording()
        }
        val importButton = actionButton("WAVを読み込む", Color.rgb(76, 98, 129)) {
            importVoice()
        }
        voiceActions.addView(recordButton, linearWeightParams())
        voiceActions.addView(importButton, linearWeightParams())
        voiceCard.addView(voiceActions, matchWrap())
        voiceCard.addView(actionButton("▶ 選択した声のサンプルを試聴", Color.rgb(234, 242, 255), Color.rgb(42, 100, 180)) {
            previewSelectedVoice()
        })
        voiceCard.addView(actionButton("選択した声を削除", Color.rgb(234, 239, 246), Color.rgb(55, 70, 92)) {
            deleteSelectedVoice()
        })
        root.addView(voiceCard)

        val generateCard = section("文章を読み上げ")
        promptInput = EditText(this).apply {
            hint = "ここに読み上げたい文章を入力してください。"
            minLines = 4
            maxLines = 8
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            filters = arrayOf(InputFilter.LengthFilter(500))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(Color.WHITE, Color.rgb(219, 226, 236), 12)
        }
        generateCard.addView(promptInput, matchWrap())

        speedText = text("読み上げ速度：1.00x", 13f, true, Color.rgb(54, 70, 92))
        generateCard.addView(speedText)
        speedBar = SeekBar(this).apply {
            max = 40
            progress = 20
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    speedText.text = "読み上げ速度：%.2fx".format((80 + progress) / 100f)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        generateCard.addView(speedBar, matchWrap())
        generateButton = actionButton("✨ AI音声を生成", Color.rgb(42, 120, 232)) {
            generateSpeech()
        }
        generateCard.addView(generateButton)
        root.addView(generateCard)

        val outputCard = section("生成した音声")
        outputCard.addView(text(
            "生成したWAV音声は端末内に保存されます。必要なものだけ共有・書き出しできます。",
            12f, false, Color.rgb(95, 108, 127)
        ))
        val outputActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        playButton = actionButton("▶ 再生", Color.rgb(25, 139, 111)) { playLatest() }
        exportButton = actionButton("WAV保存", Color.rgb(76, 98, 129)) { exportLatest() }
        outputActions.addView(playButton, linearWeightParams())
        outputActions.addView(exportButton, linearWeightParams())
        outputCard.addView(outputActions, matchWrap())
        shareButton = actionButton("共有", Color.rgb(234, 239, 246), Color.rgb(55, 70, 92)) {
            shareLatest()
        }
        outputCard.addView(shareButton)
        root.addView(outputCard)

        val privacyCard = section("プライバシーと利用条件")
        privacyCard.addView(text(
            "・声のサンプルと生成音声は端末内に保存します。\n" +
                "・生成時だけ、選択した声サンプルと文章を設定済みSpaceへ送信します。\n" +
                "・クラウド側の一時ファイル削除設定に加え、Hugging Faceのプライバシー条件も確認してください。\n" +
                "・自分の声、または録音者から明確な許可を得た声だけを登録してください。",
            12f, false, Color.rgb(83, 98, 119)
        ))
        root.addView(privacyCard)

        statusText = text("準備中…", 13f, true, Color.rgb(45, 91, 154))
        statusText.setPadding(dp(4), dp(16), dp(4), dp(4))
        root.addView(statusText)
    }

    private fun section(title: String): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(16))
            background = rounded(Color.WHITE, Color.rgb(231, 236, 244), 18)
            elevation = dp(2).toFloat()
        }
        card.addView(text(title, 18f, true, Color.rgb(30, 48, 74)))
        card.addView(View(this), LinearLayout.LayoutParams(1, dp(8)))
        return card
    }

    private fun text(value: String, size: Float, bold: Boolean, color: Int): TextView =
        TextView(this).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(dp(3).toFloat(), 1f)
        }

    private fun actionButton(
        label: String,
        backgroundColor: Int,
        foregroundColor: Int = Color.WHITE,
        action: () -> Unit
    ): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(foregroundColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setPadding(dp(8), dp(9), dp(8), dp(9))
        background = rounded(backgroundColor, backgroundColor, 13)
        setOnClickListener { action() }
    }

    private fun rounded(fill: Int, stroke: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(1), stroke)
        }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(8) }

    private fun linearWeightParams() = LinearLayout.LayoutParams(
        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
    ).apply { marginEnd = dp(6) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun status(message: String) {
        if (::statusText.isInitialized) statusText.text = message
    }

    private fun refreshProfiles(selectedId: String? = null) {
        profiles = repository.all()
        val labels = if (profiles.isEmpty()) listOf("音声が未登録です") else profiles.map { it.name }
        voiceSpinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_item, labels
        ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        if (selectedId != null) {
            val index = profiles.indexOfFirst { it.id == selectedId }
            if (index >= 0) voiceSpinner.setSelection(index)
        }
    }

    private fun selectedProfile(): VoiceProfile? =
        profiles.getOrNull(voiceSpinner.selectedItemPosition)

    private fun toggleRecording() {
        if (recorder.isRecording()) {
            recorder.stop()
            recordButton.text = "録音停止中…"
            recordButton.isEnabled = false
            status("録音を終了しています…")
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_RECORD_PERMISSION)
            return
        }
        startRecordingNow()
    }

    private fun startRecordingNow() {
        val file = File(cacheDir, "voice_record_" + UUID.randomUUID() + ".wav")
        runCatching {
            recorder.start(file) { result ->
                runOnUiThread {
                    recordButton.isEnabled = true
                    recordButton.text = "● 録音開始"
                    result.onSuccess { saved -> showSaveVoiceDialog(saved) }
                        .onFailure { error -> status("録音エラー: " + (error.message ?: "不明なエラー")) }
                }
            }
            recordButton.text = "■ 録音停止"
            status("録音中（最大30秒）。静かな場所で普段の声で話してください。")
        }.onFailure {
            recordButton.text = "● 録音開始"
            recordButton.isEnabled = true
            status("録音を開始できません: " + (it.message ?: "エラー"))
        }
    }

    private fun importVoice() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/wav"
        }
        startActivityForResult(intent, REQUEST_IMPORT_AUDIO)
    }

    private fun showSaveVoiceDialog(audioFile: File) {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val nameInput = EditText(this).apply {
            hint = "声の名前（例：自分の声）"
            setSingleLine(true)
        }
        val transcriptInput = EditText(this).apply {
            hint = "録音した内容を正確に入力してください"
            minLines = 3
            maxLines = 5
            gravity = Gravity.TOP
        }
        val consent = CheckBox(this).apply {
            text = "録音者本人、または録音者から明確な使用許可を得ています。"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        form.addView(nameInput)
        form.addView(transcriptInput)
        form.addView(consent)

        val dialog = AlertDialog.Builder(this)
            .setTitle("ボイスを保存")
            .setView(form)
            .setNegativeButton("キャンセル") { _, _ -> audioFile.delete() }
            .setPositiveButton("保存", null)
            .create()

        dialog.setOnShowListener {
            val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            saveButton.isEnabled = false
            consent.setOnCheckedChangeListener { _, checked -> saveButton.isEnabled = checked }
            saveButton.setOnClickListener {
                val name = nameInput.text.toString().trim()
                val transcript = transcriptInput.text.toString().trim()
                if (name.isBlank() || transcript.isBlank()) {
                    Toast.makeText(this, "声の名前と録音内容を入力してください。", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                runCatching {
                    val profile = repository.add(name, transcript, audioFile)
                    audioFile.delete()
                    refreshProfiles(profile.id)
                    status("「" + profile.name + "」を端末内に保存しました。")
                    dialog.dismiss()
                }.onFailure {
                    Toast.makeText(this, it.message ?: "保存できませんでした。", Toast.LENGTH_LONG).show()
                }
            }
        }
        dialog.show()
    }

    private fun deleteSelectedVoice() {
        val profile = selectedProfile()
        if (profile == null) {
            status("削除するボイスがありません。")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("ボイスを削除")
            .setMessage("「" + profile.name + "」と端末内の音声サンプルを削除します。よろしいですか？")
            .setNegativeButton("キャンセル", null)
            .setPositiveButton("削除") { _, _ ->
                repository.delete(profile)
                refreshProfiles()
                status("「" + profile.name + "」を削除しました。")
            }
            .show()
    }

    private fun showSettingsDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val urlInput = EditText(this).apply {
            hint = "https://username-space.hf.space"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(settingsUrl)
        }
        val tokenInput = EditText(this).apply {
            hint = "Hugging Face の read トークン"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(secretStore.loadToken())
        }
        form.addView(text("Space URL またはSpaceページURL", 13f, true, Color.DKGRAY))
        form.addView(urlInput)
        form.addView(text(
            "非公開Spaceにはreadトークンが必要です。トークンはAndroid Keystoreで暗号化して保存します。",
            12f, false, Color.GRAY
        ))
        form.addView(tokenInput)

        AlertDialog.Builder(this)
            .setTitle("AI接続設定")
            .setView(form)
            .setNegativeButton("キャンセル", null)
            .setPositiveButton("保存") { _, _ ->
                runCatching {
                    settingsUrl = SpaceUrl.normalize(urlInput.text.toString())
                    getSharedPreferences("app_settings", MODE_PRIVATE)
                        .edit().putString("space_url", settingsUrl).apply()
                    secretStore.saveToken(tokenInput.text.toString())
                    status("接続先を保存しました: " + settingsUrl)
                }.onFailure {
                    status("設定エラー: " + (it.message ?: "URLを確認してください。"))
                }
            }
            .show()
    }

    private fun generateSpeech() {
        val profile = selectedProfile()
        if (profile == null) {
            status("先にボイスを録音または読み込んで保存してください。")
            return
        }
        val textToSpeak = promptInput.text.toString().trim()
        if (textToSpeak.isBlank()) {
            status("読み上げる文章を入力してください。")
            return
        }
        if (textToSpeak.length > 500) {
            status("文章は500文字以内にしてください。")
            return
        }
        if (settingsUrl.isBlank()) {
            showSettingsDialog()
            status("先にHugging Face Spaceの接続設定をしてください。")
            return
        }

        val speed = (80 + speedBar.progress) / 100f
        generateButton.isEnabled = false
        status("クラウドへ接続しています…")

        worker.execute {
            try {
                val outputDirectory = File(filesDir, "generated")
                val generated = cloudClient.synthesize(
                    settingsUrl,
                    secretStore.loadToken(),
                    repository.audioFile(profile),
                    profile.transcript,
                    textToSpeak,
                    speed,
                    outputDirectory
                ) { message ->
                    runOnUiThread { status(message) }
                }

                runOnUiThread {
                    latestOutput = generated
                    updateOutputButtons()
                    generateButton.isEnabled = true
                    status("生成完了！音声を端末内に保存しました。")
                }
            } catch (error: Throwable) {
                runOnUiThread {
                    generateButton.isEnabled = true
                    status("生成できませんでした: " + (error.message ?: "ネットワークまたはSpace設定を確認してください。"))
                }
            }
        }
    }

    private fun updateOutputButtons() {
        val enabled = latestOutput?.isFile == true
        if (::playButton.isInitialized) playButton.isEnabled = enabled
        if (::exportButton.isInitialized) exportButton.isEnabled = enabled
        if (::shareButton.isInitialized) shareButton.isEnabled = enabled
    }

    private fun previewSelectedVoice() {
        val profile = selectedProfile()
        if (profile == null) {
            status("試聴するボイスがありません。")
            return
        }
        val file = repository.audioFile(profile)
        if (!file.isFile) {
            status("保存したボイスの音声ファイルが見つかりません。")
            return
        }
        runCatching {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { player ->
                    player.start()
                    status("「" + profile.name + "」のサンプルを再生中…")
                }
                setOnCompletionListener { status("ボイスサンプルの再生が終了しました。") }
                setOnErrorListener { _, what, extra ->
                    status("サンプル再生エラー（" + what + " / " + extra + "）")
                    true
                }
                prepareAsync()
            }
        }.onFailure {
            status("サンプルを再生できません: " + (it.message ?: "エラー"))
        }
    }

    private fun playLatest() {
        val file = latestOutput?.takeIf { it.isFile } ?: return
        runCatching {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { player ->
                    player.start()
                    status("再生中…")
                }
                setOnCompletionListener { status("再生が終了しました。") }
                setOnErrorListener { _, what, extra ->
                    status("再生エラー（" + what + " / " + extra + "）")
                    true
                }
                prepareAsync()
            }
        }.onFailure {
            status("音声を再生できません: " + (it.message ?: "エラー"))
        }
    }

    private fun exportLatest() {
        val file = latestOutput?.takeIf { it.isFile } ?: return
        pendingExport = file
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/wav"
            putExtra(Intent.EXTRA_TITLE, file.name)
        }
        startActivityForResult(intent, REQUEST_EXPORT_AUDIO)
    }

    private fun shareLatest() {
        val file = latestOutput?.takeIf { it.isFile } ?: return
        runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/wav"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "生成した音声を共有"))
        }.onFailure {
            status("共有できません: " + (it.message ?: "エラー"))
        }
    }

    @Deprecated("Deprecated in Android API; retained for compatibility with minSdk 26")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_RECORD_PERMISSION) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                startRecordingNow()
            } else {
                status("マイク権限が許可されていません。録音する場合は権限を許可してください。")
            }
        }
    }

    @Deprecated("Deprecated API; retained for compatibility with minSdk 26")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        when (requestCode) {
            REQUEST_IMPORT_AUDIO -> {
                runCatching {
                    val imported = repository.importWave(uri)
                    showSaveVoiceDialog(imported)
                }.onFailure {
                    status("WAVを読み込めません: " + (it.message ?: "ファイルを確認してください。"))
                }
            }
            REQUEST_EXPORT_AUDIO -> {
                val source = pendingExport ?: return
                runCatching {
                    contentResolver.openOutputStream(uri)?.use { output ->
                        source.inputStream().use { input -> input.copyTo(output) }
                    } ?: throw IllegalStateException("保存先を開けません。")
                    status("WAVファイルを保存しました。")
                }.onFailure {
                    status("保存エラー: " + (it.message ?: "エラー"))
                }
                pendingExport = null
            }
        }
    }

    override fun onDestroy() {
        recorder.stop()
        mediaPlayer?.release()
        mediaPlayer = null
        worker.shutdownNow()
        super.onDestroy()
    }
}
