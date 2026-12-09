package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.image.BitmapUtils
import com.example.segmentation.HybridBackgroundRemover
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PreviewMode {
    CUTOUT,
    ORIGINAL,
}

sealed interface RemoverUiState {
    data class Welcome(
        val errorMessage: String? = null,
    ) : RemoverUiState

    data class Processing(
        val progress: Float,
        val fileName: String,
    ) : RemoverUiState

    data class Result(
        val fileName: String,
        val originalBitmap: Bitmap,
        val processedBitmap: Bitmap,
        val previewMode: PreviewMode = PreviewMode.CUTOUT,
        val isSaving: Boolean = false,
        val isPreparingShare: Boolean = false,
        val savedUri: Uri? = null,
        val engineUsed: String = "",
    ) : RemoverUiState
}

sealed interface RemoverEvent {
    data class ShowMessage(val message: String) : RemoverEvent
    data class LaunchShare(val shareUri: Uri, val fileName: String) : RemoverEvent
}

class RemoverViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val backgroundRemover = HybridBackgroundRemover(application)
    private var activeJob: Job? = null

    private val _uiState = MutableStateFlow<RemoverUiState>(RemoverUiState.Welcome())
    val uiState: StateFlow<RemoverUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<RemoverEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<RemoverEvent> = _events.asSharedFlow()

    fun processImage(uri: Uri) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val appContext = getApplication<Application>()
            _uiState.value = RemoverUiState.Processing(progress = 0.05f, fileName = "Image_1_transparent.png")

            try {
                val decoded = withContext(Dispatchers.IO) {
                    BitmapUtils.decodeSampledRotatedBitmap(appContext, uri)
                }
                val outputName = BitmapUtils.buildTransparentFileName(decoded.baseName)
                _uiState.value = RemoverUiState.Processing(progress = 0.12f, fileName = outputName)

                val cutout = backgroundRemover.removeBackground(decoded.bitmap) { progress ->
                    val current = _uiState.value
                    if (current is RemoverUiState.Processing) {
                        _uiState.value = current.copy(progress = progress.coerceIn(0.05f, 0.99f))
                    }
                }

                _uiState.value = RemoverUiState.Result(
                    fileName = outputName,
                    originalBitmap = decoded.bitmap,
                    processedBitmap = cutout.processedBitmap,
                    previewMode = PreviewMode.CUTOUT,
                    engineUsed = cutout.engineUsed,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.value = RemoverUiState.Welcome(
                    errorMessage = t.localizedMessage ?: "Unable to process this image. Please try another photo.",
                )
            }
        }
    }

    fun cancelProcessing() {
        activeJob?.cancel()
        activeJob = null
        _uiState.value = RemoverUiState.Welcome()
    }

    fun returnToWelcome() {
        activeJob?.cancel()
        activeJob = null
        _uiState.value = RemoverUiState.Welcome()
    }

    fun clearError() {
        val current = _uiState.value
        if (current is RemoverUiState.Welcome && current.errorMessage != null) {
            _uiState.value = current.copy(errorMessage = null)
        }
    }

    fun setPreviewMode(mode: PreviewMode) {
        val current = _uiState.value
        if (current is RemoverUiState.Result) {
            _uiState.value = current.copy(previewMode = mode)
        }
    }

    fun downloadTransparentPng(context: Context = getApplication()) {
        val current = _uiState.value as? RemoverUiState.Result ?: return
        if (current.isSaving) return

        _uiState.value = current.copy(isSaving = true)
        viewModelScope.launch {
            try {
                val savedUri = withContext(Dispatchers.IO) {
                    BitmapUtils.saveTransparentPngToGallery(
                        context = context,
                        bitmap = current.processedBitmap,
                        fileName = current.fileName,
                    )
                }
                val latest = _uiState.value as? RemoverUiState.Result
                if (latest != null) {
                    _uiState.value = latest.copy(isSaving = false, savedUri = savedUri)
                }
                _events.emit(
                    RemoverEvent.ShowMessage("Saved ${current.fileName} to Pictures/InstantBGRemover"),
                )
            } catch (t: Throwable) {
                val latest = _uiState.value as? RemoverUiState.Result
                if (latest != null) {
                    _uiState.value = latest.copy(isSaving = false)
                }
                _events.emit(
                    RemoverEvent.ShowMessage(t.localizedMessage ?: "Could not save PNG image."),
                )
            }
        }
    }

    fun shareTransparentPng(context: Context = getApplication()) {
        val current = _uiState.value as? RemoverUiState.Result ?: return
        if (current.isPreparingShare) return

        _uiState.value = current.copy(isPreparingShare = true)
        viewModelScope.launch {
            try {
                val shareUri = withContext(Dispatchers.IO) {
                    BitmapUtils.createShareablePngUri(
                        context = context,
                        bitmap = current.processedBitmap,
                        fileName = current.fileName,
                    )
                }
                val latest = _uiState.value as? RemoverUiState.Result
                if (latest != null) {
                    _uiState.value = latest.copy(isPreparingShare = false)
                }
                _events.emit(RemoverEvent.LaunchShare(shareUri, current.fileName))
            } catch (t: Throwable) {
                val latest = _uiState.value as? RemoverUiState.Result
                if (latest != null) {
                    _uiState.value = latest.copy(isPreparingShare = false)
                }
                _events.emit(
                    RemoverEvent.ShowMessage(t.localizedMessage ?: "Could not prepare image for sharing."),
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeJob?.cancel()
        backgroundRemover.release()
    }
}
