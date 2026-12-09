package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.image.BitmapUtils
import com.example.ui.PreviewMode
import com.example.ui.RemoverAppScreen
import com.example.ui.RemoverUiState
import com.example.ui.theme.InstantBgRemoverTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `app name matches Instant BG Remover`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Instant BG Remover", context.getString(R.string.app_name))
    }

    @Test
    fun `calculateInSampleSize safely downsamples large images`() {
        val sampleSize = BitmapUtils.calculateInSampleSize(width = 8000, height = 6000, maxDimension = 2048)
        assertTrue(sampleSize >= 2)
    }

    @Test
    fun `applySoftAlphaMask and PNG compression preserve genuine transparent alpha channel`() {
        val width = 4
        val height = 4
        val source = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(30, 144, 255))

        // Top 2 rows background (0.0), bottom 2 rows foreground (1.0)
        val mask = FloatArray(width * height) { idx ->
            if (idx < 8) 0.0f else 1.0f
        }

        val cutout = BitmapUtils.applySoftAlphaMask(source, mask, width, height)
        assertTrue(cutout.hasAlpha())

        val stream = ByteArrayOutputStream()
        assertTrue(cutout.compress(Bitmap.CompressFormat.PNG, 100, stream))
        val pngBytes = stream.toByteArray()

        val decoded = BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.size)
        assertEquals(0, Color.alpha(decoded.getPixel(0, 0)))
        assertEquals(255, Color.alpha(decoded.getPixel(2, 3)))
        assertEquals(30, Color.red(decoded.getPixel(2, 3)))
    }

    @Test
    fun `buildTransparentFileName formats png output name cleanly`() {
        assertEquals("Portrait_1_transparent.png", BitmapUtils.buildTransparentFileName("Portrait_1"))
        assertEquals("Image_1_transparent.png", BitmapUtils.buildTransparentFileName("Image_1_transparent"))
    }

    @Test
    fun `welcome screen displays logo, title, and Choose Files button`() {
        composeTestRule.setContent {
            InstantBgRemoverTheme {
                RemoverAppScreen(
                    uiState = RemoverUiState.Welcome(),
                    snackbarHostState = SnackbarHostState(),
                    onPickImageClick = {},
                    onCancelProcessing = {},
                    onReturnToWelcome = {},
                    onTogglePreviewMode = {},
                    onDownloadClick = {},
                    onShareClick = {},
                    onDismissError = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_logo").assertIsDisplayed()
        composeTestRule.onNodeWithTag("welcome_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("choose_files_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Choose Files").assertIsDisplayed()
    }

    @Test
    fun `processing screen displays Removing status and progress bar`() {
        composeTestRule.setContent {
            InstantBgRemoverTheme {
                RemoverAppScreen(
                    uiState = RemoverUiState.Processing(progress = 0.65f, fileName = "Photo_transparent.png"),
                    snackbarHostState = SnackbarHostState(),
                    onPickImageClick = {},
                    onCancelProcessing = {},
                    onReturnToWelcome = {},
                    onTogglePreviewMode = {},
                    onDownloadClick = {},
                    onShareClick = {},
                    onDismissError = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("processing_logo").assertIsDisplayed()
        composeTestRule.onNodeWithTag("removing_status_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("processing_progress_bar").assertIsDisplayed()
    }

    @Test
    fun `result screen displays preview toggle, download, and share actions`() {
        val sample = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        var selectedMode = PreviewMode.CUTOUT

        composeTestRule.setContent {
            InstantBgRemoverTheme {
                RemoverAppScreen(
                    uiState = RemoverUiState.Result(
                        fileName = "Sample_transparent.png",
                        originalBitmap = sample,
                        processedBitmap = sample,
                        previewMode = selectedMode,
                    ),
                    snackbarHostState = SnackbarHostState(),
                    onPickImageClick = {},
                    onCancelProcessing = {},
                    onReturnToWelcome = {},
                    onTogglePreviewMode = { selectedMode = it },
                    onDownloadClick = {},
                    onShareClick = {},
                    onDismissError = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("result_file_name").assertIsDisplayed()
        composeTestRule.onNodeWithTag("result_preview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_button").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("toggle_original").performScrollTo().performClick()
        assertEquals(PreviewMode.ORIGINAL, selectedMode)
    }
}
