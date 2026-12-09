package com.example.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ads.NonIntrusiveAdBanner
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CharcoalButton
import com.example.ui.theme.CheckerDark
import com.example.ui.theme.CheckerLight
import com.example.ui.theme.InkBlack
import com.example.ui.theme.LeafGreen
import com.example.ui.theme.MerriweatherFontFamily
import com.example.ui.theme.MutedCaptionGrey
import com.example.ui.theme.OpenSansFontFamily
import com.example.ui.theme.ProgressTrackGrey
import com.example.ui.theme.PureWhite

@Composable
fun RemoverAppScreen(
    uiState: RemoverUiState,
    snackbarHostState: SnackbarHostState,
    onPickImageClick: () -> Unit,
    onCancelProcessing: () -> Unit,
    onReturnToWelcome: () -> Unit,
    onTogglePreviewMode: (PreviewMode) -> Unit,
    onDownloadClick: () -> Unit,
    onShareClick: () -> Unit,
    onDismissError: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
        ) {
            when (uiState) {
                is RemoverUiState.Welcome -> WelcomeScreen(
                    errorMessage = uiState.errorMessage,
                    onPickImageClick = {
                        onDismissError()
                        onPickImageClick()
                    },
                )

                is RemoverUiState.Processing -> ProcessingScreen(
                    progress = uiState.progress,
                    onCancel = onCancelProcessing,
                )

                is RemoverUiState.Result -> ResultScreen(
                    state = uiState,
                    onPickImageClick = onPickImageClick,
                    onReturnToWelcome = onReturnToWelcome,
                    onTogglePreviewMode = onTogglePreviewMode,
                    onDownloadClick = onDownloadClick,
                    onShareClick = onShareClick,
                )
            }
        }
    }
}

