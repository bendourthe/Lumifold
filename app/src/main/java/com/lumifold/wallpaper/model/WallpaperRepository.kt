package com.lumifold.wallpaper.model

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.lumifold.wallpaper.R

object WallpaperRepository {

    const val PREFS_NAME = "lumifold_prefs"
    const val KEY_ACTIVE_WALLPAPER_ID = "pref_active_wallpaper_id"
    const val KEY_OPENING_EFFECT = "pref_opening_effect"
    const val KEY_EFFECT_INTENSITY = "pref_effect_intensity"
    const val KEY_DYNAMIC_MOTION_ENABLED = "pref_dynamic_motion_enabled"
    const val KEY_FOLD_EFFECT_ENABLED = "pref_fold_effect_enabled"
    const val KEY_SYMMETRIC_INNER = "pref_symmetric_inner"
    const val KEY_FULL_SWIPE = "pref_full_swipe"
    const val KEY_OVER_APPS_SETUP_SEEN = "pref_over_apps_setup_seen"
    const val KEY_PAUSE_ON_SAVER = "pref_pause_motion_on_saver"
    const val KEY_MEASURED_OPEN_SWITCH = "pref_measured_open_switch"
    const val KEY_MEASURED_CLOSE_SWITCH = "pref_measured_close_switch"
    const val KEY_INNER_W = "pref_inner_natural_w"
    const val KEY_INNER_H = "pref_inner_natural_h"
    const val KEY_COVER_W = "pref_cover_natural_w"
    const val KEY_COVER_H = "pref_cover_natural_h"
    const val KEY_PRIVACY_ENABLED = "pref_privacy_enabled"
    const val KEY_PRIVACY_MODE = "pref_privacy_mode"
    const val KEY_PRIVACY_SCOPE = "pref_privacy_scope"
    const val KEY_PRIVACY_SENSITIVITY = "pref_privacy_sensitivity"
    const val KEY_PRIVACY_SENSITIVITY_LEVEL = "pref_privacy_sensitivity_level"
    const val KEY_PRIVACY_HIDE_DELAY_MS = "pref_privacy_hide_delay_ms"
    const val KEY_PRIVACY_HIDE_ON_ONLOOKER = "pref_privacy_hide_on_onlooker"
    const val KEY_PRIVACY_CAL_YAW_INNER = "pref_privacy_cal_yaw_inner"
    const val KEY_PRIVACY_CAL_PITCH_INNER = "pref_privacy_cal_pitch_inner"
    const val KEY_PRIVACY_CAL_YAW_COVER = "pref_privacy_cal_yaw_cover"
    const val KEY_PRIVACY_CAL_PITCH_COVER = "pref_privacy_cal_pitch_cover"
    const val KEY_PRIVACY_FIRST_USE_SEEN = "pref_privacy_first_use_seen"

    const val DEFAULT_WALLPAPER_ID = "duo_ribbons"
    const val DEFAULT_INTENSITY = 1.0f
    const val MIN_INTENSITY = 0.25f
    const val MAX_INTENSITY = 1.5f

    /** Rendering strength per unit of the slider, so 100% draws what 150% drew before v0.5.1. */
    const val STRENGTH_SCALE = 1.5f

    // Pixel 9 Pro Fold natural sizes, used until the wallpaper has seen both displays.
    const val DEFAULT_INNER_W = 2076
    const val DEFAULT_INNER_H = 2152
    const val DEFAULT_COVER_W = 1080
    const val DEFAULT_COVER_H = 2424

    private fun gen(
        id: String,
        title: String,
        category: WallpaperCategory,
        scene: Scene,
        palette: Palette,
        description: String
    ) = WallpaperItem(id, title, category, WallpaperSource.Generative(scene, palette), description)

    private fun photo(
        id: String,
        title: String,
        category: WallpaperCategory,
        resId: Int,
        description: String,
        motion: MotionStyle = MotionStyle.LIQUID,
        focusX: Float = 0.5f,
        focusY: Float = 0.5f,
        depthResId: Int = 0,
        fit: Boolean = false,
        place: ScreenPlace? = null
    ) = WallpaperItem(id, title, category, WallpaperSource.Photo(resId, motion, focusX, focusY, depthResId = depthResId, fit = fit, place = place), description)

    private fun video(
        id: String,
        title: String,
        category: WallpaperCategory,
        url: String,
        posterResId: Int,
        previewResId: Int,
        sizeMb: Float,
        description: String,
        focusX: Float = 0.5f,
        focusY: Float = 0.5f,
        framing: VideoFraming? = null
    ) = WallpaperItem(
        id, title, category,
        WallpaperSource.Video(url, posterResId, sizeMb, focusX, focusY, framing, previewResId),
        description
    )

    // Full-disk SDO frames: the disk spans about 84% of the frame. Open, the Sun is centered;
    // folded, its left limb sits on the right of the cover with eruptions and space to the left.
    private val SUN_FRAMING = VideoFraming(innerHeight = 1.55f, coverHeight = 2.4f, coverCenterX = 1.45f)

    /** Full-resolution Sun clips, re-encoded from the NASA originals. See docs/reference/photo-credits.md. */
    // Re-encoded, seamless loops hosted as assets of the media-v1 GitHub release.
    private const val MEDIA = "https://github.com/bendourthe/lumifold/releases/download/media-v1"

    private fun nebula(id: String, title: String, gasResId: Int, starsResId: Int, thumbResId: Int, depthResId: Int, description: String) =
        WallpaperItem(
            id, title, WallpaperCategory.SPACE,
            WallpaperSource.Photo(gasResId, MotionStyle.NEBULA, thumbResId = thumbResId, starsResId = starsResId, depthResId = depthResId),
            description
        )

    private fun globe(id: String, title: String, mapResId: Int, thumbResId: Int, globe: Globe, description: String) =
        WallpaperItem(
            id, title, WallpaperCategory.SPACE,
            WallpaperSource.Photo(mapResId, MotionStyle.GLOBE, globe = globe, thumbResId = thumbResId),
            description
        )

