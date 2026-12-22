package dev.soupslurpr.transcribro.claude

import android.content.Context

/** Simple SharedPreferences-backed settings for language, glossary, replacements and Claude. */
object ClaudeSettings {
    private const val FILE = "diktat_settings"

    fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun language(context: Context): String = prefs(context).getString("language", "de")!!.trim().ifEmpty { "de" }
    /** true: phone's built-in (online) recognizer; false: local Whisper model. */
    fun useSystemRecognizer(context: Context): Boolean = prefs(context).getBoolean("use_system_recognizer", true)
    fun enabled(context: Context): Boolean = prefs(context).getBoolean("claude_enabled", false)
    fun apiKey(context: Context): String = prefs(context).getString("api_key", "")!!.trim()
    fun model(context: Context): String = prefs(context).getString("model", "claude-haiku-5-5")!!.trim().ifEmpty { "claude-haiku-5-5" }
    fun glossary(context: Context): String = prefs(context).getString("glossary", "")!!
    fun replacements(context: Context): String = prefs(context).getString("replacements", "")!!

    fun set(context: Context, key: String, value: String) = prefs(context).edit().putString(key, value).apply()
    fun set(context: Context, key: String, value: Boolean) = prefs(context).edit().putBoolean(key, value).apply()

    /** Glossary as Whisper initial_prompt (shortened; Whisper only uses the last ~224 tokens). */
    fun whisperPrompt(context: Context): String {
        val terms = glossary(context).lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (terms.isEmpty()) return ""
        return ("Fachbegriffe: " + terms.joinToString(", ") + ".").takeLast(600)
    }
}
