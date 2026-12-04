package com.exemple.lecteuraudio.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

/**
 * Vitesse du véhicule en km/h d'après le GPS du système (LocationManager, aucune dépendance ajoutée).
 * La permission de localisation n'est demandée qu'une fois, tant que l'écran qui l'utilise est ouvert ;
 * rien n'est enregistré ni envoyé. Valeur nulle : pas de permission, pas de signal ou fix trop ancien.
 */
@SuppressLint("MissingPermission")
@Composable
fun rememberSpeedKmh(): State<Int?> {
    val context = LocalContext.current
    val speed = remember { mutableStateOf<Int?>(null) }
    val lastFix = remember { longArrayOf(0L) }
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("gps", Context.MODE_PRIVATE)
        if (!granted && !prefs.getBoolean("asked", false)) {
            prefs.edit().putBoolean("asked", true).apply()
            launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
    DisposableEffect(granted) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val listener = object : LocationListener {
            override fun onLocationChanged(l: Location) {
                lastFix[0] = System.currentTimeMillis()
                speed.value = if (l.hasSpeed()) Math.round(l.speed * 3.6f) else null
            }
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) { speed.value = null }
        }
        if (granted && lm != null) {
            try {
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
                }
            } catch (_: Exception) { }
        }
        onDispose { try { lm?.removeUpdates(listener) } catch (_: Exception) { } }
    }
    // Plus de fix depuis 5 s : on n'affiche plus de vitesse périmée
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            if (speed.value != null && System.currentTimeMillis() - lastFix[0] > 5000) speed.value = null
        }
    }
    return speed
}
