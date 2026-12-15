package dev.soupslurpr.transcribro.ui.settings

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.soupslurpr.transcribro.claude.DiagLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DiagnosticsSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            report = withContext(Dispatchers.IO) {
                "=== Status ===\n" + DiagLog.statusReport(context) +
                        "\n=== Logs (neueste unten) ===\n" + DiagLog.readOwnLogcat()
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsCategory("Diagnose")
        Text(
            "Einmal diktieren, dann hier „Logs laden“ tippen.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            OutlinedButton(onClick = { load() }) { Text("Logs laden") }
            OutlinedButton(
                enabled = report != null,
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Transcribro Diktat Logs")
                        putExtra(Intent.EXTRA_TEXT, report!!.takeLast(90_000))
                    }
                    context.startActivity(Intent.createChooser(send, "Logs teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
            ) { Text("Teilen") }
        }
        report?.let {
            SelectionContainer {
                Text(
                    it.lines().takeLast(250).joinToString("\n"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
}
