package com.stremio.lite.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import com.stremio.lite.CrashLog

/** After a crash, offers the error text to copy. Nothing is sent anywhere. */
@Composable
fun CrashReportDialog() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var report by rememberSaveable { mutableStateOf(CrashLog.take(context)) }

    report?.let { text ->
        AlertDialog(
            onDismissRequest = { report = null },
            title = { Text("האפליקציה נסגרה בפעם הקודמת") },
            text = {
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(text))
                    report = null
                }) { Text("העתק שגיאה") }
            },
            dismissButton = { TextButton(onClick = { report = null }) { Text("סגור") } }
        )
    }
}
