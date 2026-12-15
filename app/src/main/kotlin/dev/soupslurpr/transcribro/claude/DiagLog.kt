package dev.soupslurpr.transcribro.claude

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log

/** Diagnostic logging that can be viewed and shared from the app itself (no adb needed). */
object DiagLog {
    const val TAG = "Diktat"

    fun i(msg: String) = Log.i(TAG, msg)
    fun w(msg: String) = Log.w(TAG, msg)
    fun e(msg: String, t: Throwable? = null) = Log.e(TAG, msg, t)

    /** Reads this app's own logcat output (apps may read their own logs without extra permissions). */
    fun readOwnLogcat(maxLines: Int = 400): String = try {
        val proc = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "time", "-t", maxLines.toString()))
        val out = proc.inputStream.bufferedReader().use { it.readText() }
        proc.waitFor()
        out.ifBlank { "(keine Log-Einträge gefunden)" }
    } catch (e: Exception) {
        "Logcat nicht lesbar: $e"
    }

    fun statusReport(context: Context): String = buildString {
        fun line(k: String, v: Any?) = appendLine("$k: $v")
        val pm = context.packageManager
        line("App", "${context.packageName} ${runCatching { pm.getPackageInfo(context.packageName, 0).versionName }.getOrNull()}")
        line("Gerät", "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        line("ABIs", Build.SUPPORTED_ABIS.joinToString())
        val mi = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        line("RAM", "${mi.availMem / 1_000_000} MB frei von ${mi.totalMem / 1_000_000} MB")
        line(
            "Mikrofon-Berechtigung",
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) "erteilt" else "FEHLT"
        )
        val model = runCatching {
            context.assets.openFd("models/whisper/model.bin").use { "${it.length / 1_000_000} MB" }
        }.getOrElse { e ->
            runCatching { context.assets.open("models/whisper/model.bin").use { "vorhanden (komprimiert)" } }
                .getOrElse { "FEHLT ($e)" }
        }
        line("Whisper-Modell", model)
        line("Standard-Tastatur", runCatching { Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) }.getOrNull())
        line("Spracherkennungsdienst", runCatching { Settings.Secure.getString(context.contentResolver, "voice_recognition_service") }.getOrNull())
        line("Sprache", ClaudeSettings.language(context))
        line("Fachbegriffe", ClaudeSettings.glossary(context).lines().count { it.isNotBlank() })
        line("Ersetzungen", ClaudeSettings.replacements(context).lines().count { it.contains("=>") })
        line("Claude-Glättung", if (ClaudeSettings.enabled(context)) "an" else "aus")
        line("API-Key gesetzt", if (ClaudeSettings.apiKey(context).isNotEmpty()) "ja" else "nein")
        line("Claude-Modell", ClaudeSettings.model(context))
    }
}
