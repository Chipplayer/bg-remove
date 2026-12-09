package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val RemoverColorScheme = lightColorScheme(
    primary = LeafGreen,
    onPrimary = PureWhite,
    secondary = CharcoalButton,
    onSecondary = PureWhite,
    background = PureWhite,
    onBackground = InkBlack,
    surface = PureWhite,
    onSurface = InkBlack,
    surfaceVariant = ProgressTrackGrey,
    onSurfaceVariant = MutedCaptionGrey,
    outline = BorderHairline,
    error = ErrorRed,
    onError = PureWhite,
)

@Composable
fun InstantBgRemoverTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = RemoverColorScheme,
        typography = AppTypography,
        content = content,
    )
}
