package br.com.redesurftank.havalshisuku.ui.screens

import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import br.com.redesurftank.havalshisuku.services.KeyWarningAlert

@Composable
internal fun KeyWarningTestButton() {
    val context = LocalContext.current
    TextButton(onClick = {
        KeyWarningAlert.preview(context)?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }) { Text("Testar") }
}
