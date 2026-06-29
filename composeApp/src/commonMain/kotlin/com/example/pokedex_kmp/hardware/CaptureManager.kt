package com.example.pokedex_kmp.hardware

import androidx.compose.runtime.Composable

data class NativeCaptureData(
    val photoPath: String,
    val latitude: Double,
    val longitude: Double,
)

sealed interface NativeCaptureResult {
    data class Success(val data: NativeCaptureData) : NativeCaptureResult
    data class Failure(
        val message: String,
        val canOpenSettings: Boolean = false,
    ) : NativeCaptureResult
}

interface CaptureManager {
    fun capturePhotoAndLocation(onResult: (NativeCaptureResult) -> Unit)
    fun openAppSettings()
    fun openMap(latitude: Double, longitude: Double)
}

@Composable
expect fun rememberCaptureManager(): CaptureManager
