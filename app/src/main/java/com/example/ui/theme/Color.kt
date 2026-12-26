package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Editorial Botanical Teal (Primary)
val FolioTealLight = Color(0xFF0D5F66)
val FolioOnTealLight = Color(0xFFFFFFFF)
val FolioTealContainerLight = Color(0xFFB3EAEF)
val FolioOnTealContainerLight = Color(0xFF002022)

// Warm Ochre Amber (Secondary)
val FolioAmberLight = Color(0xFF9E5D12)
val FolioOnAmberLight = Color(0xFFFFFFFF)
val FolioAmberContainerLight = Color(0xFFFFDCC0)
val FolioOnAmberContainerLight = Color(0xFF331900)

// Berry Plum (Tertiary)
val FolioPlumLight = Color(0xFF7D3B63)
val FolioOnPlumLight = Color(0xFFFFFFFF)
val FolioPlumContainerLight = Color(0xFFFFD8EC)
val FolioOnPlumContainerLight = Color(0xFF311026)

// Warm Parchment Surfaces (Light)
val FolioBackgroundLight = Color(0xFFFAF7F2)
val FolioOnBackgroundLight = Color(0xFF191C1C)
val FolioSurfaceLight = Color(0xFFFAF7F2)
val FolioOnSurfaceLight = Color(0xFF191C1C)
val FolioSurfaceVariantLight = Color(0xFFDEE5E4)
val FolioOnSurfaceVariantLight = Color(0xFF404849)
val FolioSurfaceContainerLowestLight = Color(0xFFFFFFFF)
val FolioSurfaceContainerLowLight = Color(0xFFF4F0EA)
val FolioSurfaceContainerLight = Color(0xFFEEEAE3)
val FolioSurfaceContainerHighLight = Color(0xFFE8E4DC)
val FolioSurfaceContainerHighestLight = Color(0xFFE2DDD5)
val FolioOutlineLight = Color(0xFF707879)
val FolioOutlineVariantLight = Color(0xFFC0C8C8)

// Dark Theme Tokens
val FolioTealDark = Color(0xFF83D3DA)
val FolioOnTealDark = Color(0xFF00373B)
val FolioTealContainerDark = Color(0xFF004F55)
val FolioOnTealContainerDark = Color(0xFFB3EAEF)

val FolioAmberDark = Color(0xFFFFB870)
val FolioOnAmberDark = Color(0xFF4E2600)
val FolioAmberContainerDark = Color(0xFF6F3900)
val FolioOnAmberContainerDark = Color(0xFFFFDCC0)

val FolioPlumDark = Color(0xFFF1B2D7)
val FolioOnPlumDark = Color(0xFF4B1539)
val FolioPlumContainerDark = Color(0xFF63284C)
val FolioOnPlumContainerDark = Color(0xFFFFD8EC)

val FolioBackgroundDark = Color(0xFF111516)
val FolioOnBackgroundDark = Color(0xFFE0E5E4)
val FolioSurfaceDark = Color(0xFF111516)
val FolioOnSurfaceDark = Color(0xFFE0E5E4)
val FolioSurfaceVariantDark = Color(0xFF3F4849)
val FolioOnSurfaceVariantDark = Color(0xFFBFC8C9)
val FolioSurfaceContainerLowestDark = Color(0xFF0C1010)
val FolioSurfaceContainerLowDark = Color(0xFF181D1E)
val FolioSurfaceContainerDark = Color(0xFF1C2122)
val FolioSurfaceContainerHighDark = Color(0xFF262C2D)
val FolioSurfaceContainerHighestDark = Color(0xFF313738)
val FolioOutlineDark = Color(0xFF899293)
val FolioOutlineVariantDark = Color(0xFF3F4849)

@Immutable
data class FolioChartColors(
    val teal: Color,
    val amber: Color,
    val plum: Color,
    val sage: Color,
    val coral: Color,
    val slate: Color,
    val starGold: Color,
    val coverPalette: List<Color>
)

val LightFolioChartColors = FolioChartColors(
    teal = Color(0xFF0D5F66),
    amber = Color(0xFFC87A24),
    plum = Color(0xFF8C416E),
    sage = Color(0xFF3B7A57),
    coral = Color(0xFFC4554D),
    slate = Color(0xFF4A667E),
    starGold = Color(0xFFD98A1C),
    coverPalette = listOf(
        Color(0xFF145C63),
        Color(0xFF7B3E65),
        Color(0xFF9E5D12),
        Color(0xFF2F5E4E),
        Color(0xFF3E4E6E),
        Color(0xFF8C3B3B)
    )
)

val DarkFolioChartColors = FolioChartColors(
    teal = Color(0xFF6CCAD2),
    amber = Color(0xFFEBB065),
    plum = Color(0xFFE09AC3),
    sage = Color(0xFF80C79E),
    coral = Color(0xFFEB9088),
    slate = Color(0xFF97B8D4),
    starGold = Color(0xFFF5B84B),
    coverPalette = listOf(
        Color(0xFF1B5A61),
        Color(0xFF663455),
        Color(0xFF7A4B16),
        Color(0xFF295244),
        Color(0xFF344563),
        Color(0xFF6E3030)
    )
)

val LocalFolioChartColors = staticCompositionLocalOf { LightFolioChartColors }
