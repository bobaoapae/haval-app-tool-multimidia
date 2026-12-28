package br.com.redesurftank.havalshisuku.broadcastReceivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import br.com.redesurftank.havalshisuku.services.BottomBarService

class BottomBarBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (Intent.ACTION_BOOT_COMPLETED == action || "android.intent.action.QUICKBOOT_POWERON" == action) {
            val prefs = br.com.redesurftank.App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
            val isEnabled = prefs.getBoolean(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.PERSISTENT_BOTTOM_BAR.key, false)

            if (!isEnabled) {
                Log.d("BottomBarBootReceiver", "Bottom bar is disabled, skipping")
                return
            }

            Log.d("BottomBarBootReceiver", "Boot completed, setting up bottom bar")

            // Inicia o serviço da barra. O overscan é aplicado por ele, só depois que a barra
            // está na tela.
            val serviceIntent = Intent(context, BottomBarService::class.java)
            try {
                if (android.provider.Settings.canDrawOverlays(context)) {
                    context.startService(serviceIntent)
                } else {
                    Log.e("BottomBarBootReceiver", "Overlay permission not granted, cannot start BottomBarService")
                }
            } catch (e: Exception) {
                Log.e("BottomBarBootReceiver", "Failed to start BottomBarService", e)
            }
        }
    }
}
