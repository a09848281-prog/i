package jp.a09848281.voiceclone

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class VoiceProfile(
    val id: String,
    val name: String,
    val fileName: String,
    val transcript: String,
    val createdAt: Long
)

class VoiceRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("voice_profiles", Context.MODE_PRIVATE)
    private val voiceDirectory = File(appContext.filesDir, "voices").apply { mkdirs() }

    fun all(): List<VoiceProfile> {
        val source = prefs.getString("profiles", "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(source)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val profile = VoiceProfile(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        fileName = item.optString("fileName"),
                        transcript = item.optString("transcript"),
                        createdAt = item.optLong("createdAt")
                    )
                    if (profile.id.isNotBlank() &&
                        profile.name.isNotBlank() &&
                        profile.transcript.isNotBlank() &&
                        audioFile(profile).isFile
                    ) add(profile)
                }
            }.sortedByDescending { it.createdAt }
        }.getOrDefault(emptyList())
    }

    fun add(name: String, transcript: String, sourceFile: File): VoiceProfile {
        require(name.isNotBlank()) { "声の名前を入力してください。" }
        require(transcript.isNotBlank()) { "録音した内容の文字起こしを入力してください。" }
        require(sourceFile.isFile && sourceFile.length() > 44L) { "音声ファイルが見つからないか、空です。" }
        require(isWaveFile(sourceFile)) { "参照音声はWAV形式を使用してください。" }

        val profile = VoiceProfile(
            id = UUID.randomUUID().toString(),
            name = name.trim().take(50),
            fileName = UUID.randomUUID().toString() + ".wav",
            transcript = transcript.trim().take(500),
            createdAt = System.currentTimeMillis()
        )
        sourceFile.copyTo(audioFile(profile), overwrite = true)
        save(all() + profile)
        return profile
    }

    fun audioFile(profile: VoiceProfile): File = File(voiceDirectory, profile.fileName)

    fun delete(profile: VoiceProfile) {
        runCatching { audioFile(profile).delete() }
        save(all().filterNot { it.id == profile.id })
    }

    fun importWave(uri: Uri): File {
        val target = File(appContext.cacheDir, "voice_import_" + UUID.randomUUID() + ".wav")
        val input = appContext.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("選択した音声ファイルを開けません。")
        input.use { source ->
            target.outputStream().use { output ->
                val buffer = ByteArray(32 * 1024)
                var total = 0L
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 30L * 1024L * 1024L) { "音声ファイルは30MB以下にしてください。" }
                    output.write(buffer, 0, count)
                }
            }
        }
        require(target.length() > 44L && isWaveFile(target)) {
            target.delete()
            "有効なWAVファイルを選択してください。"
        }
        return target
    }

    private fun isWaveFile(file: File): Boolean {
        if (!file.isFile || file.length() < 44L) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(12)
                input.read(header) == 12 &&
                    String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                    String(header, 8, 4, Charsets.US_ASCII) == "WAVE"
            }
        }.getOrDefault(false)
    }

    private fun save(profiles: List<VoiceProfile>) {
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(
                JSONObject()
                    .put("id", profile.id)
                    .put("name", profile.name)
                    .put("fileName", profile.fileName)
                    .put("transcript", profile.transcript)
                    .put("createdAt", profile.createdAt)
            )
        }
        prefs.edit().putString("profiles", array.toString()).apply()
    }
}
