package com.exemple.lecteuraudio.ui

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.exemple.lecteuraudio.data.CoverStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Effet « verre liquide » inspiré d'iOS 27 : panneaux translucides posés sur un fond flou
 * tiré de la pochette en cours, bord éclairé en haut, liseré sombre en bas.
 * Le curseur Transparence va de « Ultra clair » (0) à « Teinté » (1), comme dans iOS 27.
 */
object GlassSettings {
    data class State(val enabled: Boolean = true, val tint: Float = 0.35f)

    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("affichage", Context.MODE_PRIVATE)
        prefs = p
        _state.value = State(p.getBoolean("verre", true), p.getFloat("teinte", 0.35f))
    }

    fun update(f: (State) -> State) {
        val s = f(_state.value)
        _state.value = s
        prefs?.edit()?.putBoolean("verre", s.enabled)?.putFloat("teinte", s.tint)?.apply()
    }
}

/** Fond d'écran : pochette en cours très floue et assombrie (dégradé bleu Nissan sans pochette). */
@Composable
fun GlassBackdrop(uri: Uri?, modifier: Modifier = Modifier) {
    val skin = LocalSkin.current
    if (skin.flat) {
        // Flat design : simple aplat, sans pochette floutée
        Box(modifier.fillMaxSize().background(skin.background))
        return
    }
    val glass by GlassSettings.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coverVersion by CoverStore.version.collectAsStateWithLifecycle()
    // Petite image agrandie : flou naturel, même sans RenderEffect (Android < 12, AI Box)
    val art by produceState<ImageBitmap?>(null, uri, coverVersion, glass.enabled) {
        value = if (glass.enabled) loadArtwork(context, uri, 48) else null
    }
    Box(modifier.fillMaxSize().background(Palette.Fond)) {
        // Lueurs bleues de base (visibles à travers le verre même sans pochette)
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(
                    listOf(Palette.BleuSombre.copy(alpha = 0.9f), Color.Transparent),
                    center = androidx.compose.ui.geometry.Offset(0f, 0f), radius = 1400f,
                )
            )
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(
                    listOf(Color.Transparent, Color.Transparent, Palette.Bleu.copy(alpha = 0.30f)),
                    start = androidx.compose.ui.geometry.Offset.Zero, end = androidx.compose.ui.geometry.Offset.Infinite,
                )
            )
        )
        Crossfade(art, animationSpec = tween(800), label = "fond") { bmp ->
            if (bmp != null) {
                Image(
                    bmp, null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                        .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(40.dp) else Modifier),
                )
            }
        }
        // Voile : plus le réglage est « teinté », plus le fond est sombre et calme
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (glass.enabled) 0.18f + 0.45f * glass.tint else 0f)))
    }
}

/**
 * Panneau de verre : remplissage translucide (blanc léger + teinte bleu nuit selon le réglage),
 * reflet clair sur le bord haut, liseré plus sombre en bas.
 */
fun Modifier.glass(shape: Shape = RoundedCornerShape(20.dp), strong: Boolean = false): Modifier = composed {
    LocalSkin.current.let { sk -> if (sk.flat) return@composed this.flatPanel(shape, sk) }
    val s by GlassSettings.state.collectAsStateWithLifecycle()
    if (!s.enabled) {
        return@composed this.clip(shape).background(Palette.Panneau).border(1.dp, Color(0xFF2A3340), shape)
    }
    val t = s.tint
    val tintAlpha = (0.18f + 0.70f * t + if (strong) 0.12f else 0f).coerceAtMost(0.95f)
    this
        .clip(shape)
        .background(lerp(Palette.Panneau, Palette.BleuSombre, 0.25f).copy(alpha = tintAlpha))
        .background(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.16f - 0.08f * t), Color.White.copy(alpha = 0.04f))
            )
        )
        .border(
            1.dp,
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.55f),
                0.35f to Color.White.copy(alpha = 0.12f),
                0.75f to Color.White.copy(alpha = 0.04f),
                1f to Color.Black.copy(alpha = 0.45f),
            ),
            shape,
        )
}

/** Raccourci : panneau de verre rond (boutons). */
fun Modifier.glassCircle(): Modifier = glass(androidx.compose.foundation.shape.CircleShape)

/**
 * Verre clair (givré blanc) pour poser du texte foncé, comme la file d'attente de Samsung Music
 * vue à travers le verre d'iOS 27. Plus le réglage est « teinté », plus il est opaque.
 */
fun Modifier.frostedGlass(shape: Shape = RoundedCornerShape(24.dp)): Modifier = composed {
    LocalSkin.current.let { sk -> if (sk.flat) return@composed this.flatPanel(shape, sk) }
    val s by GlassSettings.state.collectAsStateWithLifecycle()
    val a = if (s.enabled) 0.50f + 0.40f * s.tint else 0.95f
    this
        .clip(shape)
        .background(Color.White.copy(alpha = a))
        .border(
            1.dp,
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.95f),
                0.5f to Color.White.copy(alpha = 0.35f),
                1f to Color.Black.copy(alpha = 0.18f),
            ),
            shape,
        )
}

/** Verre incolore : laisse passer la couleur de la pochette, seulement éclairci et bordé de lumière. */
fun Modifier.clearGlass(shape: Shape = RoundedCornerShape(28.dp)): Modifier = composed {
    LocalSkin.current.let { sk -> if (sk.flat) return@composed this.flatPanel(shape, sk) }
    val s by GlassSettings.state.collectAsStateWithLifecycle()
    val a = if (s.enabled) 0.10f + 0.12f * s.tint else 0.18f
    this
        .clip(shape)
        .background(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = a + 0.06f), Color.White.copy(alpha = a)))
        )
        .border(
            1.dp,
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.6f),
                0.4f to Color.White.copy(alpha = 0.15f),
                1f to Color.Black.copy(alpha = 0.25f),
            ),
            shape,
        )
}

/** Panneau « Flat design » : aplat uni, liseré fin, sans reflet ni transparence. */
fun Modifier.flatPanel(shape: Shape, skin: SkinColors): Modifier =
    this.clip(shape).background(skin.panel).border(1.dp, skin.panelBorder, shape)
