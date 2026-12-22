package dev.soupslurpr.transcribro.recognitionservice.whisper

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.whispercpp.whisper.WhisperContext

class WhisperRepository(
    private val whisperLocalDataSource: WhisperLocalDataSource,
    private val languageProvider: () -> String = { "en" },
    private val promptProvider: () -> String = { "" },
) {

    private var whisperContext: MutableState<WhisperContext?> =
        mutableStateOf(null)

    private suspend fun loadWhisperContextIfNull() {
        if (whisperContext.value == null) {
            dev.soupslurpr.transcribro.claude.DiagLog.i("Lade Whisper-Modell ...")
            val t0 = System.currentTimeMillis()
            try {
                whisperContext.value = whisperLocalDataSource.getWhisperContext()
            } catch (e: Throwable) {
                dev.soupslurpr.transcribro.claude.DiagLog.e("Modell konnte nicht geladen werden", e)
                throw e
            }
            dev.soupslurpr.transcribro.claude.DiagLog.i("Modell geladen in ${System.currentTimeMillis() - t0} ms")
        }
    }

    suspend fun transcribeAudio(data: ShortArray): String {
        loadWhisperContextIfNull()
        // assume we only have one channel
        var buffer = FloatArray(data.size) { index ->
            (data[index] / 32767.0f).coerceIn(-1f..1f)
        }

        if (data.size < 32000) {
            val newBuffer = FloatArray(32000)

            for ((i, value) in buffer.withIndex()) {
                newBuffer[i] = value
            }

            newBuffer.fill(0f, data.size, newBuffer.size)

            buffer = newBuffer
        }

        dev.soupslurpr.transcribro.claude.DiagLog.i("Transkribiere ${data.size / 16} ms Audio, Sprache=${languageProvider()}")
        val tStart = System.currentTimeMillis()
        val transcript = whisperContext.value?.transcribeData(buffer, ((data.size / 16000f) * 1000f).toLong(), languageProvider(), promptProvider()) ?: ""
        dev.soupslurpr.transcribro.claude.DiagLog.i("Whisper-Segment nach ${System.currentTimeMillis() - tStart} ms: \"$transcript\"")
        return transcript.removeSuffix(" .") // remove hallucination
    }

    suspend fun release() {
        whisperContext.value?.release()
    }
}