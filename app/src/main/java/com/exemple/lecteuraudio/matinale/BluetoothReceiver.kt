package com.exemple.lecteuraudio.matinale

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.Calendar

/**
 * Reçoit la connexion Bluetooth (ACL) et lance la matinale RFI si toutes les conditions sont réunies :
 * option activée, autoradio choisi, plage horaire, anti-répétition et absence d'exécution en cours.
 */
class BluetoothReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        MatinaleSettings.init(context)
        val cfg = MatinaleSettings.state.value
        if (!cfg.enabled) return

        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val canReadName = Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val address = device?.address
        val name = if (canReadName) runCatching { device?.name }.getOrNull() else null
        if (!MatinaleRules.sameDevice(cfg.deviceAddress, cfg.deviceName, address, name)) return

        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        if (!MatinaleRules.inWindow(minuteOfDay, cfg.startMinutes, cfg.endMinutes)) {
            MatinaleSettings.addHistory("Connexion ignorée : hors de la plage ${MatinaleRules.formatMinutes(cfg.startMinutes)}–${MatinaleRules.formatMinutes(cfg.endMinutes)}")
            return
        }
        if (MatinaleRules.tooSoon(cfg.lastRunMs, now, cfg.repeatGuardMinutes)) {
            MatinaleSettings.addHistory("Connexion ignorée : déjà lancée il y a moins de ${cfg.repeatGuardMinutes} min")
            return
        }
        // Le délai configuré est appliqué par le service ; le verrou « busy » évite les doubles lancements
        MatinaleService.start(context.applicationContext, test = false)
    }
}