    val wallpapers: List<WallpaperItem> = listOf(
        // Abstract
        gen(
            "duo_ribbons", "Duo Ribbons", WallpaperCategory.ABSTRACT, Scene.RIBBONS,
            Palette(0x0B1230, 0xFF6A3D, 0xE83F5B, 0x8B5CF6, 0x3B82F6),
            "Silk ribbons of coral, crimson, violet and blue drifting across the crease."
        ),
        gen(
            "ember_silk", "Ember Silk", WallpaperCategory.ABSTRACT, Scene.RIBBONS,
            Palette(0x140A08, 0xFFB347, 0xFF5E3A, 0xC2185B, 0xFFD9A0),
            "Warm amber and rose ribbons on a near-black ground."
        ),
        gen(
            "glacier_silk", "Glacier Silk", WallpaperCategory.ABSTRACT, Scene.RIBBONS,
            Palette(0x06121C, 0x7DD3FC, 0x38BDF8, 0xA5B4FC, 0xE0F2FE),
            "Cold blue ribbons that move like light under ice."
        ),
        gen(
            "jade_silk", "Jade Silk", WallpaperCategory.ABSTRACT, Scene.RIBBONS,
            Palette(0x04130F, 0x34D399, 0x10B981, 0x2DD4BF, 0xD1FAE5),
            "Emerald and teal ribbons folding over deep green."
        ),
        gen(
            "iris_flow", "Iris Flow", WallpaperCategory.ABSTRACT, Scene.IRIS,
            Palette(0x120B2E, 0x6D28D9, 0xEC4899, 0xF59E0B, 0x22D3EE),
            "Slowly folding bands of iridescent color."
        ),
        gen(
            "opal", "Opal", WallpaperCategory.ABSTRACT, Scene.IRIS,
            Palette(0x1A1530, 0x93C5FD, 0xF9A8D4, 0xFDE68A, 0xA7F3D0),
            "Pastel opal light shifting through blue, pink and gold."
        ),
        gen(
            "mercury", "Mercury", WallpaperCategory.ABSTRACT, Scene.IRIS,
            Palette(0x0A0C10, 0x3A4150, 0x9AA4B5, 0xE6EAF0, 0x5B6575),
            "Liquid metal in graphite and silver."
        ),
        gen(
            "city_bokeh", "City Bokeh", WallpaperCategory.ABSTRACT, Scene.BOKEH,
            Palette(0x07080C, 0xFFB347, 0xFF6B6B, 0x7DD3FC, 0xFDE68A),
            "Out-of-focus night lights floating in the dark."
        ),
        gen(
            "rain_bokeh", "Rain Bokeh", WallpaperCategory.ABSTRACT, Scene.BOKEH,
            Palette(0x070B14, 0x93C5FD, 0x38BDF8, 0xC4B5FD, 0xE0F2FE),
            "Soft blue lights drifting like rain on glass."
        ),
        gen(
            "dusk_iris", "Dusk Iris", WallpaperCategory.ABSTRACT, Scene.IRIS,
            Palette(0x1A1028, 0xF472B6, 0xFB7185, 0xFBBF24, 0x818CF8),
            "Slow bands of dusk color folding over each other."
        ),
        photo(
            "ink_in_water", "Ink in Water", WallpaperCategory.ABSTRACT, R.drawable.wp_ink_in_water,
            "Deep blue ink unfurling through clear water."
        ),
        photo(
            "ember_smoke", "Ember Smoke", WallpaperCategory.ABSTRACT, R.drawable.wp_ember_smoke,
            "A ribbon of orange and gold smoke on black."
        ),
        photo(
            "spectrum_smoke", "Spectrum Smoke", WallpaperCategory.ABSTRACT, R.drawable.wp_spectrum_smoke,
            "Smoke curling through every color of the spectrum."
        ),
        photo(
            "violet_smoke", "Violet Smoke", WallpaperCategory.ABSTRACT, R.drawable.wp_violet_smoke,
            "Blue and violet smoke drifting in the dark."
        ),
        photo(
            "holiday_bokeh", "Holiday Bokeh", WallpaperCategory.ABSTRACT, R.drawable.wp_holiday_bokeh,
            "Soft discs of red, green and gold holiday lights."
        ),
        photo(
            "night_bokeh", "Night Bokeh", WallpaperCategory.ABSTRACT, R.drawable.wp_night_bokeh,
            "Blurred city lights glowing at the bottom of the frame."
        ),
        photo(
            "light_trails", "Light Trails", WallpaperCategory.ABSTRACT, R.drawable.wp_light_trails,
            "Long-exposure traffic light streaks at dusk."
        ),
        photo(
            "frozen_bubble", "Frozen Bubble", WallpaperCategory.ABSTRACT, R.drawable.wp_frozen_bubble,
            "A soap bubble freezing into ice crystals.", MotionStyle.NONE
        ),
        // Gradients
        gen(
            "sorbet", "Sorbet", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0xFFB4A2, 0xFF6F91, 0xFFC75F, 0xC34A86, 0xF9F871),
            "Peach, rose and lemon blending in slow motion."
        ),
        gen(
            "lagoon", "Lagoon", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0x03243B, 0x00B4D8, 0x0077B6, 0x90E0EF, 0x48CAE4),
            "Deep water blues with a bright shallow edge."
        ),
        gen(
            "dusk", "Dusk", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0x1B1035, 0xF97316, 0x7C3AED, 0xDB2777, 0x0EA5E9),
            "Violet night pushing into an orange horizon."
        ),
        gen(
            "moss", "Moss", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0x0F1F17, 0x3F6B4E, 0xA3B18A, 0x588157, 0xDAD7CD),
            "Muted greens and sage."
        ),
        gen(
            "peach_fuzz", "Peach Fuzz", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0xFFE5D9, 0xFFBE98, 0xF4978E, 0xFFD7BA, 0xF8AD9D),
            "Warm peach and apricot, soft as felt."
        ),
        gen(
            "northern", "Northern", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0x061A2B, 0x10B981, 0x0EA5E9, 0x6366F1, 0x064E3B),
            "Aurora greens sliding into night blue."
        ),
        gen(
            "citrus", "Citrus", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0xFFF3B0, 0xFFB703, 0xFB8500, 0xFFD166, 0xA7C957),
            "Lemon, tangerine and lime."
        ),
        gen(
            "orchid", "Orchid", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0x2A0A3D, 0xC026D3, 0xF0ABFC, 0x7E22CE, 0xFB7185),
            "Magenta and lilac petals of color."
        ),
        gen(
            "midnight", "Midnight", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0x020617, 0x1E3A8A, 0x312E81, 0x0F172A, 0x3B82F6),
            "Deep navy with a faint electric glow."
        ),
        gen(
            "coral_reef", "Coral Reef", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0x00303D, 0xFF7F50, 0x2EC4B6, 0xFFBF69, 0xCBF3F0),
            "Coral and turquoise from a shallow reef."
        ),
        gen(
            "mint", "Mint", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0xE8FFF4, 0xA7F3D0, 0x6EE7B7, 0xD1FAE5, 0x99F6E4),
            "Cool pale mint, almost white."
        ),
        gen(
            "sunset_strip", "Sunset Strip", WallpaperCategory.GRADIENTS, Scene.MESH,
            Palette(0x2D0B3A, 0xFF4D6D, 0xFF9E00, 0x9D4EDD, 0xFFD60A),
            "Neon pink, orange and purple of a city sunset."
        ),
        // Landscapes. Live 4K clips first, then photographs. Each display holds the landmark.
        video(
            "halfdome_sunset", "Half Dome Sunset", WallpaperCategory.LANDSCAPES,
            "$MEDIA/halfdome_sunset.webm",
            R.drawable.wpv_halfdome_sunset, R.raw.wpl_halfdome_sunset, 9.5f,
            "Alpenglow moving across Half Dome. 4K time-lapse, Yosemite.",
            focusX = 0.46f, focusY = 0.42f
        ),
        video(
            "prismatic_spring", "Grand Prismatic", WallpaperCategory.LANDSCAPES,
            "$MEDIA/prismatic_spring.webm",
            R.drawable.wpv_prismatic_spring, R.raw.wpl_prismatic_spring, 36.3f,
            "Steam drifting off the Grand Prismatic Spring, Yellowstone. 4K.",
            focusX = 0.48f, focusY = 0.50f
        ),
        video(
            "canary_spring", "Canary Spring", WallpaperCategory.LANDSCAPES,
            "$MEDIA/canary_spring.webm",
            R.drawable.wpv_canary_spring, R.raw.wpl_canary_spring, 58.7f,
            "The travertine terraces of Canary Spring at Mammoth Hot Springs, Yellowstone. 4K.",
            focusX = 0.55f, focusY = 0.55f
        ),
        video(
            "aurora_alaska", "Alaskan Aurora", WallpaperCategory.LANDSCAPES,
            "$MEDIA/aurora_alaska.webm",
            R.drawable.wpv_aurora_alaska, R.raw.wpl_aurora_alaska, 28.1f,
            "Green aurora curtains rippling over the Alaskan night. NASA.", focusX = 0.35f
        ),
        video(
            "excelsior_geyser", "Excelsior Geyser", WallpaperCategory.LANDSCAPES,
            "$MEDIA/excelsior_geyser.webm",
            R.drawable.wpv_excelsior_geyser, R.raw.wpl_excelsior_geyser, 44.6f,
            "Steam rolling off the turquoise Excelsior Geyser crater, Yellowstone."
        ),
        video(
            "shenandoah_sunset", "Shenandoah Sunset", WallpaperCategory.LANDSCAPES,
            "$MEDIA/shenandoah_sunset.webm",
            R.drawable.wpv_shenandoah_sunset, R.raw.wpl_shenandoah_sunset, 12.6f,
            "The sun setting over the Blue Ridge from Naked Creek Overlook, Shenandoah."
        ),
        video(
            "rhine_falls", "Rhine Falls", WallpaperCategory.LANDSCAPES,
            "$MEDIA/rhine_falls.webm",
            R.drawable.wpv_rhine_falls, R.raw.wpl_rhine_falls, 63.1f,
            "The Rhine pouring over Europe's largest waterfall, Switzerland."
        ),
        video(
            "grand_canyon_clouds", "Grand Canyon Clouds", WallpaperCategory.LANDSCAPES,
            "$MEDIA/grand_canyon_clouds.webm",
            R.drawable.wpv_grand_canyon_clouds, R.raw.wpl_grand_canyon_clouds, 7.5f,
            "Clouds drifting over the Grand Canyon. National Park Service."
        ),
        video(
            "longs_peak_cloud", "Longs Peak Cloud", WallpaperCategory.LANDSCAPES,
            "$MEDIA/longs_peak_cloud.webm",
            R.drawable.wpv_longs_peak_cloud, R.raw.wpl_longs_peak_cloud, 5.4f,
            "A lenticular cloud hovering over Longs Peak, Rocky Mountain National Park.", focusX = 0.32f
        ),
        video(
            "dettifoss", "Dettifoss", WallpaperCategory.LANDSCAPES,
            "$MEDIA/dettifoss.webm",
            R.drawable.wpv_dettifoss, R.raw.wpl_dettifoss, 12.8f,
            "Dettifoss thundering through its canyon in northern Iceland."
        ),
        video(
            "godafoss", "Godafoss", WallpaperCategory.LANDSCAPES,
            "$MEDIA/godafoss.webm",
            R.drawable.wpv_godafoss, R.raw.wpl_godafoss, 6.8f,
            "The horseshoe curtain of Godafoss in northern Iceland."
        ),
        video(
            "niagara_rainbow", "Niagara Falls", WallpaperCategory.LANDSCAPES,
            "$MEDIA/niagara_rainbow.webm",
            R.drawable.wpv_niagara_rainbow, R.raw.wpl_niagara_rainbow, 13.1f,
            "A rainbow over the Horseshoe Falls at Niagara."
        ),
        video(
            "iguazu_falls", "Iguazu Falls", WallpaperCategory.LANDSCAPES,
            "$MEDIA/iguazu_falls.webm",
            R.drawable.wpv_iguazu_falls, R.raw.wpl_iguazu_falls, 17.9f,
            "The Devil's Throat at Iguazu Falls in full flood."
        ),
        video(
            "victoria_falls", "Victoria Falls", WallpaperCategory.LANDSCAPES,
            "$MEDIA/victoria_falls.webm",
            R.drawable.wpv_victoria_falls, R.raw.wpl_victoria_falls, 7.1f,
            "Victoria Falls pouring into its gorge."
        ),
        video(
            "seljalandsfoss", "Seljalandsfoss", WallpaperCategory.LANDSCAPES,
            "$MEDIA/seljalandsfoss.webm",
            R.drawable.wpv_seljalandsfoss, R.raw.wpl_seljalandsfoss, 23.7f,
            "Seljalandsfoss in a soft long-exposure timelapse, Iceland."
        ),
        video(
            "gullfoss", "Gullfoss", WallpaperCategory.LANDSCAPES,
            "$MEDIA/gullfoss.webm",
            R.drawable.wpv_gullfoss, R.raw.wpl_gullfoss, 8.5f,
            "The two-step drop of Gullfoss, Iceland."
        ),
        photo(
            "yosemite_falls", "Yosemite Falls", WallpaperCategory.LANDSCAPES, R.drawable.wp_yosemite_falls,
            "Yosemite Falls pouring down the valley wall, Yosemite National Park.",
            MotionStyle.DEPTH, focusX = 0.58f, focusY = 0.42f, depthResId = R.drawable.wpd_yosemite_falls
        ),
        photo(
            "grand_canyon", "Grand Canyon", WallpaperCategory.LANDSCAPES, R.drawable.wp_grand_canyon,
            "The South Rim of the Grand Canyon at sunset, the lit cliffs held in frame.",
            MotionStyle.DEPTH, focusX = 0.70f, focusY = 0.48f, depthResId = R.drawable.wpd_grand_canyon
        ),
        photo(
            "grand_teton", "Grand Teton", WallpaperCategory.LANDSCAPES, R.drawable.wp_grand_teton,
            "The Teton peaks across a lake in autumn, Grand Teton National Park.",
            MotionStyle.DEPTH, focusX = 0.78f, focusY = 0.48f, depthResId = R.drawable.wpd_grand_teton
        ),
        photo(
            "bryce_canyon", "Bryce Canyon", WallpaperCategory.LANDSCAPES, R.drawable.wp_bryce,
            "Hoodoos of Bryce Canyon in snow, the towers held in the center of both screens.",
            MotionStyle.DEPTH, focusX = 0.45f, focusY = 0.40f, depthResId = R.drawable.wpd_bryce
        ),
        photo(
            "half_dome", "Half Dome", WallpaperCategory.LANDSCAPES, R.drawable.wp_half_dome,
            "Half Dome in late light, seen from Glacier Point, Yosemite.",
            MotionStyle.DEPTH, focusX = 0.55f, focusY = 0.45f, depthResId = R.drawable.wpd_half_dome
        ),
        photo(
            "tunnel_view", "Tunnel View", WallpaperCategory.LANDSCAPES, R.drawable.wp_tunnel_view,
            "El Capitan, Half Dome and Bridalveil Fall from Tunnel View, Yosemite.",
            MotionStyle.DEPTH, focusX = 0.48f, focusY = 0.42f, depthResId = R.drawable.wpd_tunnel_view
        ),
        photo(
            "hopi_point", "Hopi Point", WallpaperCategory.LANDSCAPES, R.drawable.wp_hopi_point,
            "The Grand Canyon from Hopi Point, with a rainbow over the inner gorge.",
            MotionStyle.DEPTH, focusX = 0.62f, focusY = 0.42f, depthResId = R.drawable.wpd_hopi_point
        ),
        // City: skylines only, seen from the water or across open ground. Landmarks are their own category.
        video(
            "colosseum", "Colosseum", WallpaperCategory.LANDMARKS,
            "$MEDIA/colosseum.webm",
            R.drawable.wpv_colosseum, R.raw.wpl_colosseum, 34.5f,
            "Inside the Colosseum in Rome, the arches filling the frame. 4K.",
            focusX = 0.50f, focusY = 0.48f
        ),
        video(
            "chicago_day_night", "Chicago Day and Night", WallpaperCategory.CITY,
            "$MEDIA/chicago_day_night.webm",
            R.drawable.wpv_chicago_day_night, R.raw.wpl_chicago_day_night, 31.2f,
            "The Chicago skyline from the lakefront, passing from day into night. 4K.",
            focusX = 0.42f, focusY = 0.38f
        ),
        video(
            "eiffel_sunset", "Eiffel Sunset", WallpaperCategory.LANDMARKS,
            "$MEDIA/eiffel_sunset.webm",
            R.drawable.wpv_eiffel_sunset, R.raw.wpl_eiffel_sunset, 12.8f,
            "The sun setting behind the Eiffel Tower, Paris.", focusX = 0.72f
        ),
        video(
            "la_night", "Los Angeles Night", WallpaperCategory.CITY,
            "$MEDIA/la_night.webm",
            R.drawable.wpv_la_night, R.raw.wpl_la_night, 26.8f,
            "Downtown Los Angeles at night, the towers filling the frame.", focusX = 0.50f, focusY = 0.55f
        ),
        video(
            "london_waterloo", "London from Waterloo Bridge", WallpaperCategory.CITY,
            "$MEDIA/london_waterloo.webm",
            R.drawable.wpv_london_waterloo, R.raw.wpl_london_waterloo, 36.0f,
            "The Thames, St Paul's and the City from Waterloo Bridge."
        ),
        video(
            "taj_mahal_live", "Taj Mahal", WallpaperCategory.LANDMARKS,
            "$MEDIA/taj_mahal_live.webm",
            R.drawable.wpv_taj_mahal_live, R.raw.wpl_taj_mahal_live, 4.4f,
            "The Taj Mahal and its reflecting pool, Agra."
        ),
        video(
            "shanghai_lujiazui", "Shanghai Lujiazui", WallpaperCategory.CITY,
            "$MEDIA/shanghai_lujiazui.webm",
            R.drawable.wpv_shanghai_lujiazui, R.raw.wpl_shanghai_lujiazui, 7.7f,
            "The Lujiazui towers across the Huangpu from the Bund."
        ),
        video(
            "hong_kong_sunset", "Hong Kong Skyline", WallpaperCategory.CITY,
            "$MEDIA/hong_kong_sunset.webm",
            R.drawable.wpv_hong_kong_sunset, R.raw.wpl_hong_kong_sunset, 7.0f,
            "The Kowloon skyline at sunset, seen across the harbour."
        ),
        video(
            "machu_picchu_live", "Machu Picchu", WallpaperCategory.LANDMARKS,
            "$MEDIA/machu_picchu_live.webm",
            R.drawable.wpv_machu_picchu_live, R.raw.wpl_machu_picchu_live, 4.6f,
            "Clouds rolling over the peaks at Machu Picchu, Peru."
        ),
        video(
            "petra_monastery", "Petra Monastery", WallpaperCategory.LANDMARKS,
            "$MEDIA/petra_monastery.webm",
            R.drawable.wpv_petra_monastery, R.raw.wpl_petra_monastery, 11.9f,
            "The rock-cut Monastery of Petra, Jordan."
        ),
        video(
            "toronto_skyline_live", "Toronto Skyline", WallpaperCategory.CITY,
            "$MEDIA/toronto_skyline_live.webm",
            R.drawable.wpv_toronto_skyline_live, R.raw.wpl_toronto_skyline_live, 8.0f,
            "The CN Tower and Toronto skyline at dusk."
        ),
        video(
            "statue_of_liberty", "Statue of Liberty", WallpaperCategory.LANDMARKS,
            "$MEDIA/statue_of_liberty.webm",
            R.drawable.wpv_statue_of_liberty, R.raw.wpl_statue_of_liberty, 11.4f,
            "Passing the Statue of Liberty in New York Harbor."
        ),
        photo(
            "golden_gate", "Golden Gate", WallpaperCategory.LANDMARKS, R.drawable.wp_golden_gate,
            "The Golden Gate Bridge from the bay. Folded or open, the near tower stays in frame.",
            MotionStyle.DEPTH, focusX = 0.28f, focusY = 0.42f, depthResId = R.drawable.wpd_golden_gate
        ),
        photo(
            "toronto_night", "Toronto Night", WallpaperCategory.CITY, R.drawable.wp_toronto_night,
            "The Toronto skyline and CN Tower from the water at night.",
            MotionStyle.DEPTH, focusX = 0.50f, focusY = 0.55f, depthResId = R.drawable.wpd_toronto_night
        ),
        photo(
            "san_francisco", "San Francisco Night", WallpaperCategory.CITY, R.drawable.wp_san_francisco,
            "San Francisco at night from across the water: the Bay Bridge and the downtown skyline.",
            MotionStyle.DEPTH, focusX = 0.74f, focusY = 0.55f, depthResId = R.drawable.wpd_san_francisco
        ),
        photo(
            "london_skyline", "London at Dusk", WallpaperCategory.CITY, R.drawable.wp_london_skyline,
            "The City of London from Waterloo Bridge at dusk: St Paul's, the Gherkin and the Shard.",
            MotionStyle.DEPTH, focusX = 0.52f, focusY = 0.40f, depthResId = R.drawable.wpd_london_skyline
        ),
        photo(
            "paris_sunset", "Paris at Sunset", WallpaperCategory.CITY, R.drawable.wp_paris_sunset,
            "Paris from Montparnasse at sunset: the lit Eiffel Tower, the 7th arrondissement and La Défense.",
            MotionStyle.DEPTH, focusX = 0.29f, focusY = 0.45f, depthResId = R.drawable.wpd_paris_sunset
        ),
        photo(
            "tokyo_tower_night", "Tokyo Tower at Night", WallpaperCategory.CITY, R.drawable.wp_tokyo_tower_night,
            "Tokyo Tower glowing among the towers of Minato at night.",
            MotionStyle.DEPTH, focusX = 0.49f, focusY = 0.45f, depthResId = R.drawable.wpd_tokyo_tower_night
        ),
        // Scenes
        video(
            "deep_sea_jellyfish", "Deep-Sea Jellyfish", WallpaperCategory.SCENES,
            "$MEDIA/deep_sea_jellyfish.webm",
            R.drawable.wpv_deep_sea_jellyfish, R.raw.wpl_deep_sea_jellyfish, 6.1f,
            "A glowing jellyfish drifting in the deep sea. NOAA footage."
        ),
        video(
            "blue_jellyfish", "Blue Jellyfish", WallpaperCategory.SCENES,
            "$MEDIA/blue_jellyfish.webm",
            R.drawable.wpv_blue_jellyfish, R.raw.wpl_blue_jellyfish, 3.0f,
            "Jellyfish pulsing through blue water."
        ),
        video(
            "spotted_jellyfish", "Spotted Jellyfish", WallpaperCategory.SCENES,
            "$MEDIA/spotted_jellyfish.webm",
            R.drawable.wpv_spotted_jellyfish, R.raw.wpl_spotted_jellyfish, 5.7f,
            "Spotted jellyfish floating in the dark."
        ),
        video(
            "sea_nettle", "Sea Nettle", WallpaperCategory.SCENES,
            "$MEDIA/sea_nettle.webm",
            R.drawable.wpv_sea_nettle, R.raw.wpl_sea_nettle, 6.3f,
            "A Pacific sea nettle trailing its long tentacles."
        ),
        video(
            "reef", "Reef", WallpaperCategory.SCENES,
            "$MEDIA/reef.webm",
            R.drawable.wpv_reef, R.raw.wpl_reef, 11.4f,
            "Tropical fish around a colorful reef."
        ),
        video(
            "shark", "Shark", WallpaperCategory.SCENES,
            "$MEDIA/shark.webm",
            R.drawable.wpv_shark, R.raw.wpl_shark, 9.3f,
            "A shark gliding through blue water."
        ),
        video(
            "candle", "Candle", WallpaperCategory.SCENES,
            "$MEDIA/candle.webm",
            R.drawable.wpv_candle, R.raw.wpl_candle, 1.5f,
            "A single candle flickering in the dark."
        ),
        video(
            "fireplace", "Fireplace", WallpaperCategory.SCENES,
            "$MEDIA/fireplace.webm",
            R.drawable.wpv_fireplace, R.raw.wpl_fireplace, 6.6f,
            "Flames curling over logs in a hearth."
        ),
        video(
            "snow_streetlight", "Snow Under Lamplight", WallpaperCategory.SCENES,
            "$MEDIA/snow_streetlight.webm",
            R.drawable.wpv_snow_streetlight, R.raw.wpl_snow_streetlight, 9.3f,
            "Snow falling through the glow of a street light."
        ),
        video(
            "embers", "Embers", WallpaperCategory.SCENES,
            "$MEDIA/embers.webm",
            R.drawable.wpv_embers, R.raw.wpl_embers, 7.4f,
            "Glowing embers and soft bokeh."
        ),
        video(
            "campfire", "Campfire", WallpaperCategory.SCENES,
            "$MEDIA/campfire.webm",
            R.drawable.wpv_campfire, R.raw.wpl_campfire, 9.6f,
            "Campfire flames up close."
        ),
        // Illustrated. Drawn scenes that move first, then paintings in depth.
        gen(
            "dusk_hills", "Dusk Hills", WallpaperCategory.ILLUSTRATED, Scene.HILLS,
            Palette(0x2B1E4A, 0xF4A67A, 0x8A5A88, 0x221833, 0xFFE2A8),
            "Violet ridges drifting past each other under a peach sunset."
        ),
        gen(
            "blue_ridge", "Blue Ridge", WallpaperCategory.ILLUSTRATED, Scene.HILLS,
            Palette(0x6FA8DC, 0xDDEBF5, 0x7F9DB8, 0x1F3448, 0xFFF6DA),
            "Misty blue mountain layers with clouds sliding over them."
        ),
        gen(
            "northern_lights", "Northern Lights", WallpaperCategory.ILLUSTRATED, Scene.AURORA,
            Palette(0x050B1E, 0x3CF2A0, 0x8A5CF6, 0x070A12, 0x0D2440),
            "Green and violet aurora curtains rippling over a mirror lake."
        ),
        gen(
            "aurora_rose", "Aurora Rose", WallpaperCategory.ILLUSTRATED, Scene.AURORA,
            Palette(0x0A0A1F, 0xFF7AB6, 0x56E3C8, 0x0B0B14, 0x241433),
            "Pink and teal aurora swaying above dark peaks."
        ),
        gen(
            "golden_sea", "Golden Sea", WallpaperCategory.ILLUSTRATED, Scene.SEA,
            Palette(0x2E3B6E, 0xF7B267, 0xFFE8B0, 0x5B4E7A, 0x1C2A4F),
            "Slow waves rolling under a low golden sun."
        ),
        gen(
            "coral_bay", "Coral Bay", WallpaperCategory.ILLUSTRATED, Scene.SEA,
            Palette(0x7EC8E3, 0xFFD6C2, 0xFFF4DE, 0x4FA3C4, 0x15607E),
            "A bright bay with a glittering path of light across the water."
        ),
        gen(
            "winter_night", "Winter Night", WallpaperCategory.ILLUSTRATED, Scene.SNOW_FOREST,
            Palette(0x0B1430, 0x2D3E6B, 0x24345C, 0x0E1528, 0xEAF2FF),
            "Snow falling through a moonlit pine forest."
        ),
        gen(
            "snowy_morning", "Snowy Morning", WallpaperCategory.ILLUSTRATED, Scene.SNOW_FOREST,
            Palette(0xB9D3EA, 0xF3F6F9, 0x8DA3B8, 0x3E5468, 0xFFFFFF),
            "Soft snow drifting past pines on a pale winter morning."
        ),
        gen(
            "starry_swirl", "Starry Swirl", WallpaperCategory.ILLUSTRATED, Scene.SWIRL,
            Palette(0x0E1E4F, 0x2D5DA8, 0x8EC5E8, 0xF7D44C, 0x0A1128),
            "A swirling painted night sky with a glowing moon and haloed stars."
        ),
        gen(
            "ember_swirl", "Ember Swirl", WallpaperCategory.ILLUSTRATED, Scene.SWIRL,
            Palette(0x2A0E12, 0x8A2F2A, 0xE89F6B, 0xFFE08A, 0x14080A),
            "The swirling painted sky in ember reds and gold."
        ),
        photo(
            "great_wave", "The Great Wave", WallpaperCategory.ILLUSTRATED, R.drawable.wp_great_wave,
            "Hokusai's great wave towers over three boats while Mount Fuji sits small in the distance, c. 1831.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_great_wave
        ),
        photo(
            "red_fuji", "Red Fuji", WallpaperCategory.ILLUSTRATED, R.drawable.wp_red_fuji,
            "Mount Fuji glows red in the early light beneath rows of mackerel clouds, Hokusai, c. 1831.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_red_fuji
        ),
        photo(
            "sudden_shower", "Sudden Shower", WallpaperCategory.ILLUSTRATED, R.drawable.wp_sudden_shower,
            "Travelers hurry across the Ohashi bridge through a sudden summer downpour, Hiroshige, 1857.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_sudden_shower
        ),
        photo(
            "tennoji_snow", "Snow at Tennoji", WallpaperCategory.ILLUSTRATED, R.drawable.wp_tennoji_snow,
            "A lone figure under an umbrella stands in falling snow before the pagoda of Shitenno-ji, Hasui, 1927.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_tennoji_snow
        ),
        photo(
            "starry_night", "The Starry Night", WallpaperCategory.ILLUSTRATED, R.drawable.wp_starry_night,
            "Van Gogh's swirling night sky rolls over a sleeping village at Saint-Remy, 1889.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_starry_night
        ),
        photo(
            "cafe_terrace", "Café Terrace at Night", WallpaperCategory.ILLUSTRATED, R.drawable.wp_cafe_terrace,
            "A gaslit cafe terrace glows yellow under a starry sky in Arles, Van Gogh, 1888.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_cafe_terrace
        ),
        photo(
            "impression_sunrise", "Impression, Sunrise", WallpaperCategory.ILLUSTRATED, R.drawable.wp_impression_sunrise,
            "An orange sun rises through the morning haze over the port of Le Havre, Monet, 1872.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_impression_sunrise
        ),
        photo(
            "water_lilies", "Water Lilies", WallpaperCategory.ILLUSTRATED, R.drawable.wp_water_lilies,
            "Water lilies drift on a violet pond beneath trailing willow fronds, Monet, 1922.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_water_lilies
        ),
        photo(
            "the_kiss", "The Kiss", WallpaperCategory.ILLUSTRATED, R.drawable.wp_the_kiss,
            "Klimt's lovers are wrapped in a golden embrace at the edge of a flowered meadow, 1907-1908.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_the_kiss
        ),
        photo(
            "wanderer_fog", "Wanderer above the Fog", WallpaperCategory.ILLUSTRATED, R.drawable.wp_wanderer_fog,
            "A lone wanderer stands on a rocky crag above a sea of fog, Friedrich, c. 1818.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_wanderer_fog
        ),
        photo(
            "ninth_wave", "The Ninth Wave", WallpaperCategory.ILLUSTRATED, R.drawable.wp_ninth_wave,
            "Shipwreck survivors cling to a mast as a towering wave glows in the dawn light, Aivazovsky, 1850.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_ninth_wave
        ),
        photo(
            "sierra_nevada", "Among the Sierra Nevada", WallpaperCategory.ILLUSTRATED, R.drawable.wp_sierra_nevada,
            "Golden light breaks through storm clouds over a mountain lake in the Sierra Nevada, Bierstadt, 1868.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_sierra_nevada
        ),
        photo(
            "grand_canyon_poster", "Grand Canyon", WallpaperCategory.ILLUSTRATED, R.drawable.wp_grand_canyon_poster,
            "Layered canyon walls in pink and violet, from a 1938 WPA poster for Grand Canyon National Park.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_grand_canyon_poster
        ),
        photo(
            "zion_poster", "Zion", WallpaperCategory.ILLUSTRATED, R.drawable.wp_zion_poster,
            "Zion's great white cliff rises above a pine forest, from a 1938 WPA National Park poster.", MotionStyle.DEPTH, depthResId = R.drawable.wpd_zion_poster
        ),
        // Space
        video(
            "sun_flare_304", "Solar Flare", WallpaperCategory.SPACE,
            "$MEDIA/sun_flare_304.webm",
            R.drawable.wpv_sun_flare_304, R.raw.wpl_sun_flare_304, 36.5f,
            "The Sun in extreme ultraviolet as a strong flare erupts. NASA Solar Dynamics Observatory.", framing = SUN_FRAMING
        ),
        video(
            "sun_corona_171", "Golden Corona", WallpaperCategory.SPACE,
            "$MEDIA/sun_corona_171.webm",
            R.drawable.wpv_sun_corona_171, R.raw.wpl_sun_corona_171, 35.8f,
            "Magnetic loops shimmering in the Sun's corona. NASA Solar Dynamics Observatory.", framing = SUN_FRAMING
        ),
        video(
            "sun_teal_131", "Flaring Sun", WallpaperCategory.SPACE,
            "$MEDIA/sun_teal_131.webm",
            R.drawable.wpv_sun_teal_131, R.raw.wpl_sun_teal_131, 37.7f,
            "The hottest flaring plasma glowing teal. NASA Solar Dynamics Observatory.", framing = SUN_FRAMING
        ),
        video(
            "ring_prominence", "Ring Prominence", WallpaperCategory.SPACE,
            "$MEDIA/ring_prominence.webm",
            R.drawable.wpv_ring_prominence, R.raw.wpl_ring_prominence, 27.8f,
            "A ring of plasma lifting off the Sun and breaking apart. NASA Solar Dynamics Observatory.", framing = SUN_FRAMING
        ),
        video(
            "solar_eruption", "Solar Eruption", WallpaperCategory.SPACE,
            "$MEDIA/solar_eruption.webm",
            R.drawable.wpv_solar_eruption, R.raw.wpl_solar_eruption, 5.3f,
            "Plasma arcing off the limb of the Sun. NASA Solar Dynamics Observatory."
        ),
        globe(
            "earth_globe", "Earth", R.drawable.wpg_earth, R.drawable.wpt_earth,
            Globe(spinSeconds = 160f, tiltDeg = 23f, atmosphere = 0x5A9BFF, night = true, coverRadius = 0.70f, coverEdgeX = 0.30f),
            "Earth turning slowly, city lights glowing on the night side. NASA Blue Marble and city lights maps."
        ),
        globe(
            "earth_night_globe", "Earth at Night", R.drawable.wpg_earth, R.drawable.wpt_earth_night,
            Globe(spinSeconds = 160f, tiltDeg = 23f, atmosphere = 0x5A9BFF, night = true, lightX = 0.35f, lightY = 0.1f, lightZ = -0.93f, coverRadius = 0.70f, coverEdgeX = 0.30f),
            "The night side of Earth turning slowly, its cities glowing. NASA city lights map."
        ),
        globe(
            "moon_globe", "The Moon", R.drawable.wpg_moon, R.drawable.wpt_moon,
            Globe(spinSeconds = 240f, tiltDeg = 6f, coverRadius = 0.70f, coverEdgeX = 0.30f),
            "The Moon rotating in sunlight. NASA Lunar Reconnaissance Orbiter color map."
        ),
        globe(
            "mars_globe", "Mars", R.drawable.wpg_mars, R.drawable.wpt_mars,
            Globe(spinSeconds = 170f, tiltDeg = 25f, atmosphere = 0xE08A5A, coverRadius = 0.70f, coverEdgeX = 0.30f),
            "Mars turning under a thin dusty atmosphere. NASA Viking color mosaic."
        ),
        globe(
            "jupiter_globe", "Jupiter", R.drawable.wpg_jupiter, R.drawable.wpt_jupiter,
            Globe(spinSeconds = 110f, tiltDeg = 3f, atmosphere = 0xCCB38C, coverRadius = 0.70f, coverEdgeX = 0.30f),
            "Jupiter's cloud bands and Great Red Spot rotating. NASA Cassini map."
        ),
        photo(
            "saturn_cassini", "Saturn", WallpaperCategory.SPACE, R.drawable.wp_saturn_cassini,
            "Saturn and its rings, photographed by Cassini. Folded, the cover shows the left half of the planet. Open, the whole planet is in frame.",
            MotionStyle.NONE, focusX = 0.55f, focusY = 0.52f,
            place = ScreenPlace(coverEdgeU = 0.555f, coverSpanU = 0.42f, innerCenterU = 0.50f, innerSpanU = 0.88f)
        ),
        video(
            "black_hole", "Black Hole", WallpaperCategory.SPACE,
            "$MEDIA/black_hole.mp4",
            R.drawable.wpv_black_hole, R.raw.wpl_black_hole, 31.9f,
            "One full revolution around a black hole, slowed and looping without a cut. NASA."
        ),
        video(
            "spinning_saturn", "Spinning Saturn", WallpaperCategory.SPACE,
            "$MEDIA/spinning_saturn.webm",
            R.drawable.wpv_spinning_saturn, R.raw.wpl_spinning_saturn, 1.9f,
            "Saturn turning with its rings, from Cassini images."
        ),
        video(
            "orion_flight", "Orion Flight", WallpaperCategory.SPACE,
            "$MEDIA/orion_flight.webm",
            R.drawable.wpv_orion_flight, R.raw.wpl_orion_flight, 3.4f,
            "A slow flight into the Orion Nebula, built from Hubble images."
        ),
        video(
            "crab_nebula_live", "Crab Nebula", WallpaperCategory.SPACE,
            "$MEDIA/crab_nebula_live.webm",
            R.drawable.wpv_crab_nebula_live, R.raw.wpl_crab_nebula_live, 6.0f,
            "Drifting through the filaments of the Crab Nebula, Hubble."
        ),
        video(
            "jupiter_juno", "Jupiter Flyby", WallpaperCategory.SPACE,
            "$MEDIA/jupiter_juno.webm",
            R.drawable.wpv_jupiter_juno, R.raw.wpl_jupiter_juno, 4.9f,
            "Juno sweeping past Jupiter's clouds and the Great Red Spot."
        ),
        video(
            "earth_from_iss", "Earth from the ISS", WallpaperCategory.SPACE,
            "$MEDIA/earth_from_iss.webm",
            R.drawable.wpv_earth_from_iss, R.raw.wpl_earth_from_iss, 25.8f,
            "Earth turning below the International Space Station, in 4K."
        ),
        video(
            "spiral_galaxy_live", "Spiral Galaxy", WallpaperCategory.SPACE,
            "$MEDIA/spiral_galaxy_live.webm",
            R.drawable.wpv_spiral_galaxy_live, R.raw.wpl_spiral_galaxy_live, 14.0f,
            "A slow pan across a lopsided spiral galaxy. ESO."
        ),
        video(
            "m83_galaxy", "Southern Pinwheel", WallpaperCategory.SPACE,
            "$MEDIA/m83_galaxy.webm",
            R.drawable.wpv_m83_galaxy, R.raw.wpl_m83_galaxy, 28.6f,
            "Spiral galaxy M83 in Webb's infrared view."
        ),
        photo(
            "spiral_galaxy", "Whirlpool Galaxy", WallpaperCategory.SPACE, R.drawable.wp_whirlpool,
            "The Whirlpool Galaxy, M51, photographed by Hubble: blue arms, dark dust lanes and pink star-forming knots. NASA.",
            MotionStyle.DEPTH, focusX = 0.38f, focusY = 0.50f, depthResId = R.drawable.wpd_whirlpool
        ),
        nebula(
            "pillars_webb", "Pillars of Creation", R.drawable.wp_pillars_webb, R.drawable.wpn_pillars_webb, R.drawable.wpt_pillars_webb, R.drawable.wpd_pillars_webb,
            "The Pillars of Creation in near-infrared, James Webb Space Telescope."
        ),
        nebula(
            "cosmic_cliffs", "Cosmic Cliffs", R.drawable.wp_cosmic_cliffs, R.drawable.wpn_cosmic_cliffs, R.drawable.wpt_cosmic_cliffs, R.drawable.wpd_cosmic_cliffs,
            "The star-forming edge of the Carina Nebula, James Webb Space Telescope."
        ),
        nebula(
            "orion_nebula", "Orion Nebula", R.drawable.wp_orion_nebula, R.drawable.wpn_orion_nebula, R.drawable.wpt_orion_nebula, R.drawable.wpd_orion_nebula,
            "The heart of the Orion Nebula, Hubble Space Telescope."
        ),
        nebula(
            "tarantula", "Tarantula Nebula", R.drawable.wp_tarantula, R.drawable.wpn_tarantula, R.drawable.wpt_tarantula, R.drawable.wpd_tarantula,
            "Glowing gas and young stars in 30 Doradus, Hubble Space Telescope."
        ),
        nebula(
            "helix", "Helix Nebula", R.drawable.wp_helix, R.drawable.wpn_helix, R.drawable.wpt_helix, R.drawable.wpd_helix,
            "The Helix Nebula in infrared, Spitzer Space Telescope."
        ),
        // Wildlife. Live footage first, then photographs.
        video(
            "flamingos", "Flamingos", WallpaperCategory.WILDLIFE,
            "$MEDIA/flamingos.webm",
            R.drawable.wpv_flamingos, R.raw.wpl_flamingos, 23.2f,
            "Greater flamingos in their courtship display, Camargue."
        ),
        video(
            "red_deer", "Red Deer", WallpaperCategory.WILDLIFE,
            "$MEDIA/red_deer.webm",
            R.drawable.wpv_red_deer, R.raw.wpl_red_deer, 37.0f,
            "A red deer stag in the woods."
        ),
        video(
            "humpback_whale", "Humpback Whale", WallpaperCategory.WILDLIFE,
            "$MEDIA/humpback_whale.webm",
            R.drawable.wpv_humpback_whale, R.raw.wpl_humpback_whale, 101.7f,
            "A humpback whale slapping its tail in slow motion."
        ),
        video(
            "siberian_tiger", "Siberian Tiger", WallpaperCategory.WILDLIFE,
            "$MEDIA/siberian_tiger.webm",
            R.drawable.wpv_siberian_tiger, R.raw.wpl_siberian_tiger, 90.2f,
            "A Siberian tiger moving through the trees."
        ),
        video(
            "adelie_penguin", "Adelie Penguin", WallpaperCategory.WILDLIFE,
            "$MEDIA/adelie_penguin.webm",
            R.drawable.wpv_adelie_penguin, R.raw.wpl_adelie_penguin, 5.1f,
            "An Adelie penguin on the Antarctic ice."
        ),
        video(
            "plains_bison", "Plains Bison", WallpaperCategory.WILDLIFE,
            "$MEDIA/plains_bison.webm",
            R.drawable.wpv_plains_bison, R.raw.wpl_plains_bison, 11.8f,
            "Bison grazing the North Dakota prairie."
        ),
        video(
            "forest_elephants", "Forest Elephants", WallpaperCategory.WILDLIFE,
            "$MEDIA/forest_elephants.webm",
            R.drawable.wpv_forest_elephants, R.raw.wpl_forest_elephants, 17.6f,
            "Forest elephants gathering at Dzanga Bai."
        ),
        video(
            "penguin_colony", "Penguin Colony", WallpaperCategory.WILDLIFE,
            "$MEDIA/penguin_colony.webm",
            R.drawable.wpv_penguin_colony, R.raw.wpl_penguin_colony, 9.6f,
            "Life in an emperor penguin colony."
        ),
        video(
            "savanna_elephant", "Savanna Elephant", WallpaperCategory.WILDLIFE,
            "$MEDIA/savanna_elephant.webm",
            R.drawable.wpv_savanna_elephant, R.raw.wpl_savanna_elephant, 10.7f,
            "An elephant bull drinking from a rain puddle on the savanna."
        ),
        video(
            "mountain_gorilla", "Mountain Gorilla", WallpaperCategory.WILDLIFE,
            "$MEDIA/mountain_gorilla.webm",
            R.drawable.wpv_mountain_gorilla, R.raw.wpl_mountain_gorilla, 25.3f,
            "A mountain gorilla climbing in the forest."
        ),
        video(
            "dolphins", "Dolphins", WallpaperCategory.WILDLIFE,
            "$MEDIA/dolphins.webm",
            R.drawable.wpv_dolphins, R.raw.wpl_dolphins, 8.1f,
            "Common dolphins in the Bay of Gibraltar."
        ),
        // Textures. Drawn live motion first, then photographs.
        gen(
            "contour_copper", "Contour Copper", WallpaperCategory.TEXTURES, Scene.CONTOURS,
            Palette(0x140C08, 0x2A1810, 0xC4784A, 0xE8B48A, 0x000000),
            "Copper elevation lines drifting over dark wood."
        ),
        gen(
            "contour_frost", "Contour Frost", WallpaperCategory.TEXTURES, Scene.CONTOURS,
            Palette(0x0E1418, 0x1A242C, 0xB9D6E0, 0xE8F4F8, 0x000000),
            "Pale frost lines moving slowly across stone."
        ),
        gen(
            "contour_ember", "Contour Ember", WallpaperCategory.TEXTURES, Scene.CONTOURS,
            Palette(0x140806, 0x2A100C, 0xE07A3D, 0xF6C28B, 0x000000),
            "Warm ember lines drifting over charcoal."
        ),
        gen(
            "mesh_silk", "Silk Mesh", WallpaperCategory.TEXTURES, Scene.MESH,
            Palette(0x16121A, 0x3A2A38, 0xC9A0B0, 0xE8D0D4, 0x241820),
            "A silk surface shifting in slow folds."
        ),
        gen(
            "mesh_tide", "Tide Mesh", WallpaperCategory.TEXTURES, Scene.MESH,
            Palette(0x071418, 0x123038, 0x3D8A8A, 0xB7E0D8, 0x0C2024),
            "Tide-colored cloth moving like shallow water."
        ),
        gen(
            "mesh_dusk", "Dusk Mesh", WallpaperCategory.TEXTURES, Scene.MESH,
            Palette(0x1A1020, 0x3A2040, 0xC47898, 0xF0C8B0, 0x241428),
            "Dusk cloth with a slow, even drift."
        ),
        gen(
            "contour_pine", "Contour Pine", WallpaperCategory.TEXTURES, Scene.CONTOURS,
            Palette(0x0C1410, 0x142018, 0x6A8A5A, 0xC8D8B0, 0x000000),
            "Green contour lines moving over dark pine."
        ),
        gen(
            "iris_stone", "Stone Iris", WallpaperCategory.TEXTURES, Scene.IRIS,
            Palette(0x12100E, 0x3A342C, 0xA89880, 0xE4D8C8, 0x6A6054),
            "Stone-colored bands folding very slowly."
        ),
        gen(
            "bokeh_dust", "Dust Light", WallpaperCategory.TEXTURES, Scene.BOKEH,
            Palette(0x100E0C, 0xE8D8C0, 0xC4A878, 0x8A7860, 0xF4E8D4),
            "Soft dust motes floating through warm light."
        ),
        gen(
            "contour_gold", "Contour Gold", WallpaperCategory.TEXTURES, Scene.CONTOURS,
            Palette(0x0B0B0D, 0x15161A, 0xC9A227, 0xF5D76E, 0x000000),
            "Gold elevation lines drifting over black stone."
        ),
        photo(
            "marble", "Marble", WallpaperCategory.TEXTURES, R.drawable.wp_marble,
            "Pale veined marble from Euboea, Greece.", MotionStyle.NONE
        ),
        photo(
            "pine_grain", "Pine Grain", WallpaperCategory.TEXTURES, R.drawable.wp_pine_grain,
            "Close-up of pressed pine grain.", MotionStyle.NONE
        ),
        photo(
            "curly_grain", "Curly Grain", WallpaperCategory.TEXTURES, R.drawable.wp_curly_grain,
            "Figured wood with rippling curly grain.", MotionStyle.NONE
        ),
        photo(
            "leaf_veins", "Leaf Veins", WallpaperCategory.TEXTURES, R.drawable.wp_leaf_veins,
            "The vein network of a green leaf in macro.", MotionStyle.NONE
        ),
        photo(
            "backlit_leaf", "Backlit Leaf", WallpaperCategory.TEXTURES, R.drawable.wp_backlit_leaf,
            "A translucent leaf glowing in sunlight.", MotionStyle.NONE
        ),
        photo(
            "fjord_water", "Fjord Water", WallpaperCategory.TEXTURES, R.drawable.wp_fjord_water,
            "Green water rippling on a Swedish fjord."
        ),
        photo(
            "blue_ice", "Blue Ice", WallpaperCategory.TEXTURES, R.drawable.wp_blue_ice,
            "Translucent blue glacier ice.", MotionStyle.NONE
        ),
        photo(
            "ice_on_moss", "Ice on Moss", WallpaperCategory.TEXTURES, R.drawable.wp_ice_on_moss,
            "Lace of ice over dark moss, Glacier National Park.", MotionStyle.NONE
        ),
        photo(
            "window_frost", "Window Frost", WallpaperCategory.TEXTURES, R.drawable.wp_window_frost,
            "Frost flowers growing across a window pane.", MotionStyle.NONE
        ),
        photo(
            "tree_bark", "Tree Bark", WallpaperCategory.TEXTURES, R.drawable.wp_tree_bark,
            "Deeply cracked bark of a sapodilla tree.", MotionStyle.NONE
        ),
        photo(
            "pebbles", "Pebbles", WallpaperCategory.TEXTURES, R.drawable.wp_pebbles,
            "Colorful pebbles on a beach in Rethymno, Crete.", MotionStyle.NONE
        ),
        photo(
            "granite", "Granite", WallpaperCategory.TEXTURES, R.drawable.wp_granite,
            "Black and white granite blocks in a quarry.", MotionStyle.NONE
        ),
        // Minimal
        gen(
            "pale_fog", "Pale Fog", WallpaperCategory.MINIMAL, Scene.MESH,
            Palette(0xE4E7EB, 0xF5F6F8, 0xCDD3DA, 0xDCE3EA, 0xBFC7D0),
            "Soft drifting greys, light and quiet."
        ),
        gen(
            "graphite", "Graphite", WallpaperCategory.MINIMAL, Scene.MESH,
            Palette(0x0E0F12, 0x2A2D34, 0x1A1C21, 0x3B3F48, 0x15171B),
            "Barely moving shades of charcoal."
        ),
        gen(
            "sand", "Sand", WallpaperCategory.MINIMAL, Scene.MESH,
            Palette(0xEDE0D4, 0xE6CCB2, 0xDDB892, 0xF5EBE0, 0xD6CCC2),
            "Warm beige and cream."
        ),
        gen(
            "contour_slate", "Contour Slate", WallpaperCategory.MINIMAL, Scene.CONTOURS,
            Palette(0x1E293B, 0x0F172A, 0x94A3B8, 0xE2E8F0, 0x000000),
            "Fine silver contours on slate."
        ),
        gen(
            "contour_ink", "Contour Ink", WallpaperCategory.MINIMAL, Scene.CONTOURS,
            Palette(0xF8F7F4, 0xEEECE7, 0x2B2B2B, 0x6B6B6B, 0xFFFFFF),
            "Fine ink contours on paper white."
        ),
        gen(
            "mesh_mist", "Mist", WallpaperCategory.MINIMAL, Scene.MESH,
            Palette(0xE8EEF2, 0xF7F9FB, 0xD5DEE6, 0xC5D0DA, 0xEEF3F6),
            "A pale mist that barely moves."
        ),
        gen(
            "mesh_linen", "Linen", WallpaperCategory.MINIMAL, Scene.MESH,
            Palette(0xF3EDE4, 0xE7DDD0, 0xD9CBBA, 0xF7F3EC, 0xCDBFAE),
            "Warm linen with a very slow drift."
        ),
        gen(
            "contour_pearl", "Contour Pearl", WallpaperCategory.MINIMAL, Scene.CONTOURS,
            Palette(0xF4F1EC, 0xE7E2DA, 0xB7A99A, 0x8C7E72, 0xFFFFFF),
            "Fine pearl-grey lines on warm paper."
        ),
        gen(
            "contour_ash", "Contour Ash", WallpaperCategory.MINIMAL, Scene.CONTOURS,
            Palette(0x1A1C1E, 0x121416, 0x8E949A, 0xC5CCD1, 0x000000),
            "Ash-colored contours drifting on charcoal."
        ),
        gen(
            "mesh_snow", "Snow Drift", WallpaperCategory.MINIMAL, Scene.MESH,
            Palette(0xF5F7F8, 0xE6EBEE, 0xD5DDE2, 0xFBFCFD, 0xC9D3DA),
            "Almost white, with a slow snow-like drift."
        ),
        photo(
            "lake_matheson", "Lake Matheson", WallpaperCategory.MINIMAL, R.drawable.wp_lake_matheson,
            "Morning fog and a violet reflection on Lake Matheson.", MotionStyle.NONE
        ),
        photo(
            "lake_mcdonald_fog", "Lake McDonald", WallpaperCategory.MINIMAL, R.drawable.wp_lake_mcdonald_fog,
            "Still water and distant peaks at dawn, Glacier National Park.", MotionStyle.NONE
        ),
        photo(
            "quartz_lake_fog", "Quartz Lake", WallpaperCategory.MINIMAL, R.drawable.wp_quartz_lake_fog,
            "Fog lifting off forest and water, Glacier National Park.", MotionStyle.NONE
        ),
        photo(
            "calm_sea", "Calm Sea", WallpaperCategory.MINIMAL, R.drawable.wp_calm_sea,
            "A long exposure of a smooth grey sea.", MotionStyle.NONE
        ),
        photo(
            "dune_walk", "Dune Walk", WallpaperCategory.MINIMAL, R.drawable.wp_dune_walk,
            "A lone hiker on pale dunes under a pastel sky.", MotionStyle.NONE
        ),
        photo(
            "foggy_forest", "Foggy Forest", WallpaperCategory.MINIMAL, R.drawable.wp_foggy_forest,
            "Green trees fading into fog on a hillside.", MotionStyle.NONE
        ),
        photo(
            "snow_field", "Snow Field", WallpaperCategory.MINIMAL, R.drawable.wp_snow_field,
            "A white winter field under a wide sky.", MotionStyle.NONE
        ),
        photo(
            "salt_flats", "Salt Flats", WallpaperCategory.MINIMAL, R.drawable.wp_salt_flats,
            "Pink salt flats beside the sea at Cabo Rojo, Puerto Rico.", MotionStyle.NONE
        ),
        photo(
            "lone_tree_fog", "Lone Tree", WallpaperCategory.MINIMAL, R.drawable.wp_lone_tree_fog,
            "A single tree fading into morning fog.", MotionStyle.NONE, focusX = 0.48f
        ),
        photo(
            "white_dunes", "White Dunes", WallpaperCategory.MINIMAL, R.drawable.wp_white_dunes,
            "Gypsum dunes and ripples at White Sands.", MotionStyle.NONE
        ),
        // City stills: skylines from the water or across open ground.
        photo(
            "manhattan_skyline", "Lower Manhattan", WallpaperCategory.CITY, R.drawable.wp_manhattan_skyline,
            "Lower Manhattan at night from Jersey City, the Tribute in Light rising behind it.",
            MotionStyle.NONE, focusX = 0.42f
        ),
        photo(
            "toronto_day", "Toronto Skyline", WallpaperCategory.CITY, R.drawable.wp_toronto_day,
            "The Toronto skyline and CN Tower across the water from Snake Island.",
            MotionStyle.NONE, focusX = 0.30f
        ),
        photo(
            "taj_mahal", "Taj Mahal", WallpaperCategory.LANDMARKS, R.drawable.wp_taj_mahal,
            "The Taj Mahal at the end of its gardens, Agra.", MotionStyle.NONE
        ),
        photo(
            "empire_state", "Empire State Building", WallpaperCategory.LANDMARKS, R.drawable.wp_empire_state,
            "The Empire State Building lit green at dusk, seen from Rockefeller Center.",
            MotionStyle.DEPTH, focusX = 0.50f, focusY = 0.40f, depthResId = R.drawable.wpd_empire_state
        ),
        photo(
            "giza_pyramids", "Pyramids of Giza", WallpaperCategory.LANDMARKS, R.drawable.wp_giza_pyramids,
            "The pyramids of Giza and the queens' pyramids in the desert outside Cairo.",
            MotionStyle.DEPTH, focusX = 0.50f, focusY = 0.58f, depthResId = R.drawable.wpd_giza_pyramids
        ),
        photo(
            "sphere_moon", "The Sphere", WallpaperCategory.LANDMARKS, R.drawable.wp_sphere_moon,
            "The Sphere in Las Vegas showing the Moon at night.",
            MotionStyle.DEPTH, focusX = 0.68f, focusY = 0.55f, depthResId = R.drawable.wpd_sphere_moon
        ),
        photo(
            "colosseum_rome", "Colosseum", WallpaperCategory.LANDMARKS, R.drawable.wp_colosseum_rome,
            "The Colosseum lit at blue hour, Rome.", MotionStyle.NONE
        ),
        photo(
            "christ_redeemer", "Christ the Redeemer", WallpaperCategory.LANDMARKS, R.drawable.wp_christ_redeemer,
            "Christ the Redeemer above a sea of clouds at sunrise, Rio de Janeiro.",
            MotionStyle.NONE, focusX = 0.62f
        ),
        photo(
            "petra_treasury", "Petra Treasury", WallpaperCategory.LANDMARKS, R.drawable.wp_petra_treasury,
            "Al-Khazneh, the Treasury, carved into the rose cliffs of Petra.", MotionStyle.NONE, focusX = 0.45f
        ),
        photo(
            "chichen_itza", "Chichen Itza", WallpaperCategory.LANDMARKS, R.drawable.wp_chichen_itza,
            "El Castillo, the pyramid of Kukulcan at Chichen Itza.", MotionStyle.NONE, focusX = 0.45f
        ),
        photo(
            "great_wall", "Great Wall", WallpaperCategory.LANDMARKS, R.drawable.wp_great_wall,
            "The Great Wall climbing the ridges at Mutianyu.", MotionStyle.NONE, focusX = 0.60f
        ),
        photo(
            "machu_picchu", "Machu Picchu", WallpaperCategory.LANDMARKS, R.drawable.wp_machu_picchu,
            "Machu Picchu on its ridge above the Urubamba valley.", MotionStyle.NONE
        ),
        // Landscape stills
        photo(
            "zion_canyon", "Zion Canyon", WallpaperCategory.LANDSCAPES, R.drawable.wp_zion_canyon,
            "Navajo sandstone cliffs in Zion National Park.", MotionStyle.NONE
        ),
        photo(
            "old_faithful", "Old Faithful", WallpaperCategory.LANDSCAPES, R.drawable.wp_old_faithful,
            "Old Faithful erupting against a blue sky, Yellowstone.", MotionStyle.NONE, focusX = 0.43f
        ),
        photo(
            "moraine_lake", "Moraine Lake", WallpaperCategory.LANDSCAPES, R.drawable.wp_moraine_lake,
            "Moraine Lake below the Valley of the Ten Peaks, Banff.", MotionStyle.NONE, focusX = 0.38f
        ),
        // Space stills
        photo(
            "andromeda", "Andromeda Galaxy", WallpaperCategory.SPACE, R.drawable.wp_andromeda,
            "The Andromeda Galaxy and its two companions.", MotionStyle.NONE
        ),
        photo(
            "earthrise", "Earthrise", WallpaperCategory.SPACE, R.drawable.wp_earthrise,
            "Earth rising over the Moon's Compton crater. NASA Lunar Reconnaissance Orbiter.",
            MotionStyle.NONE, focusY = 0.30f
        ),
        photo(
            "sombrero_galaxy", "Sombrero Galaxy", WallpaperCategory.SPACE, R.drawable.wp_sombrero_galaxy,
            "The Sombrero Galaxy with its dark dust lane, Hubble Space Telescope.", MotionStyle.NONE
        ),
        // Scene stills
        photo(
            "jellyfish_photo", "Spotted Jelly", WallpaperCategory.SCENES, R.drawable.wp_jellyfish_photo,
            "A spotted jellyfish glowing blue in the dark.", MotionStyle.NONE, focusY = 0.40f
        ),
        photo(
            "coral_reef_photo", "Coral Close-up", WallpaperCategory.SCENES, R.drawable.wp_coral_reef_photo,
            "An elephant-ear coral open on the reef, Madagascar.", MotionStyle.NONE
        ),
        photo(
            "campfire_photo", "Campsite at Night", WallpaperCategory.SCENES, R.drawable.wp_campfire_photo,
            "A campfire glowing under string lights in the forest.", MotionStyle.NONE
        ),
        photo(
            "candlelight_photo", "Candlelight", WallpaperCategory.SCENES, R.drawable.wp_candlelight_photo,
            "A candle and a lantern glowing on a table in the dark.", MotionStyle.NONE, focusX = 0.42f
        ),
        photo(
            "lighthouse_photo", "Storm Lighthouse", WallpaperCategory.SCENES, R.drawable.wp_lighthouse_photo,
            "Lightning over the harbour and lighthouse at Port-la-Nouvelle.", MotionStyle.NONE
        ),
        photo(
            "snowy_cabin_photo", "Snowy Cabin", WallpaperCategory.SCENES, R.drawable.wp_snowy_cabin_photo,
            "A cabin glowing warm in the snow at night.", MotionStyle.NONE, focusX = 0.65f
        ),
        photo(
            "lanterns_photo", "Harbour Lights", WallpaperCategory.SCENES, R.drawable.wp_lanterns_photo,
            "Kaohsiung Music Center lit up over the water at night.", MotionStyle.NONE, focusX = 0.28f
        ),
        photo(
            "waves_photo", "Breaking Waves", WallpaperCategory.SCENES, R.drawable.wp_waves_photo,
            "Grey waves breaking along the shore at Sete.", MotionStyle.NONE
        ),
        photo(
            "sea_turtle_photo", "Sea Turtle", WallpaperCategory.SCENES, R.drawable.wp_sea_turtle_photo,
            "A sea turtle gliding over the reef.", MotionStyle.NONE
        ),
        photo(
            "aurora_cabins", "Aurora Cabins", WallpaperCategory.SCENES, R.drawable.wp_aurora_cabins,
            "The aurora over log cabins and mountains at night.", MotionStyle.NONE, focusX = 0.55f
        ),
        // Gradient stills: skies that shade from one color to another.
        photo(
            "belt_of_venus", "Pigeon Point Dusk", WallpaperCategory.GRADIENTS, R.drawable.wp_belt_of_venus,
            "Dusk shading from gold to blue over Pigeon Point Lighthouse.", MotionStyle.NONE, focusX = 0.40f
        ),
        photo(
            "twilight_sky", "Canyon Twilight", WallpaperCategory.GRADIENTS, R.drawable.wp_twilight_sky,
            "Twilight fading from orange to deep blue over the Grand Canyon.", MotionStyle.NONE
        ),
        photo(
            "sunset_clouds", "Pink Clouds", WallpaperCategory.GRADIENTS, R.drawable.wp_sunset_clouds,
            "Pink sunset clouds over the Mekong.", MotionStyle.NONE
        ),
        photo(
            "pastel_dawn", "Pastel Dawn", WallpaperCategory.GRADIENTS, R.drawable.wp_pastel_dawn,
            "A pastel dawn behind Split Rock Lighthouse.", MotionStyle.NONE, focusX = 0.35f
        ),
        photo(
            "ocean_dusk", "Ocean Dusk", WallpaperCategory.GRADIENTS, R.drawable.wp_ocean_dusk,
            "Sunset glow spilling over the ocean.", MotionStyle.NONE
        ),
        photo(
            "desert_dusk", "Night Gradient", WallpaperCategory.GRADIENTS, R.drawable.wp_desert_dusk,
            "The Milky Way rising out of the last blue of dusk.", MotionStyle.NONE
        ),
        photo(
            "afterglow", "Afterglow", WallpaperCategory.GRADIENTS, R.drawable.wp_afterglow,
            "Afterglow over a boardwalk and mountains.", MotionStyle.NONE
        ),
        photo(
            "visayan_sunset", "Visayan Sunset", WallpaperCategory.GRADIENTS, R.drawable.wp_visayan_sunset,
            "Sunset fading from fire to violet over the Visayan Sea.", MotionStyle.NONE
        ),
        photo(
            "golden_hour_sky", "Golden Hour", WallpaperCategory.GRADIENTS, R.drawable.wp_golden_hour_sky,
            "Golden light and soft clouds over the river.", MotionStyle.NONE
        ),
        photo(
            "noctilucent", "Noctilucent Clouds", WallpaperCategory.GRADIENTS, R.drawable.wp_noctilucent,
            "Electric-blue night clouds over a dark horizon.", MotionStyle.NONE
        ),
        // Abstract stills
        photo(
            "oil_water", "Thin Film", WallpaperCategory.ABSTRACT, R.drawable.wp_oil_water,
            "Swirling interference colors in a soap film.", MotionStyle.NONE
        ),
        photo(
            "neon_glass", "Neon Glass", WallpaperCategory.ABSTRACT, R.drawable.wp_neon_glass,
            "Neon light bent through a glass sphere.", MotionStyle.NONE
        ),
        // Wildlife stills
        photo(
            "lion_photo", "Lion", WallpaperCategory.WILDLIFE, R.drawable.wp_lion_photo,
            "A male lion resting on a track, Makalali Game Reserve.", MotionStyle.NONE
        ),
        photo(
            "cheetah_photo", "Cheetah", WallpaperCategory.WILDLIFE, R.drawable.wp_cheetah_photo,
            "A cheetah lying in tall grass.", MotionStyle.NONE, focusX = 0.55f
        ),
        photo(
            "zebra_photo", "Zebras", WallpaperCategory.WILDLIFE, R.drawable.wp_zebra_photo,
            "Plains zebras grazing in the Ngorongoro Conservation Area.", MotionStyle.NONE
        ),
        photo(
            "giraffe_photo", "Giraffes", WallpaperCategory.WILDLIFE, R.drawable.wp_giraffe_photo,
            "Three giraffes on the savanna under a blue sky.", MotionStyle.NONE, focusX = 0.40f
        ),
        photo(
            "leopard_photo", "Leopard", WallpaperCategory.WILDLIFE, R.drawable.wp_leopard_photo,
            "A young leopard in a tree, Kruger National Park.", MotionStyle.NONE, focusX = 0.60f
        ),
        photo(
            "toucan_photo", "Toco Toucan", WallpaperCategory.WILDLIFE, R.drawable.wp_toucan_photo,
            "A toco toucan on a branch, Encontro das Aguas State Park.", MotionStyle.NONE, focusX = 0.35f
        ),
        photo(
            "elephant_herd_photo", "Amboseli Elephants", WallpaperCategory.WILDLIFE, R.drawable.wp_elephant_herd_photo,
            "Elephants grazing below Kilimanjaro, Amboseli.", MotionStyle.NONE, focusX = 0.40f
        ),
        photo(
            "bald_eagle_photo", "Bald Eagle", WallpaperCategory.WILDLIFE, R.drawable.wp_bald_eagle_photo,
            "A bald eagle swooping over the water in Alaska.", MotionStyle.NONE
        ),
        photo(
            "red_fox_photo", "Red Fox", WallpaperCategory.WILDLIFE, R.drawable.wp_red_fox_photo,
            "A red fox in fresh snow, Rautas old-growth forest.", MotionStyle.NONE, focusX = 0.55f
        ),
        photo(
            "orangutan_photo", "Orangutan", WallpaperCategory.WILDLIFE, R.drawable.wp_orangutan_photo,
            "An orangutan by the water's edge.", MotionStyle.NONE, focusX = 0.60f
        )
    )

    fun getPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun resolveWallpaper(id: String?): WallpaperItem {
        if (id.isNullOrBlank()) return wallpapers.first()
        return wallpapers.firstOrNull { it.id == id } ?: wallpapers.first()
    }

    fun getWallpaperById(id: String): WallpaperItem? = wallpapers.firstOrNull { it.id == id }

    fun getWallpapersByCategory(category: WallpaperCategory?, live: Boolean? = null): List<WallpaperItem> {
        val base = wallpapers
            .filter { category == null || it.category == category }
            .filter { live == null || it.isLive == live }
        return base.sortedBy { if (it.isLive) 0 else 1 }
    }

    fun getActiveWallpaper(context: Context): WallpaperItem =
        resolveWallpaper(getPrefs(context).getString(KEY_ACTIVE_WALLPAPER_ID, DEFAULT_WALLPAPER_ID))

    fun setActiveWallpaper(context: Context, wallpaperId: String) {
        getPrefs(context).edit { putString(KEY_ACTIVE_WALLPAPER_ID, wallpaperId) }
    }

    fun getOpeningEffect(context: Context): OpeningEffect =
        OpeningEffect.fromId(getPrefs(context).getString(KEY_OPENING_EFFECT, null))

    fun setOpeningEffect(context: Context, effect: OpeningEffect) {
        getPrefs(context).edit { putString(KEY_OPENING_EFFECT, effect.id) }
    }

    fun getIntensity(context: Context): Float =
        getPrefs(context).getFloat(KEY_EFFECT_INTENSITY, DEFAULT_INTENSITY)
            .coerceIn(MIN_INTENSITY, MAX_INTENSITY)

    fun setIntensity(context: Context, value: Float) {
        getPrefs(context).edit {
            putFloat(KEY_EFFECT_INTENSITY, value.coerceIn(MIN_INTENSITY, MAX_INTENSITY))
        }
    }

    fun isDynamicMotionEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_DYNAMIC_MOTION_ENABLED, true)

    fun setDynamicMotionEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit { putBoolean(KEY_DYNAMIC_MOTION_ENABLED, enabled) }
    }

    fun isFoldEffectEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_FOLD_EFFECT_ENABLED, true)

    fun setFoldEffectEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit { putBoolean(KEY_FOLD_EFFECT_ENABLED, enabled) }
    }

    // Off matches the iPhone Duo: on the inner screen only the left half moves.
    fun isSymmetricInner(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_SYMMETRIC_INNER, false)

    fun setSymmetricInner(context: Context, enabled: Boolean) {
        getPrefs(context).edit { putBoolean(KEY_SYMMETRIC_INNER, enabled) }
    }

    /** The inner screen's effect covers both halves and clears from right to left. */
    fun isFullSwipe(context: Context): Boolean = getPrefs(context).getBoolean(KEY_FULL_SWIPE, true)

    fun setFullSwipe(context: Context, enabled: Boolean) {
        getPrefs(context).edit { putBoolean(KEY_FULL_SWIPE, enabled) }
    }

    /** Whether the first-run prompt for the effect over apps was answered with "Not now". */
    fun isOverAppsSetupSeen(context: Context): Boolean = getPrefs(context).getBoolean(KEY_OVER_APPS_SETUP_SEEN, false)

    fun setOverAppsSetupSeen(context: Context) {
        getPrefs(context).edit { putBoolean(KEY_OVER_APPS_SETUP_SEEN, true) }
    }

    fun isPauseOnSaver(context: Context): Boolean = getPrefs(context).getBoolean(KEY_PAUSE_ON_SAVER, true)

    fun setPauseOnSaver(context: Context, enabled: Boolean) {
        getPrefs(context).edit { putBoolean(KEY_PAUSE_ON_SAVER, enabled) }
    }

    // Holding the cover until Android's 90-degree switch is what makes the cover effect visible,
    // so it is built into the fold effect rather than offered as a separate choice.
    fun isCoverAwakeEnabled(context: Context): Boolean = isFoldEffectEnabled(context)

    /** Hinge angle at which the system last switched cover to inner, or NaN if never seen. */
    fun getMeasuredOpenSwitch(context: Context): Float =
        getPrefs(context).getFloat(KEY_MEASURED_OPEN_SWITCH, Float.NaN)

    /** Hinge angle at which the system last switched inner to cover, or NaN if never seen. */
    fun getMeasuredCloseSwitch(context: Context): Float =
        getPrefs(context).getFloat(KEY_MEASURED_CLOSE_SWITCH, Float.NaN)

    fun isPrivacyEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_PRIVACY_ENABLED, false)

    fun setPrivacyEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit { putBoolean(KEY_PRIVACY_ENABLED, enabled) }
    }

    fun getPrivacyMode(context: Context): com.lumifold.wallpaper.privacy.PrivacyMode =
        com.lumifold.wallpaper.privacy.PrivacyMode.fromKey(getPrefs(context).getString(KEY_PRIVACY_MODE, null))

    fun setPrivacyMode(context: Context, mode: com.lumifold.wallpaper.privacy.PrivacyMode) {
        getPrefs(context).edit { putString(KEY_PRIVACY_MODE, mode.key) }
    }

    fun getPrivacyScope(context: Context): String =
        getPrefs(context).getString(KEY_PRIVACY_SCOPE, "BOTH") ?: "BOTH"

    fun setPrivacyScope(context: Context, scope: String) {
        getPrefs(context).edit { putString(KEY_PRIVACY_SCOPE, scope) }
    }

    fun getPrivacySensitivity(context: Context): String =
        getPrefs(context).getString(KEY_PRIVACY_SENSITIVITY, "NORMAL") ?: "NORMAL"

    fun setPrivacySensitivity(context: Context, sensitivity: String) {
        getPrefs(context).edit { putString(KEY_PRIVACY_SENSITIVITY, sensitivity) }
    }

    /** Continuous privacy sensitivity in `0f..1f` (`0f` = gentle/wide, `1f` = strong/tight, default `0.5f`). */
    fun getPrivacySensitivityLevel(context: Context): Float {
        val prefs = getPrefs(context)
        if (prefs.contains(KEY_PRIVACY_SENSITIVITY_LEVEL)) {
            return prefs.getFloat(KEY_PRIVACY_SENSITIVITY_LEVEL, 0.5f).coerceIn(0f, 1f)
        }
        return when (getPrivacySensitivity(context)) {
            "NARROW" -> 0.85f
            "WIDE" -> 0.20f
            else -> 0.50f
        }
    }

    fun setPrivacySensitivityLevel(context: Context, level: Float) {
        getPrefs(context).edit { putFloat(KEY_PRIVACY_SENSITIVITY_LEVEL, level.coerceIn(0f, 1f)) }
    }

    fun getPrivacyHideDelayMs(context: Context): Long =
        getPrefs(context).getLong(KEY_PRIVACY_HIDE_DELAY_MS, com.lumifold.wallpaper.privacy.PrivacyConfig.HIDE_DELAY_MS)
            .coerceIn(200L, 1000L)

    fun setPrivacyHideDelayMs(context: Context, delayMs: Long) {
        getPrefs(context).edit { putLong(KEY_PRIVACY_HIDE_DELAY_MS, delayMs.coerceIn(200L, 1000L)) }
    }

    fun isPrivacyHideOnOnlooker(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_PRIVACY_HIDE_ON_ONLOOKER, true)

    fun setPrivacyHideOnOnlooker(context: Context, enabled: Boolean) {
        getPrefs(context).edit { putBoolean(KEY_PRIVACY_HIDE_ON_ONLOOKER, enabled) }
    }

    fun getPrivacyCalibration(context: Context, inner: Boolean): Pair<Float, Float> {
        val prefs = getPrefs(context)
        return if (inner) {
            prefs.getFloat(KEY_PRIVACY_CAL_YAW_INNER, 0f) to prefs.getFloat(KEY_PRIVACY_CAL_PITCH_INNER, 0f)
        } else {
            prefs.getFloat(KEY_PRIVACY_CAL_YAW_COVER, 0f) to prefs.getFloat(KEY_PRIVACY_CAL_PITCH_COVER, 0f)
        }
    }

    fun setPrivacyCalibration(context: Context, inner: Boolean, yawDeg: Float, pitchDeg: Float) {
        getPrefs(context).edit {
            if (inner) {
                putFloat(KEY_PRIVACY_CAL_YAW_INNER, yawDeg)
                putFloat(KEY_PRIVACY_CAL_PITCH_INNER, pitchDeg)
            } else {
                putFloat(KEY_PRIVACY_CAL_YAW_COVER, yawDeg)
                putFloat(KEY_PRIVACY_CAL_PITCH_COVER, pitchDeg)
            }
        }
    }

    fun resetPrivacyCalibration(context: Context) {
        getPrefs(context).edit {
            remove(KEY_PRIVACY_CAL_YAW_INNER)
            remove(KEY_PRIVACY_CAL_PITCH_INNER)
            remove(KEY_PRIVACY_CAL_YAW_COVER)
            remove(KEY_PRIVACY_CAL_PITCH_COVER)
        }
    }

    fun isPrivacyFirstUseSeen(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_PRIVACY_FIRST_USE_SEEN, false)

    fun setPrivacyFirstUseSeen(context: Context) {
        getPrefs(context).edit { putBoolean(KEY_PRIVACY_FIRST_USE_SEEN, true) }
    }

    fun buildPrivacyConfig(context: Context): com.lumifold.wallpaper.privacy.PrivacyConfig {
        val (clearAngle, fullAngle) = privacyTiltAngles(context)
        val (yawInner, pitchInner) = getPrivacyCalibration(context, inner = true)
        val (yawCover, pitchCover) = getPrivacyCalibration(context, inner = false)
        return com.lumifold.wallpaper.privacy.PrivacyConfig(
            yawHalfAngleDeg = clearAngle,
            pitchHalfAngleDeg = clearAngle,
            fullDimAngleDeg = fullAngle,
            centerYawInnerDeg = yawInner,
            centerPitchInnerDeg = pitchInner,
            centerYawCoverDeg = yawCover,
            centerPitchCoverDeg = pitchCover,
            hideDelayMs = getPrivacyHideDelayMs(context),
            hideOnOnlooker = isPrivacyHideOnOnlooker(context)
        )
    }

    /** Maps continuous sensitivity (`0f` gentle .. `1f` strong) to `(clearDeg, fullDimDeg)`. */
    fun privacyAnglesForLevel(level: Float): Pair<Float, Float> {
        val s = level.coerceIn(0f, 1f)
        // 0% -> (45 deg clear, 60 deg full dark); 50% -> (30 deg, 45 deg); 100% -> (15 deg, 30 deg).
        val clearDeg = 45f - s * 30f
        val fullDeg = 60f - s * 30f
        return clearDeg to fullDeg
    }

    /** Maps the stored sensitivity preference to `(clearDeg, fullDimDeg)`. */
    fun privacyTiltAngles(context: Context): Pair<Float, Float> =
        privacyAnglesForLevel(getPrivacySensitivityLevel(context))
}