@Composable
fun WelcomeScreen(
    errorMessage: String?,
    onPickImageClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            OfficialBrandingLogo(
                modifier = Modifier
                    .size(176.dp)
                    .testTag("app_logo"),
            )

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "${stringResource(R.string.title_instant_bg)}\n${stringResource(R.string.title_remover)}",
                style = MaterialTheme.typography.displayMedium,
                color = InkBlack,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("welcome_title"),
            )

            Spacer(modifier = Modifier.height(22.dp))

            PromptWithCurvedArrow()

            Spacer(modifier = Modifier.height(8.dp))

            ChooseFilesButton(
                onClick = onPickImageClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("choose_files_button"),
            )

            Spacer(modifier = Modifier.height(18.dp))

            PrivacyCaption()

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("welcome_error_text"),
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }

        NonIntrusiveAdBanner(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun ProcessingScreen(
    progress: Float,
    onCancel: () -> Unit,
) {
    BackHandler(onBack = onCancel)

    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0.08f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "processingProgress",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            OfficialBrandingLogo(
                modifier = Modifier
                    .size(176.dp)
                    .testTag("processing_logo"),
            )

            Spacer(modifier = Modifier.height(34.dp))

            Text(
                text = stringResource(R.string.status_removing),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 21.sp,
                    fontStyle = FontStyle.Italic,
                ),
                color = InkBlack,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("removing_status_text"),
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Chunky rounded pill progress bar matching Screenshot 2
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .widthIn(max = 360.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(50))
                    .background(ProgressTrackGrey)
                    .testTag("processing_progress_bar"),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .clip(RoundedCornerShape(50))
                        .background(LeafGreen),
                )
            }
        }

        NonIntrusiveAdBanner(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun ResultScreen(
    state: RemoverUiState.Result,
    onPickImageClick: () -> Unit,
    onReturnToWelcome: () -> Unit,
    onTogglePreviewMode: (PreviewMode) -> Unit,
    onDownloadClick: () -> Unit,
    onShareClick: () -> Unit,
) {
    BackHandler(onBack = onReturnToWelcome)

    var isHoldingOriginal by remember { mutableStateOf(false) }
    val effectiveMode = if (isHoldingOriginal) PreviewMode.ORIGINAL else state.previewMode

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            PromptWithCurvedArrow()

            Spacer(modifier = Modifier.height(4.dp))

            ChooseFilesButton(
                onClick = onPickImageClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("choose_files_again_button"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            PrivacyCaption()

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "1. ${state.fileName}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = InkBlack,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .testTag("result_file_name"),
                )

                PreviewModeToggle(
                    selectedMode = effectiveMode,
                    onSelectMode = onTogglePreviewMode,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            ImagePreviewCard(
                originalBitmap = state.originalBitmap,
                processedBitmap = state.processedBitmap,
                previewMode = effectiveMode,
                onPressHoldOriginal = { holding -> isHoldingOriginal = holding },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 300.dp)
                    .testTag("result_preview_card"),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onDownloadClick,
                    enabled = !state.isSaving,
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LeafGreen,
                        contentColor = PureWhite,
                        disabledContainerColor = LeafGreen.copy(alpha = 0.7f),
                        disabledContentColor = PureWhite,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("download_button"),
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            color = PureWhite,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            if (state.savedUri != null) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .size(22.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.btn_download),
                                fontFamily = MerriweatherFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 27.sp,
                                color = PureWhite,
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onShareClick,
                    enabled = !state.isPreparingShare,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = CharcoalButton,
                        contentColor = PureWhite,
                    ),
                    modifier = Modifier
                        .size(64.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(CharcoalButton)
                        .testTag("share_button"),
                ) {
                    if (state.isPreparingShare) {
                        CircularProgressIndicator(
                            color = PureWhite,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.cd_share_image),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }

        NonIntrusiveAdBanner(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun OfficialBrandingLogo(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.app_logo),
        contentDescription = stringResource(R.string.cd_app_logo),
        contentScale = ContentScale.Fit,
        modifier = modifier.aspectRatio(1f),
    )
}

@Composable
private fun ChooseFilesButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = CharcoalButton,
            contentColor = PureWhite,
        ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        modifier = modifier
            .height(66.dp)
            .minimumInteractiveComponentSize(),
    ) {
        Text(
            text = stringResource(R.string.btn_choose_files),
            fontFamily = MerriweatherFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 27.sp,
            color = PureWhite,
            maxLines = 1,
        )
    }
}

@Composable
private fun PrivacyCaption() {
    Text(
        text = stringResource(R.string.privacy_caption),
        fontFamily = OpenSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = MutedCaptionGrey,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PromptWithCurvedArrow() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Text(
            text = stringResource(R.string.prompt_choose_files),
            fontFamily = OpenSansFontFamily,
            fontWeight = FontWeight.Normal,
            fontStyle = FontStyle.Italic,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            color = InkBlack,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )

        // Hand-drawn curved arrow starting to the right of "background." and looping to "Choose Files"
        Canvas(
            modifier = Modifier.fillMaxSize(),
        ) {
            val w = size.width
            val h = size.height
            val startX = w * 0.67f
            val startY = h * 0.44f
            val endX = w * 0.81f
            val endY = h * 0.92f

            val strokePx = 2.dp.toPx()
            val arrowPath = Path().apply {
                moveTo(startX, startY)
                cubicTo(
                    w * 0.93f,
                    startY - h * 0.02f,
                    w * 0.96f,
                    h * 0.64f,
                    endX,
                    endY,
                )
            }
            drawPath(
                path = arrowPath,
                color = InkBlack,
                style = Stroke(
                    width = strokePx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )

            // Open V arrowhead pointing down-left at (endX, endY)
            val headLen = 9.dp.toPx()
            val headPath = Path().apply {
                moveTo(endX + headLen * 0.25f, endY - headLen * 0.95f)
                lineTo(endX, endY)
                lineTo(endX + headLen * 0.95f, endY - headLen * 0.12f)
            }
            drawPath(
                path = headPath,
                color = InkBlack,
                style = Stroke(
                    width = strokePx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

@Composable
private fun PreviewModeToggle(
    selectedMode: PreviewMode,
    onSelectMode: (PreviewMode) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = PureWhite,
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier.testTag("preview_mode_toggle"),
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TogglePill(
                label = stringResource(R.string.label_cutout),
                selected = selectedMode == PreviewMode.CUTOUT,
                onClick = { onSelectMode(PreviewMode.CUTOUT) },
                modifier = Modifier.testTag("toggle_cutout"),
            )
            TogglePill(
                label = stringResource(R.string.label_original),
                selected = selectedMode == PreviewMode.ORIGINAL,
                onClick = { onSelectMode(PreviewMode.ORIGINAL) },
                modifier = Modifier.testTag("toggle_original"),
            )
        }
    }
}

@Composable
private fun TogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) CharcoalButton else PureWhite)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) PureWhite else MutedCaptionGrey,
        )
    }
}

@Composable
private fun ImagePreviewCard(
    originalBitmap: Bitmap,
    processedBitmap: Bitmap,
    previewMode: PreviewMode,
    onPressHoldOriginal: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeBitmap = if (previewMode == PreviewMode.CUTOUT) processedBitmap else originalBitmap
    val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
    val contentDesc = if (previewMode == PreviewMode.CUTOUT) {
        stringResource(R.string.cd_processed_preview)
    } else {
        stringResource(R.string.cd_original_preview)
    }

    val aspect = (activeBitmap.width.toFloat() / activeBitmap.height.coerceAtLeast(1).toFloat())
        .coerceIn(0.75f, 1.45f)

    Box(
        modifier = modifier
            .aspectRatio(aspect, matchHeightConstraintsFirst = true)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onPressHoldOriginal(true)
                        tryAwaitRelease()
                        onPressHoldOriginal(false)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (previewMode == PreviewMode.CUTOUT) {
            CheckerboardBackground(modifier = Modifier.fillMaxSize())
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PureWhite),
            )
        }

        Image(
            bitmap = imageBitmap,
            contentDescription = contentDesc,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun CheckerboardBackground(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val tileSize = 12.dp.toPx()
        val cols = (size.width / tileSize).toInt() + 1
        val rows = (size.height / tileSize).toInt() + 1
        for (row in 0..rows) {
            for (col in 0..cols) {
                val isLight = (row + col) % 2 == 0
                drawRect(
                    color = if (isLight) CheckerLight else CheckerDark,
                    topLeft = Offset(col * tileSize, row * tileSize),
                    size = Size(tileSize, tileSize),
                )
            }
        }
    }
}
