package com.exemple.lecteuraudio.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable

/** Action de la barre de sélection. */
class SelectionAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** Barre affichée en bas de l'écran quand des éléments sont sélectionnés (appui long). */
@Composable
fun SelectionBar(
    count: Int,
    total: Int,
    onToggleAll: () -> Unit,
    actions: List<SelectionAction>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier.fillMaxWidth().padding(8.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp, shadowElevation = 8.dp,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = count == total && total > 0, onCheckedChange = { onToggleAll() })
                Text("$count / $total sélectionné${if (count > 1) "s" else ""}", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Fermer la sélection") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                actions.forEach { a ->
                    TextButton(onClick = a.onClick) {
                        Icon(a.icon, null, Modifier.padding(end = 6.dp))
                        Text(a.label.uppercase(), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

fun <T> Set<T>.toggle(v: T): Set<T> = if (v in this) this - v else this + v
