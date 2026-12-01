package com.example.ui.screens.recorder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.MediaItemEntity
import com.example.data.model.RecorderAudioSource
import com.example.data.model.RecorderFps
import com.example.data.model.RecorderResolution
import com.example.data.repository.DownloadXRepository
import com.example.service.RecorderLiveState
import com.example.service.ScreenRecordService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class RecorderUiState(
    val audioSource: RecorderAudioSource = RecorderAudioSource.MICROPHONE,
    val resolution: RecorderResolution = RecorderResolution.FHD_1080,
    val fps: RecorderFps = RecorderFps.FPS_30,
    val liveState: RecorderLiveState = RecorderLiveState(),
    val recentRecordings: List<MediaItemEntity> = emptyList()
)

class RecorderViewModel(repository: DownloadXRepository) : ViewModel() {

    private val audioSource = MutableStateFlow(RecorderAudioSource.MICROPHONE)
    private val resolution = MutableStateFlow(RecorderResolution.FHD_1080)
    private val fps = MutableStateFlow(RecorderFps.FPS_30)

    val uiState: StateFlow<RecorderUiState> = combine(
        audioSource,
        resolution,
        fps,
        ScreenRecordService.liveState,
        repository.allMediaItems
    ) { audio, res, frameRate, live, media ->
        RecorderUiState(
            audioSource = audio,
            resolution = res,
            fps = frameRate,
            liveState = live,
            recentRecordings = media.filter { it.isRecording }.take(5)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = RecorderUiState()
    )

    fun selectAudioSource(source: RecorderAudioSource) {
        audioSource.value = source
    }

    fun selectResolution(res: RecorderResolution) {
        resolution.value = res
    }

    fun selectFps(value: RecorderFps) {
        fps.value = value
    }

    class Factory(private val repository: DownloadXRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RecorderViewModel(repository) as T
        }
    }
}
