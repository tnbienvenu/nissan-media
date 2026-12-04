package com.exemple.lecteuraudio.ui

import android.content.Context

/** Mémoire de l'interface : écran, section et onglet affichés à la fermeture, rétablis au démarrage. */
object UiPrefs {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("ui_state", Context.MODE_PRIVATE)
    fun get(c: Context, key: String): String? = p(c).getString(key, null)
    fun put(c: Context, key: String, value: String) { p(c).edit().putString(key, value).apply() }
}
