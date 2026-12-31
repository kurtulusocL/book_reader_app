package com.kurtulusocl.bookreader.ui.theme

import androidx.annotation.ColorRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.colorResource
import com.kurtulusocl.bookreader.R

/**
 * The app's colors, all from res/values/colors.xml: the `brand_*` set for light and the `brand_dark_*` set
 * for dark. [dark] is chosen by the app (see the theme setting), not by the resource folder.
 */
@Composable
fun appColorScheme(dark: Boolean): ColorScheme {
    @Composable
    fun pick(@ColorRes light: Int, @ColorRes darkRes: Int) = colorResource(if (dark) darkRes else light)

    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = pick(R.color.brand_primary, R.color.brand_dark_primary),
        onPrimary = pick(R.color.brand_on_primary, R.color.brand_dark_on_primary),
        primaryContainer = pick(R.color.brand_primary_container, R.color.brand_dark_primary_container),
        onPrimaryContainer = pick(R.color.brand_on_primary_container, R.color.brand_dark_on_primary_container),
        secondary = pick(R.color.brand_secondary, R.color.brand_dark_secondary),
        onSecondary = pick(R.color.brand_on_secondary, R.color.brand_dark_on_secondary),
        secondaryContainer = pick(R.color.brand_secondary_container, R.color.brand_dark_secondary_container),
        onSecondaryContainer = pick(R.color.brand_on_secondary_container, R.color.brand_dark_on_secondary_container),
        tertiary = pick(R.color.brand_tertiary, R.color.brand_dark_tertiary),
        onTertiary = pick(R.color.brand_on_tertiary, R.color.brand_dark_on_tertiary),
        tertiaryContainer = pick(R.color.brand_tertiary_container, R.color.brand_dark_tertiary_container),
        onTertiaryContainer = pick(R.color.brand_on_tertiary_container, R.color.brand_dark_on_tertiary_container),
        background = pick(R.color.brand_background, R.color.brand_dark_background),
        onBackground = pick(R.color.brand_on_background, R.color.brand_dark_on_background),
        surface = pick(R.color.brand_surface, R.color.brand_dark_surface),
        onSurface = pick(R.color.brand_on_surface, R.color.brand_dark_on_surface),
        surfaceVariant = pick(R.color.brand_surface_variant, R.color.brand_dark_surface_variant),
        onSurfaceVariant = pick(R.color.brand_on_surface_variant, R.color.brand_dark_on_surface_variant),
        outline = pick(R.color.brand_outline, R.color.brand_dark_outline),
        outlineVariant = pick(R.color.brand_outline_variant, R.color.brand_dark_outline_variant),
        surfaceContainer = pick(R.color.brand_surface_container, R.color.brand_dark_surface_container),
        surfaceContainerHigh = pick(R.color.brand_surface_container_high, R.color.brand_dark_surface_container_high),
        error = pick(R.color.brand_error, R.color.brand_dark_error),
        onError = pick(R.color.brand_on_error, R.color.brand_dark_on_error),
        errorContainer = pick(R.color.brand_error_container, R.color.brand_dark_error_container),
        onErrorContainer = pick(R.color.brand_on_error_container, R.color.brand_dark_on_error_container),
    )
}
