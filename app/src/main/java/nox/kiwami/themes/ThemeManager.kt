package nox.kiwami.themes

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import nox.kiwami.R
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions


class ThemeManager(private val context: Activity) {
    private var source = java.lang.ref.WeakReference<Bitmap>(null)
    private var generation = 0
    private var amoled = false
    private var wrapped: Context? = null

    internal fun clearDetailContext() {
        source.clear()
        wrapped = null
    }

    internal fun detailContext(image: Bitmap): Context {
        if (!PrefManager.getVal<Boolean>(PrefName.UseSourceTheme) || !DynamicColors.isDynamicColorAvailable() ||
            image.isRecycled) return context
        val oled = PrefManager.getVal<Boolean>(PrefName.UseOLED) && isDarkThemeActive(context)
        if (source.get() === image && generation == image.generationId && oled == amoled) {
            wrapped?.let { return it }
        }
        val scale = minOf(1f, 100f / maxOf(image.width, image.height))
        val small = Bitmap.createScaledBitmap(image, (image.width * scale).toInt().coerceAtLeast(1),
            (image.height * scale).toInt().coerceAtLeast(1), true)
        val options = DynamicColorsOptions.Builder().setContentBasedSource(small)
        if (oled) options.setThemeOverlay(R.style.AppTheme_Amoled)
        return DynamicColors.wrapContextIfAvailable(context, options.build()).also {
            source = java.lang.ref.WeakReference(image)
            generation = image.generationId
            amoled = oled
            wrapped = it
        }
    }

    fun applyTheme(fromImage: Bitmap? = null) {
        val useOLED = PrefManager.getVal(PrefName.UseOLED) && isDarkThemeActive(context)
        val useCustomTheme: Boolean = PrefManager.getVal(PrefName.UseCustomTheme)
        val customTheme: Int = PrefManager.getVal(PrefName.CustomThemeInt)
        val useSource: Boolean = PrefManager.getVal(PrefName.UseSourceTheme)
        val useMaterial: Boolean = PrefManager.getVal(PrefName.UseMaterialYou)
        if (useSource) {
            val returnedEarly = applyDynamicColors(
                useMaterial,
                context,
                useOLED,
                fromImage,
                useCustom = if (useCustomTheme) customTheme else null
            )
            if (!returnedEarly) return
        } else if (useCustomTheme) {
            val returnedEarly =
                applyDynamicColors(useMaterial, context, useOLED, useCustom = customTheme)
            if (!returnedEarly) return
        } else {
            val returnedEarly = applyDynamicColors(useMaterial, context, useOLED, useCustom = null)
            if (!returnedEarly) return
        }
        val theme: String = PrefManager.getVal(PrefName.Theme)

        val themeToApply = paletteStyle(theme, useOLED)

        val window = context.window
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            @Suppress("DEPRECATION")
            window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = 0x00000000
        context.setTheme(themeToApply)
        val useSystemFont = PrefManager.getVal<Boolean>(PrefName.UseSystemFont)
        if (useSystemFont) {
            context.theme.applyStyle(R.style.ThemeOverlay_Kiwami_SystemFont, true)
        }
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
    }

    fun setWindowFlag(activity: Activity, bits: Int, on: Boolean) {
        val win: Window = activity.window
        val winParams: WindowManager.LayoutParams = win.attributes
        if (on) {
            winParams.flags = winParams.flags or bits
        } else {
            winParams.flags = winParams.flags and bits.inv()
        }
        win.attributes = winParams
    }

    private fun applyDynamicColors(
        useMaterialYou: Boolean,
        context: Context,
        useOLED: Boolean,
        bitmap: Bitmap? = null,
        useCustom: Int? = null
    ): Boolean {
        val builder = DynamicColorsOptions.Builder()
        var needMaterial = true

        if (bitmap != null) {
            builder.setContentBasedSource(bitmap)
            needMaterial = false
        } else if (useCustom != null) {
            builder.setContentBasedSource(useCustom)
            needMaterial = false
        }

        if (useOLED) {
            builder.setThemeOverlay(R.style.AppTheme_Amoled)
        }
        val useSystemFont = PrefManager.getVal<Boolean>(PrefName.UseSystemFont)
        if (useSystemFont) {
            builder.setThemeOverlay(R.style.ThemeOverlay_Kiwami_SystemFont)
        }
        if (needMaterial && !useMaterialYou) return true

        val options = builder.build()

        val activity = context as Activity
        DynamicColors.applyToActivityIfAvailable(activity, options)

        if (useOLED) {
            val options2 = DynamicColorsOptions.Builder()
                .setThemeOverlay(R.style.AppTheme_Amoled)
                .build()
            DynamicColors.applyToActivityIfAvailable(activity, options2)
        }
        if (useSystemFont) {
            val optionsFont = DynamicColorsOptions.Builder()
                .setThemeOverlay(R.style.ThemeOverlay_Kiwami_SystemFont)
                .build()
            DynamicColors.applyToActivityIfAvailable(activity, optionsFont)
        }

        return false
    }

