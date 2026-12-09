package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.AdMobConfig
import com.example.ui.RemoverAppScreen
import com.example.ui.RemoverEvent
import com.example.ui.RemoverViewModel
import com.example.ui.theme.InstantBgRemoverTheme
import android.graphics.Color as AndroidColor

class MainActivity : ComponentActivity() {

    private val viewModel: RemoverViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )

        AdMobConfig.initializeSafely(this)

        setContent {
            InstantBgRemoverTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia(),
                    onResult = { uri ->
                        if (uri != null) {
                            viewModel.processImage(uri)
                        }
                    },
                )

                LaunchedEffect(Unit) {
                    viewModel.events.collect { event ->
                        when (event) {
                            is RemoverEvent.ShowMessage -> {
                                snackbarHostState.showSnackbar(event.message)
                            }

                            is RemoverEvent.LaunchShare -> {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, event.shareUri)
                                    putExtra(Intent.EXTRA_TITLE, event.fileName)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                startActivity(
                                    Intent.createChooser(shareIntent, getString(R.string.cd_share_image)),
                                )
                            }
                        }
                    }
                }

                RemoverAppScreen(
                    uiState = uiState,
                    snackbarHostState = snackbarHostState,
                    onPickImageClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onCancelProcessing = { viewModel.cancelProcessing() },
                    onReturnToWelcome = { viewModel.returnToWelcome() },
                    onTogglePreviewMode = { mode -> viewModel.setPreviewMode(mode) },
                    onDownloadClick = { viewModel.downloadTransparentPng(this@MainActivity) },
                    onShareClick = { viewModel.shareTransparentPng(this@MainActivity) },
                    onDismissError = { viewModel.clearError() },
                )
            }
        }
    }
}
