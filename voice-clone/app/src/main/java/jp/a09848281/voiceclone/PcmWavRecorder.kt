package jp.a09848281.voiceclone

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.concurrent.thread

class PcmWavRecorder {
    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val MAX_RECORDING_MS = 45_000L
    }

    @Volatile private var recording = false
    @Volatile private var currentRecorder: AudioRecord? = null
    @Volatile private var worker: Thread? = null

    fun isRecording(): Boolean = recording

    fun start(target: File, onFinished: (Result<File>) -> Unit) {
        check(!recording) { "すでに録音中です。" }
        val minimum = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        require(minimum > 0) { "この端末では録音を開始できません。" }
        val bufferSize = maxOf(minimum * 2, 8192)
        val recorder = AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.MIC)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .build()

        require(recorder.state == AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            "マイクを初期化できませんでした。"
        }

        target.parentFile?.mkdirs()
        currentRecorder = recorder
        recording = true

        worker = thread(name = "VoicePcmRecorder") {
            var byteCount = 0L
            try {
                recorder.startRecording()
                FileOutputStream(target).use { output ->
                    output.write(ByteArray(44))
                    val buffer = ByteArray(bufferSize)
                    val startedAt = System.currentTimeMillis()
                    while (recording && System.currentTimeMillis() - startedAt < MAX_RECORDING_MS) {
                        val count = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                        if (count > 0) {
                            output.write(buffer, 0, count)
                            byteCount += count
                        } else if (count < 0) {
                            if (recording) {
                                throw IllegalStateException("マイクから音声を読み取れませんでした（" + count + "）。")
                            }
                            // AudioRecord.stop() may unblock a blocking read with a negative result.
                            // Treat that as a normal stop, then finalize the WAV header below.
                            break
                        }
                    }
                    output.flush()
                }
                writeWaveHeader(target, byteCount, SAMPLE_RATE)
                if (byteCount < SAMPLE_RATE * 2L * 3L) {
                    throw IllegalStateException("録音が短すぎます。3秒以上録音してください。")
                }
                onFinished(Result.success(target))
            } catch (error: Throwable) {
                runCatching { target.delete() }
                onFinished(Result.failure(error))
            } finally {
                recording = false
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                currentRecorder = null
                worker = null
            }
        }
    }

    fun stop() {
        recording = false
        runCatching { currentRecorder?.stop() }
    }

    private fun writeWaveHeader(file: File, dataLength: Long, sampleRate: Int) {
        val byteRate = sampleRate * 2
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.writeBytes("RIFF")
            writeLittleEndianInt(raf, (dataLength + 36).toInt())
            raf.writeBytes("WAVE")
            raf.writeBytes("fmt ")
            writeLittleEndianInt(raf, 16)
            writeLittleEndianShort(raf, 1)
            writeLittleEndianShort(raf, 1)
            writeLittleEndianInt(raf, sampleRate)
            writeLittleEndianInt(raf, byteRate)
            writeLittleEndianShort(raf, 2)
            writeLittleEndianShort(raf, 16)
            raf.writeBytes("data")
            writeLittleEndianInt(raf, dataLength.toInt())
        }
    }

    private fun writeLittleEndianInt(file: RandomAccessFile, value: Int) {
        file.write(value and 0xff)
        file.write((value shr 8) and 0xff)
        file.write((value shr 16) and 0xff)
        file.write((value shr 24) and 0xff)
    }

    private fun writeLittleEndianShort(file: RandomAccessFile, value: Int) {
        file.write(value and 0xff)
        file.write((value shr 8) and 0xff)
    }
}
