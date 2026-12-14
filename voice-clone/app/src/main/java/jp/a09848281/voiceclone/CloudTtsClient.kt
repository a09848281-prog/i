package jp.a09848281.voiceclone

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class CloudTtsClient {
    companion object {
        const val DEFAULT_SPACE_URL = "https://qwen-qwen3-tts.hf.space"
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.MINUTES)
        .callTimeout(7, TimeUnit.MINUTES)
        .build()

    fun synthesize(
        spaceUrl: String,
        token: String,
        referenceAudio: File,
        referenceText: String,
        targetText: String,
        outputDirectory: File,
        onProgress: (String) -> Unit
    ): File {
        require(referenceAudio.isFile && referenceAudio.length() > 44L) {
            "保存した声の音声ファイルを読み込めません。"
        }
        require(referenceText.isNotBlank()) { "声サンプルの文字起こしがありません。" }
        require(targetText.isNotBlank()) { "読み上げる文章を入力してください。" }
        require(targetText.length <= 500) { "文章は500文字以内にしてください。" }

        val base = SpaceUrl.normalize(spaceUrl)
        onProgress("声サンプルをHTTPSでクラウドへ送信中…")
        val uploadedPath = uploadReference(base, token, referenceAudio)
        onProgress("AI音声を生成中…")

        val fileData = JSONObject()
            .put("path", uploadedPath)
            .put("orig_name", referenceAudio.name)
            .put("mime_type", "audio/wav")
            .put("meta", JSONObject().put("_type", "gradio.FileData"))

        val input = JSONArray()
            .put(fileData)
            .put(referenceText)
            .put(targetText)
            .put("Japanese")
            .put(false)
            .put("1.7B")

        val request = Request.Builder()
            .url("$base/gradio_api/call/generate_voice_clone")
            .apply { addAuthHeader(token) }
            .post(
                JSONObject().put("data", input).toString()
                    .toRequestBody("application/json; charset=utf-8".toMediaType())
            )
            .build()

        val eventId = http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("生成リクエストに失敗しました（HTTP " + response.code + "）。" + body.take(700))
            }
            JSONObject(body).optString("event_id")
                .takeIf { it.isNotBlank() }
                ?: throw IOException("クラウドから生成IDが返されませんでした。")
        }

        onProgress("生成結果を待っています…")
        val resultJson = waitForResult(base, token, "generate_voice_clone", eventId)
        onProgress("生成音声をダウンロード中…")
        return downloadResult(base, token, resultJson, outputDirectory)
    }

    private fun uploadReference(base: String, token: String, file: File): String {
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("files", file.name, file.asRequestBody("audio/wav".toMediaType()))
            .build()
        val request = Request.Builder()
            .url("$base/gradio_api/upload")
            .apply { addAuthHeader(token) }
            .post(multipart)
            .build()

        return http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("音声アップロードに失敗しました（HTTP " + response.code + "）。" + body.take(500))
            }
            val parsed = JSONArray(body)
            val first = parsed.opt(0)
            val path = when (first) {
                is JSONObject -> first.optString("path")
                is String -> first
                else -> ""
            }
            path.takeIf { it.isNotBlank() }
                ?: throw IOException("アップロードした音声ファイルの場所を取得できませんでした。")
        }
    }

    private fun waitForResult(base: String, token: String, endpoint: String, eventId: String): String {
        val encodedId = URLEncoder.encode(eventId, StandardCharsets.UTF_8.name())
        val request = Request.Builder()
            .url("$base/gradio_api/call/$endpoint/$encodedId")
            .header("Accept", "text/event-stream")
            .apply { addAuthHeader(token) }
            .get()
            .build()

        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val body = response.body?.string().orEmpty()
                throw IOException("生成結果を取得できません（HTTP " + response.code + "）。" + body.take(500))
            }
            val source = response.body?.source()
                ?: throw IOException("生成結果が空でした。")
            var currentEvent = ""
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (line.startsWith("event:")) {
                    currentEvent = line.substringAfter(':').trim()
                } else if (line.startsWith("data:")) {
                    val data = line.substringAfter(':').trim()
                    if (currentEvent == "error") {
                        throw IOException("AI生成エラー: " + data.take(700))
                    }
                    if (currentEvent == "complete") return@use data
                }
            }
            throw IOException("AI生成が完了する前に接続が終了しました。Spaceが起動中か確認してください。")
        }
    }

    private fun downloadResult(
        base: String,
        token: String,
        resultJson: String,
        outputDirectory: File
    ): File {
        val results = runCatching { JSONArray(resultJson) }
            .getOrElse { throw IOException("生成結果の形式が正しくありません。", it) }
        val first = results.opt(0)
        val info = first as? JSONObject
        val resultUrl = info?.optString("url").orEmpty()
        val resultPath = when (first) {
            is String -> first
            is JSONObject -> info?.optString("path").orEmpty()
            else -> ""
        }

        val targetUrl = when {
            resultUrl.startsWith("/") -> base + resultUrl
            resultUrl.startsWith("https://") -> {
                val resultUri = URI(resultUrl)
                val baseUri = URI(base)
                require(resultUri.host.equals(baseUri.host, ignoreCase = true) &&
                    resultUri.scheme.equals("https", ignoreCase = true)) {
                    "生成ファイルのダウンロード先がSpaceのホストと一致しません。"
                }
                resultUrl
            }
            resultPath.isNotBlank() -> base + "/gradio_api/file=" + resultPath
            else -> throw IOException("生成された音声ファイルのURLがありません。")
        }

        val request = Request.Builder()
            .url(targetUrl)
            .apply { addAuthHeader(token) }
            .get()
            .build()

        outputDirectory.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val target = File(outputDirectory, "voice_$stamp.wav")
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("生成音声のダウンロードに失敗しました（HTTP " + response.code + "）。")
            }
            val body = response.body ?: throw IOException("生成音声のデータが空です。")
            body.byteStream().use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
        }

        if (target.length() < 44L || !isWaveFile(target)) {
            target.delete()
            throw IOException("受信したファイルが有効なWAV音声ではありません。")
        }
        return target
    }

    private fun isWaveFile(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val header = ByteArray(12)
            input.read(header) == 12 &&
                String(header, 0, 4, StandardCharsets.US_ASCII) == "RIFF" &&
                String(header, 8, 4, StandardCharsets.US_ASCII) == "WAVE"
        }
    }.getOrDefault(false)

    private fun Request.Builder.addAuthHeader(token: String): Request.Builder {
        if (token.isNotBlank()) header("Authorization", "Bearer " + token.trim())
        return this
    }
}
