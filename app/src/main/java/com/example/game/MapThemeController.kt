package com.example.game

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Animated themes available for the World Level Map:
 * - [AutoBiome] automatically adapts to each chapter's natural biome.
 * - [Isometric3DIslands] is the flagship 3D animated theme with perspective floating islands,
 *   rotating 3D faceted crystals, and 3D extruded level pedestals.
 * - 6 enriched living biome themes + 4 bonus animated fantasy themes.
 */
enum class WorldMapTheme(
    val displayName: String,
    val shortLabel: String,
    val emoji: String,
    val is3DDepthEnabled: Boolean = false
) {
    AutoBiome("Auto (By Chapter)", "Auto", "🗺️", false),
    Isometric3DIslands("3D Floating Islands", "3D World", "🧊", true),
    EmeraldJungle("Emerald Jungle", "Jungle", "🌴", false),
    WinterAlpine("Winter Alpine", "Winter", "❄️", false),
    CandyMeadow("Candy Meadow", "Meadow", "🌸", false),
    GoldenDesert("Golden Desert", "Desert", "🏜️", false),
    CoralOcean("Coral Ocean", "Ocean", "🌊", false),
    VolcanoDragonfire("Volcano Dragonfire", "Volcano", "🌋", false),
    SakuraTwilight("Sakura Twilight", "Sakura", "🏮", false),
    CosmicGalaxy("Cosmic Galaxy", "Galaxy", "🌌", false),
    CrystalAurora("Crystal Aurora", "Aurora", "💎", false),
    CandyCarnival("Candy Carnival", "Carnival", "🎡", false)
}

/**
 * Persists and resolves the active World Map animated theme (including 3D Depth mode).
 */
object MapThemeController {
    private const val PREFS_NAME = "bonbon_map_theme_prefs"
    private const val KEY_SELECTED_THEME = "selected_world_map_theme"

    private var prefs: SharedPreferences? = null

    private val _selectedTheme = MutableStateFlow(WorldMapTheme.AutoBiome)
    val selectedTheme: StateFlow<WorldMapTheme> = _selectedTheme.asStateFlow()

    fun initialize(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        val savedName = sp.getString(KEY_SELECTED_THEME, null)
        val parsed = savedName?.let { name ->
            WorldMapTheme.entries.firstOrNull { it.name == name }
        } ?: WorldMapTheme.AutoBiome
        _selectedTheme.value = parsed
    }

    fun selectTheme(theme: WorldMapTheme) {
        _selectedTheme.value = theme
        prefs?.edit()?.putString(KEY_SELECTED_THEME, theme.name)?.apply()
    }

    /**
     * Resolves [selected] to a concrete renderable theme (never returns [WorldMapTheme.AutoBiome]).
     */
    fun resolveThemeForChapter(
        chapterNumber: Int,
        selected: WorldMapTheme = _selectedTheme.value
    ): WorldMapTheme {
        if (selected != WorldMapTheme.AutoBiome) return selected
        return when (LevelCatalog.getBiomeForChapter(chapterNumber)) {
            MapBiome.Jungle -> WorldMapTheme.EmeraldJungle
            MapBiome.Winter -> WorldMapTheme.WinterAlpine
            MapBiome.Meadow -> WorldMapTheme.CandyMeadow
            MapBiome.Desert -> WorldMapTheme.GoldenDesert
            MapBiome.Ocean -> WorldMapTheme.CoralOcean
            MapBiome.Volcano -> WorldMapTheme.VolcanoDragonfire
        }
    }

    /**
     * Maps any concrete animated theme to the closest [MapBiome] so roadside landmarks
     * harmonize naturally with the active sky and road theme.
     */
    fun resolveLandmarkBiome(
        theme: WorldMapTheme,
        chapterNumber: Int
    ): MapBiome {
        val resolved = resolveThemeForChapter(chapterNumber, theme)
        return when (resolved) {
            WorldMapTheme.AutoBiome -> LevelCatalog.getBiomeForChapter(chapterNumber)
            WorldMapTheme.Isometric3DIslands -> MapBiome.Ocean
            WorldMapTheme.EmeraldJungle -> MapBiome.Jungle
            WorldMapTheme.WinterAlpine -> MapBiome.Winter
            WorldMapTheme.CandyMeadow -> MapBiome.Meadow
            WorldMapTheme.GoldenDesert -> MapBiome.Desert
            WorldMapTheme.CoralOcean -> MapBiome.Ocean
            WorldMapTheme.VolcanoDragonfire -> MapBiome.Volcano
            WorldMapTheme.SakuraTwilight -> MapBiome.Meadow
            WorldMapTheme.CosmicGalaxy -> MapBiome.Volcano
            WorldMapTheme.CrystalAurora -> MapBiome.Winter
            WorldMapTheme.CandyCarnival -> MapBiome.Meadow
        }
    }

    internal fun resetForTesting(theme: WorldMapTheme = WorldMapTheme.AutoBiome) {
        prefs = null
        _selectedTheme.value = theme
    }
}
