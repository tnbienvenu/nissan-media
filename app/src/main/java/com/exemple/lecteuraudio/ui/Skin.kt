package com.exemple.lecteuraudio.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Calendar

/**
 * Thèmes (skins) de l'application :
 * - VERRE : thème d'origine, sombre, verre liquide sur la pochette floutée ;
 * - FLAT : « Flat design », aplats clairs (jour) ou bleu nuit (nuit), sans effet de verre,
 *   d'après le pack de maquettes autoradio. Mode Jour, Nuit ou Auto (nuit de 19 h à 7 h).
 */
object SkinSettings {
    enum class Skin(val label: String) { BLUE_SILVER("Blue Silver Glass"), VINYL("Disque vinyle"), VERRE("Verre sombre"), FLAT("Flat design") }
    enum class Mode(val label: String) { JOUR("Jour"), NUIT("Nuit"), AUTO("Auto") }

    data class State(val skin: Skin = Skin.BLUE_SILVER, val mode: Mode = Mode.AUTO)

    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("theme", Context.MODE_PRIVATE)
        prefs = p
        _state.value = State(
            runCatching { Skin.valueOf(p.getString("skin2", Skin.BLUE_SILVER.name)!!) }.getOrDefault(Skin.BLUE_SILVER),
            runCatching { Mode.valueOf(p.getString("mode", Mode.AUTO.name)!!) }.getOrDefault(Mode.AUTO),
        )
    }

    fun update(f: (State) -> State) {
        val s = f(_state.value)
        _state.value = s
        prefs?.edit()?.putString("skin2", s.skin.name)?.putString("mode", s.mode.name)?.apply()
    }

    /** Nuit de 19 h à 7 h (mode Auto). */
    fun isNightHour(now: Calendar = Calendar.getInstance()): Boolean {
        val h = now.get(Calendar.HOUR_OF_DAY)
        return h >= 19 || h < 7
    }
}

/** Couleurs du thème actif, accessibles partout via [LocalSkin]. */
data class SkinColors(
    val flat: Boolean,
    val night: Boolean,
    val background: Color,
    val panel: Color,
    val panelBorder: Color,
    val text: Color,
    val textSoft: Color,
    val accent: Color,
    /** Blue Silver Glass : bleu pastel jour / bleu nuit, indépendant de la pochette (écran lecteur). */
    val bsg: Boolean = false,
    val bsgNight: Boolean = false,
    /** Skin « Disque vinyle » (noir, platine). */
    val vinyl: Boolean = false,
) {
    val flatDay get() = flat && !night
    val flatNight get() = flat && night
}

object FlatColors {
    // Jour (pack de maquettes)
    val DayBackground = Color(0xFFDCE9F7)
    val DayPanel = Color(0xFFF2F7FC)
    val DayBorder = Color(0xFFC9D8EA)
    val DayText = Color(0xFF1B2330)
    val DayTextSoft = Color(0xFF4A5566)
    val DayAccent = Color(0xFF1856A3)
    val DaySelected = Color(0xFFD3E3F8)
    // Nuit
    val NightBackground = Color(0xFF0B1424)
    val NightPanel = Color(0xFF17273E)
    val NightBorder = Color(0xFF2A3D5A)
    val NightText = Color(0xFFF0F4FA)
    val NightTextSoft = Color(0xFFAAB8CC)
    val NightAccent = Color(0xFF91BFFF)
    val NightSelected = Color(0xFF24426B)
}

val GlassSkin = SkinColors(
    flat = false, night = true,
    background = Palette.Fond, panel = Palette.Panneau, panelBorder = Color(0xFF2A3340),
    text = Palette.Blanc, textSoft = Palette.Gris, accent = Palette.Bleu,
)

val FlatDaySkin = SkinColors(
    flat = true, night = false,
    background = FlatColors.DayBackground, panel = FlatColors.DayPanel, panelBorder = FlatColors.DayBorder,
    text = FlatColors.DayText, textSoft = FlatColors.DayTextSoft, accent = FlatColors.DayAccent,
)

val FlatNightSkin = SkinColors(
    flat = true, night = true,
    background = FlatColors.NightBackground, panel = FlatColors.NightPanel, panelBorder = FlatColors.NightBorder,
    text = FlatColors.NightText, textSoft = FlatColors.NightTextSoft, accent = FlatColors.NightAccent,
)

// Blue Silver Glass : seul l'écran lecteur est redessiné pour l'instant ; les autres écrans gardent le thème sombre.
val BsgDaySkin = GlassSkin.copy(bsg = true, bsgNight = false)
val BsgNightSkin = GlassSkin.copy(bsg = true, bsgNight = true)

val VinylSkin = GlassSkin.copy(vinyl = true)

val LocalSkin = staticCompositionLocalOf { GlassSkin }

/** Thème effectif, recalculé chaque minute en mode Auto. */
@Composable
fun rememberSkin(): SkinColors {
    val s by SkinSettings.state.collectAsStateWithLifecycle()
    val nightHour by produceState(SkinSettings.isNightHour(), s.mode) {
        while (s.mode == SkinSettings.Mode.AUTO) {
            value = SkinSettings.isNightHour()
            delay(60_000)
        }
    }
    if (s.skin == SkinSettings.Skin.VERRE) return GlassSkin
    if (s.skin == SkinSettings.Skin.VINYL) return VinylSkin
    val night = when (s.mode) {
        SkinSettings.Mode.JOUR -> false
        SkinSettings.Mode.NUIT -> true
        SkinSettings.Mode.AUTO -> nightHour
    }
    if (s.skin == SkinSettings.Skin.BLUE_SILVER) return if (night) BsgNightSkin else BsgDaySkin
    return if (night) FlatNightSkin else FlatDaySkin
}
