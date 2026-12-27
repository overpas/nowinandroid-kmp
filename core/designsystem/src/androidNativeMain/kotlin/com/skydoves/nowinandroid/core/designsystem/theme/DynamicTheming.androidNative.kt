/*
 * Designed and developed by 2026 skydoves (Jaewoong Eum)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package com.skydoves.nowinandroid.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.internal.AndroidJni

actual fun supportsDynamicTheming() = AndroidJni.sdkVersion >= 31

private fun systemColor(name: String): Int? = AndroidJni.withEnv {
    val resources = call(application, "getResources", "()Landroid/content/res/Resources;")
    val id =
        int(
            resources,
            "getIdentifier",
            "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)I",
            name,
            "color",
            "android",
        )
    if (id == 0) null else int(application, "getColor", "(I)I", id)
}

/** Android 14 exposes named Material roles. On 12 and 13 use the corresponding system tones. */
@Composable
actual fun dynamicNiaColorScheme(darkTheme: Boolean): ColorScheme {
    return remember(darkTheme) {
        val scheme = if (darkTheme) darkColorScheme() else lightColorScheme()
        val mode = if (darkTheme) "dark" else "light"
        fun role(name: String, palette: String, light: Int, dark: Int, fallback: Color): Color {
            val direct = if (AndroidJni.sdkVersion >= 34) systemColor("system_${name}_$mode") else null
            val tone = if (darkTheme) dark else light
            val value = direct ?: systemColor("system_${palette}_$tone")
            return value?.let { Color(it) } ?: fallback
        }
        scheme.copy(
            primary = role("primary", "accent1", 600, 200, scheme.primary),
            onPrimary = role("on_primary", "accent1", 0, 800, scheme.onPrimary),
            primaryContainer = role("primary_container", "accent1", 100, 700, scheme.primaryContainer),
            onPrimaryContainer = role("on_primary_container", "accent1", 900, 100, scheme.onPrimaryContainer),
            secondary = role("secondary", "accent2", 600, 200, scheme.secondary),
            onSecondary = role("on_secondary", "accent2", 0, 800, scheme.onSecondary),
            secondaryContainer = role("secondary_container", "accent2", 100, 700, scheme.secondaryContainer),
            onSecondaryContainer = role("on_secondary_container", "accent2", 900, 100, scheme.onSecondaryContainer),
            tertiary = role("tertiary", "accent3", 600, 200, scheme.tertiary),
            onTertiary = role("on_tertiary", "accent3", 0, 800, scheme.onTertiary),
            tertiaryContainer = role("tertiary_container", "accent3", 100, 700, scheme.tertiaryContainer),
            onTertiaryContainer = role("on_tertiary_container", "accent3", 900, 100, scheme.onTertiaryContainer),
            background = role("background", "neutral1", 10, 900, scheme.background),
            onBackground = role("on_background", "neutral1", 900, 100, scheme.onBackground),
            surface = role("surface", "neutral1", 10, 900, scheme.surface),
            onSurface = role("on_surface", "neutral1", 900, 100, scheme.onSurface),
            surfaceVariant = role("surface_variant", "neutral2", 100, 700, scheme.surfaceVariant),
            onSurfaceVariant = role("on_surface_variant", "neutral2", 700, 200, scheme.onSurfaceVariant),
            surfaceContainer = role("surface_container", "neutral1", 50, 900, scheme.surfaceContainer),
            surfaceContainerHigh = role("surface_container_high", "neutral1", 100, 800, scheme.surfaceContainerHigh),
            surfaceContainerHighest = role(
                "surface_container_highest",
                "neutral1",
                100,
                800,
                scheme.surfaceContainerHighest,
            ),
            surfaceTint = role("primary", "accent1", 600, 200, scheme.surfaceTint),
            outline = role("outline", "neutral2", 500, 400, scheme.outline),
            outlineVariant = role("outline_variant", "neutral2", 200, 700, scheme.outlineVariant),
        )
    }
}
