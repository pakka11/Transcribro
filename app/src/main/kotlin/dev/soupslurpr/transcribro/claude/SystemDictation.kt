package dev.soupslurpr.transcribro.claude

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Dictation via the phone's built-in (usually Google, online) speech recognizer.
 * Shows live text while speaking, keeps listening across pauses until [stop] is called
 * (unless autoStop), then hands the whole raw text to [onFinished].
 * Must be used from the main thread.
 */
class SystemDictation(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onSpeaking: (Boolean) -> Unit,
    private val onLive: (String) -> Unit,
    private val onFinished: (String) -> Unit,
    private val onFailed: (String) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private val segments = mutableListOf<String>()
    private var active = false
    private var stopping = false
    private var autoStop = false
    private var emptyRounds = 0
    private var busyRetries = 0

    val isActive get() = active

    fun start(autoStop: Boolean) {
        segments.clear()
        this.autoStop = autoStop
        active = true
        stopping = false
        emptyRounds = 0
        busyRetries = 0
        listen()
    }

    fun stop() {
        if (!active) return
        stopping = true
        recognizer?.stopListening()
    }

    fun cancel() {
        active = false
        stopping = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
    }

    fun destroy() {
        cancel()
        recognizer?.destroy()
        recognizer = null
    }

    private fun text(partial: String? = null) =
        (segments + listOfNotNull(partial?.takeIf { it.isNotBlank() }))
            .joinToString(" ") { it.trim() }

    private fun finish() {
        if (!active) return
        active = false
        val result = text()
        DiagLog.i("Android-Erkennung fertig: \"$result\"")
        onFinished(result)
    }

    private fun listen() {
        val r = recognizer ?: create() ?: return
        DiagLog.i("Android-Erkennung: startListening (Segment ${segments.size + 1})")
        r.startListening(intent())
    }

    private fun create(): SpeechRecognizer? {
        val component = pickRecognizer(context)
        if (component == null) {
            active = false
            onFailed("Keine Android-Spracherkennung gefunden. Bitte die Google-App installieren.")
            return null
        }
        DiagLog.i("Android-Erkennung: nutze ${component.flattenToShortString()}")
        return SpeechRecognizer.createSpeechRecognizer(context, component).also {
            it.setRecognitionListener(listener)
            recognizer = it
        }
    }

    private fun intent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        val lang = ClaudeSettings.language(context).let {
            when {
                it.contains('-') -> it
                it == "de" -> "de-DE"
                it == "en" -> "en-US"
                else -> it
            }
        }
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val terms = ClaudeSettings.glossary(context).lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (terms.isNotEmpty()) putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(terms))
        }
    }

    private fun restartSoon() = handler.postDelayed({ if (active) listen() }, 150)

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (segments.isEmpty() && emptyRounds == 0) onReady()
        }

        override fun onBeginningOfSpeech() = onSpeaking(true)
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() = onSpeaking(false)
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (active) onLive(text(p))
        }

        override fun onResults(results: Bundle?) {
            val r = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            DiagLog.i("Android-Erkennung Segment: \"$r\"")
            if (!r.isNullOrBlank()) {
                segments.add(r)
                emptyRounds = 0
            } else {
                emptyRounds++
            }
            if (!active) return
            onLive(text())
            if (stopping || autoStop || emptyRounds >= 3) finish() else restartSoon()
        }

        override fun onError(error: Int) {
            DiagLog.w("Android-Erkennung Fehler $error")
            if (!active) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    emptyRounds++
                    if (stopping || autoStop || emptyRounds >= 3) finish() else restartSoon()
                }

                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    if (busyRetries++ < 5) handler.postDelayed({ if (active) listen() }, 400)
                    else fail(error)
                }

                else -> if (segments.isNotEmpty()) finish() else fail(error)
            }
        }
    }

    private fun fail(error: Int) {
        active = false
        onFailed(
            when (error) {
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Keine Internetverbindung"
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofon-Berechtigung fehlt"
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                    "Sprache wird von der Android-Erkennung nicht unterstützt"
                else -> "Spracherkennung fehlgeschlagen (Fehler $error)"
            }
        )
    }

    companion object {
        private const val GOOGLE_APP = "com.google.android.googlequicksearchbox"

        /** Prefers the Google app's recognizer, else the system default, never this app's own service. */
        fun pickRecognizer(context: Context): ComponentName? {
            val services = context.packageManager
                .queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
                .map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
                .filter { it.packageName != context.packageName }
            services.firstOrNull { it.packageName == GOOGLE_APP }?.let { return it }
            val default = runCatching {
                Settings.Secure.getString(context.contentResolver, "voice_recognition_service")
                    ?.let { ComponentName.unflattenFromString(it) }
            }.getOrNull()
            if (default != null && default.packageName != context.packageName) return default
            return services.firstOrNull()
        }
    }
}