    private fun isDarkThemeActive(context: Context): Boolean {
        return when (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
            Configuration.UI_MODE_NIGHT_YES -> true
            Configuration.UI_MODE_NIGHT_NO -> false
            Configuration.UI_MODE_NIGHT_UNDEFINED -> false
            else -> false
        }
    }


    companion object {
        internal fun paletteStyle(theme: String, useOLED: Boolean): Int = when (theme) {
            "MIDNIGHT_BLUE" -> if (useOLED) R.style.Theme_Kiwami_MidnightBlueOLED else R.style.Theme_Kiwami_MidnightBlue
            "FOREST_MOSS" -> if (useOLED) R.style.Theme_Kiwami_ForestMossOLED else R.style.Theme_Kiwami_ForestMoss
            "VIOLET_DUSK" -> if (useOLED) R.style.Theme_Kiwami_VioletDuskOLED else R.style.Theme_Kiwami_VioletDusk
            "ROSE_QUARTZ" -> if (useOLED) R.style.Theme_Kiwami_RoseQuartzOLED else R.style.Theme_Kiwami_RoseQuartz
            "GOLDEN_HONEY" -> if (useOLED) R.style.Theme_Kiwami_GoldenHoneyOLED else R.style.Theme_Kiwami_GoldenHoney
            "SUNLIT_TERRACOTTA", "SAIKOU" ->
                if (useOLED) R.style.Theme_Kiwami_SunlitTerracottaOLED else R.style.Theme_Kiwami_SunlitTerracotta
            "CRIMSON_EMBER" -> if (useOLED) R.style.Theme_Kiwami_CrimsonEmberOLED else R.style.Theme_Kiwami_CrimsonEmber
            "LILAC_MIST" -> if (useOLED) R.style.Theme_Kiwami_LilacMistOLED else R.style.Theme_Kiwami_LilacMist
            "DEEP_LAGOON" -> if (useOLED) R.style.Theme_Kiwami_DeepLagoonOLED else R.style.Theme_Kiwami_DeepLagoon
            "PEARL" -> if (useOLED) R.style.Theme_Kiwami_PearlOLED else R.style.Theme_Kiwami_Pearl
            else ->
                if (useOLED) R.style.Theme_Kiwami_SunlitTerracottaOLED else R.style.Theme_Kiwami_SunlitTerracotta
        }

        enum class Theme(
            val theme: String,
            val label: String = theme.substring(0, 1) + theme.substring(1).lowercase()
        ) {
            SUNLIT_TERRACOTTA("SUNLIT_TERRACOTTA", "Sunlit Terracotta"),
            MIDNIGHT_BLUE("MIDNIGHT_BLUE", "Midnight Blue"),
            DEEP_LAGOON("DEEP_LAGOON", "Deep Lagoon"),
            FOREST_MOSS("FOREST_MOSS", "Forest Moss"),
            VIOLET_DUSK("VIOLET_DUSK", "Violet Dusk"),
            LILAC_MIST("LILAC_MIST", "Lilac Mist"),
            ROSE_QUARTZ("ROSE_QUARTZ", "Rose Quartz"),
            CRIMSON_EMBER("CRIMSON_EMBER", "Crimson Ember"),
            GOLDEN_HONEY("GOLDEN_HONEY", "Golden Honey"),
            PEARL("PEARL", "Pearl");

            companion object {
                fun fromString(value: String): Theme {
                    if (value == "SAIKOU") return SUNLIT_TERRACOTTA
                    return entries.find { it.theme == value } ?: SUNLIT_TERRACOTTA
                }
            }
        }
    }
}
