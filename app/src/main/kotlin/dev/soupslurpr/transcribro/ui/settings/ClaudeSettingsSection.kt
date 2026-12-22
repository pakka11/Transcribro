package dev.soupslurpr.transcribro.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.soupslurpr.transcribro.claude.ClaudeSettings

@Composable
private fun SettingsTextField(label: String, initial: String, singleLine: Boolean, onChange: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    OutlinedTextField(
        value = value,
        onValueChange = { value = it; onChange(it) },
        label = { Text(label) },
        singleLine = singleLine,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

@Composable
fun ClaudeSettingsSection() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(ClaudeSettings.enabled(context)) }
    var useSystem by remember { mutableStateOf(ClaudeSettings.useSystemRecognizer(context)) }

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsCategory("Diktat: Sprache, Wörterbuch, Claude")

        SettingsSwitchItem(
            name = "Android-Spracherkennung",
            description = if (useSystem) "Online, schnell, Live-Text (meist Google). Aus = lokales Whisper-Modell"
            else "Aus: lokales Whisper-Modell (offline, langsam)",
            checked = useSystem,
            onCheckedChange = {
                useSystem = it
                ClaudeSettings.set(context, "use_system_recognizer", it)
            }
        )
        SettingsTextField("Sprache (z. B. de, en)", ClaudeSettings.language(context), true) {
            ClaudeSettings.set(context, "language", it)
        }
        SettingsTextField("Fachbegriffe (ein Begriff pro Zeile)", ClaudeSettings.glossary(context), false) {
            ClaudeSettings.set(context, "glossary", it)
        }
        SettingsTextField("Ersetzungen (falsch => richtig, pro Zeile)", ClaudeSettings.replacements(context), false) {
            ClaudeSettings.set(context, "replacements", it)
        }

        SettingsSwitchItem(
            name = "Claude-Glättung",
            description = "Sendet den diktierten Text an die Claude API",
            checked = enabled,
            onCheckedChange = {
                enabled = it
                ClaudeSettings.set(context, "claude_enabled", it)
            }
        )
        SettingsTextField("Claude API-Key", ClaudeSettings.apiKey(context), true) {
            ClaudeSettings.set(context, "api_key", it)
        }
        SettingsTextField("Claude-Modell", ClaudeSettings.model(context), true) {
            ClaudeSettings.set(context, "model", it)
        }
    }
}
