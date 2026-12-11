package com.exemple.lecteuraudio.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * Appui simple : [onClick] tout de suite (aucun délai). Deuxième appui dans les 400 ms : [onDouble].
 */
@Composable
fun rememberDoubleClick(onClick: () -> Unit, onDouble: () -> Unit): () -> Unit {
    val single = rememberUpdatedState(onClick)
    val double = rememberUpdatedState(onDouble)
    val last = remember { LongArray(1) }
    return {
        val now = SystemClock.uptimeMillis()
        if (now - last[0] < 400L) { last[0] = 0L; double.value() }
        else { last[0] = now; single.value() }
    }
}
