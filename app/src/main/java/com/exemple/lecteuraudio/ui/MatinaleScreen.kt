package com.exemple.lecteuraudio.ui

import android.Manifest
import android.app.TimePickerDialog
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.exemple.lecteuraudio.matinale.MatinaleRules
import com.exemple.lecteuraudio.matinale.MatinaleService
import com.exemple.lecteuraudio.matinale.MatinaleSettings
import java.util.Locale
import kotlin.math.roundToInt

private fun hasBluetoothPermission(c: Context) =
    Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(c, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

private fun hasNotificationPermission(c: Context) =
    if (Build.VERSION.SDK_INT >= 33) ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    else NotificationManagerCompat.from(c).areNotificationsEnabled()

private fun ignoresBatteryOptimizations(c: Context) =
    (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)

/** Appareils Bluetooth jumelés (nom, adresse), ou liste vide si la permission manque. */
private fun bondedDevices(c: Context): List<Pair<String, String>> {
    if (!hasBluetoothPermission(c)) return emptyList()
    return runCatching {
        val adapter = (c.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        adapter?.bondedDevices.orEmpty().map { (it.name ?: it.address) to it.address }.sortedBy { it.first.lowercase() }
    }.getOrDefault(emptyList())
}

@Composable
fun MatinaleScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val cfg by MatinaleSettings.state.collectAsStateWithLifecycle()
    val status by MatinaleService.status.collectAsStateWithLifecycle()

    // Les permissions sont relues à chaque retour sur l'écran (après les réglages système)
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val btOk = remember(tick) { hasBluetoothPermission(ctx) }
    val notifOk = remember(tick) { hasNotificationPermission(ctx) }
    val batteryOk = remember(tick) { ignoresBatteryOptimizations(ctx) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    var pickDevice by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
            Text("MATINALE RFI", style = SectionTitle, color = MaterialTheme.colorScheme.secondary)
        }
        AccentLine()
        Spacer(Modifier.height(12.dp))

        // État en direct
        Text("ÉTAT", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(status.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                if (!MatinaleService.start(ctx, test = true)) android.widget.Toast.makeText(ctx, "Une matinale est déjà en cours.", android.widget.Toast.LENGTH_SHORT).show()
            }, enabled = !status.running) { Text("TESTER MAINTENANT (RFI → MUSIQUE)") }
            OutlinedButton(onClick = { MatinaleService.stop(ctx) }, enabled = status.running) { Text("ARRÊTER") }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()

        SwitchLine("Activer la matinale RFI automatique",
            "À la connexion Bluetooth de l'autoradio, dans la plage horaire choisie.", cfg.enabled) { v -> MatinaleSettings.update { it.copy(enabled = v) } }
        SwitchLine("Journal Afrique", "Le dernier journal parlé de RFI Afrique", cfg.playAfrica) { v -> MatinaleSettings.update { it.copy(playAfrica = v) } }
        SwitchLine("Journal Monde", "Puis le dernier journal parlé de RFI Monde", cfg.playWorld) { v -> MatinaleSettings.update { it.copy(playWorld = v) } }
        SwitchLine("Lancer la musique après le flash RFI",
            "Reprend la dernière file de Nissan Média dès la fin des journaux. Aucune vidéo n'est lancée.", cfg.playMusicAfter) { v -> MatinaleSettings.update { it.copy(playMusicAfter = v) } }

        // Autoradio
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("AUTORADIO BLUETOOTH", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(
            if (cfg.deviceAddress.isBlank() && cfg.deviceName.isBlank()) "Aucun appareil choisi : la matinale automatique ne se déclenchera pas."
            else "${cfg.deviceName.ifBlank { "Appareil" }}  (${cfg.deviceAddress})",
            modifier = Modifier.padding(vertical = 6.dp),
        )
        OutlinedButton(onClick = { if (btOk) pickDevice = true else permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT)) }) {
            Text(if (btOk) "CHOISIR PARMI LES APPAREILS JUMELÉS" else "AUTORISER LE BLUETOOTH POUR CHOISIR")
        }

        // Réglages
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("RÉGLAGES", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Plage horaire", Modifier.weight(1f))
            TextButton(onClick = { pickTime(ctx, cfg.startMinutes) { m -> MatinaleSettings.update { it.copy(startMinutes = m) } } }) { Text(MatinaleRules.formatMinutes(cfg.startMinutes)) }
            Text("–")
            TextButton(onClick = { pickTime(ctx, cfg.endMinutes) { m -> MatinaleSettings.update { it.copy(endMinutes = m) } } }) { Text(MatinaleRules.formatMinutes(cfg.endMinutes)) }
        }
        SliderLine("Délai après la connexion", "${cfg.delaySeconds} s", cfg.delaySeconds.toFloat(), 0f..20f, 19) { v -> MatinaleSettings.update { it.copy(delaySeconds = v.roundToInt()) } }
        SliderLine("Anti-répétition", "${cfg.repeatGuardMinutes} min", cfg.repeatGuardMinutes.toFloat(), 0f..720f, 71) { v -> MatinaleSettings.update { it.copy(repeatGuardMinutes = (v / 10f).roundToInt() * 10) } }
        SliderLine("Durée maximale par journal", if (cfg.maxJournalMinutes == 0) "en entier" else "${cfg.maxJournalMinutes} min", cfg.maxJournalMinutes.toFloat(), 0f..60f, 11) { v -> MatinaleSettings.update { it.copy(maxJournalMinutes = (v / 5f).roundToInt() * 5) } }

        // Permissions
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("PERMISSIONS ET BATTERIE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        PermissionLine("Bluetooth (BLUETOOTH_CONNECT)", btOk, "AUTORISER") { permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT)) }
        PermissionLine("Notifications (POST_NOTIFICATIONS)", notifOk, "AUTORISER") {
            if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            else ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        }
        PermissionLine("Exemption d'optimisation de batterie", batteryOk, "RÉGLER") {
            val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
            runCatching { ctx.startActivity(direct) }.onFailure {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }
        }
        Text(
            "Sans l'exemption de batterie, Android peut refuser de lancer la matinale quand l'application est fermée.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Historique
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("DERNIERS LANCEMENTS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(6.dp))
        if (cfg.history.isEmpty()) Text("Aucun lancement pour l'instant.", style = MaterialTheme.typography.bodySmall)
        else cfg.history.take(10).forEach { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
        Spacer(Modifier.height(24.dp))
    }

    if (pickDevice) {
        val devices = remember { bondedDevices(ctx) }
        AlertDialog(
            onDismissRequest = { pickDevice = false },
            title = { Text("Autoradio Bluetooth") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (devices.isEmpty()) Text("Aucun appareil jumelé. Jumelle d'abord l'autoradio dans les réglages Bluetooth d'Android.")
                    devices.forEach { (name, address) ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                MatinaleSettings.update { it.copy(deviceAddress = address, deviceName = name) }
                                pickDevice = false
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = cfg.deviceAddress.equals(address, ignoreCase = true), onClick = {
                                MatinaleSettings.update { it.copy(deviceAddress = address, deviceName = name) }
                                pickDevice = false
                            })
                            Column { Text(name); Text(address, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickDevice = false }) { Text("FERMER") } },
        )
    }
}

private fun pickTime(ctx: Context, current: Int, onPicked: (Int) -> Unit) {
    TimePickerDialog(ctx, { _, h, m -> onPicked(h * 60 + m) }, current / 60, current % 60, true).show()
}

@Composable
private fun SwitchLine(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderLine(title: String, value: String, current: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row { Text(title, Modifier.weight(1f)); Text(value, color = MaterialTheme.colorScheme.primary) }
        Slider(value = current.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range, steps = steps)
    }
}

@Composable
private fun PermissionLine(title: String, granted: Boolean, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(if (granted) "Accordée" else "Non accordée", style = MaterialTheme.typography.bodySmall,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }
        if (!granted) OutlinedButton(onClick = onClick) { Text(action) }
    }
}
