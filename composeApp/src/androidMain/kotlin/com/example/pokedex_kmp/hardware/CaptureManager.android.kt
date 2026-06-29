package com.example.pokedex_kmp.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

private class AndroidCaptureManager(
    private val activity: Activity,
) : CaptureManager {
    var startCapture: (((NativeCaptureResult) -> Unit) -> Unit)? = null
    var pendingCallback: ((NativeCaptureResult) -> Unit)? = null
    var pendingPhotoFile: File? = null
    var captureInProgress: Boolean = false

    override fun capturePhotoAndLocation(onResult: (NativeCaptureResult) -> Unit) {
        startCapture?.invoke(onResult)
            ?: onResult(NativeCaptureResult.Failure("A captura ainda não está pronta. Tente novamente."))
    }

    override fun openAppSettings() {
        activity.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", activity.packageName, null)
            }
        )
    }

    override fun openMap(latitude: Double, longitude: Double) {
        val geoUri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude")
        val intent = Intent(Intent.ACTION_VIEW, geoUri)
        runCatching { activity.startActivity(intent) }
            .onFailure {
                activity.startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://maps.google.com/?q=$latitude,$longitude"),
                    )
                )
            }
    }
}

@Composable
actual fun rememberCaptureManager(): CaptureManager {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val manager = remember(activity) { AndroidCaptureManager(activity) }

    fun clearPendingCapture(deletePhoto: Boolean) {
        if (deletePhoto) manager.pendingPhotoFile?.delete()
        manager.pendingCallback = null
        manager.pendingPhotoFile = null
        manager.captureInProgress = false
    }

    fun fail(message: String, settings: Boolean = false) {
        manager.pendingCallback?.invoke(NativeCaptureResult.Failure(message, settings))
        clearPendingCapture(deletePhoto = true)
    }

    fun finishWithLocation(location: Location?) {
        val file = manager.pendingPhotoFile
        if (location == null || file == null || !file.exists()) {
            fail("Não foi possível obter a localização atual. Verifique se o GPS está ativado e tente novamente.")
            return
        }

        manager.pendingCallback?.invoke(
            NativeCaptureResult.Success(
                NativeCaptureData(
                    photoPath = file.absolutePath,
                    latitude = location.latitude,
                    longitude = location.longitude,
                )
            )
        )
        clearPendingCapture(deletePhoto = false)
    }

    lateinit var openCamera: () -> Unit
    lateinit var requestLocationPermissionOrOpenCamera: () -> Unit
    lateinit var requestCameraPermission: () -> Unit

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

        if (granted) {
            openCamera()
        } else {
            val permanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) && !ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
            fail(
                message = "A permissão de localização foi negada. Ela é necessária para registrar as coordenadas da captura.",
                settings = permanentlyDenied,
            )
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            requestCurrentLocation(
                context = activity,
                onSuccess = ::finishWithLocation,
                onError = { fail(it) },
            )
        } else {
            fail("A captura da foto foi cancelada.")
        }
    }

    openCamera = {
        if (!hasEnabledLocationProvider(activity)) {
            fail("O serviço de localização está desativado. Ative o GPS do aparelho e tente novamente.")
        } else {
            val directory = File(activity.filesDir, "captured_photos").apply { mkdirs() }
            val file = File(directory, "pokemon_${System.currentTimeMillis()}.jpg")
            manager.pendingPhotoFile = file

            val uri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.fileprovider",
                file,
            )

            runCatching { cameraLauncher.launch(uri) }
                .onFailure { fail("Não foi encontrado um aplicativo de câmera disponível.") }
        }
    }

    requestLocationPermissionOrOpenCamera = {
        val fineGranted = ContextCompat.checkSelfPermission(
            activity,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            activity,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            openCamera()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            )
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            requestLocationPermissionOrOpenCamera()
        } else {
            val permanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.CAMERA,
            )
            fail(
                message = "A permissão da câmera foi negada. Ela é necessária para registrar a foto da captura.",
                settings = permanentlyDenied,
            )
        }
    }

    requestCameraPermission = {
        val granted = ContextCompat.checkSelfPermission(
            activity,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            requestLocationPermissionOrOpenCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    manager.startCapture = { resultCallback ->
        if (manager.captureInProgress) {
            resultCallback(NativeCaptureResult.Failure("Já existe uma captura em andamento."))
        } else {
            manager.captureInProgress = true
            manager.pendingCallback = resultCallback
            requestCameraPermission()
        }
    }

    return manager
}

private tailrec fun Context.findActivity(): Activity = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> error("Não foi possível localizar a Activity atual.")
}

private fun hasEnabledLocationProvider(context: Context): Boolean {
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
        locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
}

@SuppressLint("MissingPermission")
private fun requestCurrentLocation(
    context: Context,
    onSuccess: (Location?) -> Unit,
    onError: (String) -> Unit,
) {
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val provider = when {
        locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
        else -> {
            onError("O serviço de localização está desativado. Ative o GPS do aparelho e tente novamente.")
            return
        }
    }

    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            locationManager.getCurrentLocation(
                provider,
                CancellationSignal(),
                context.mainExecutor,
                onSuccess,
            )
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    locationManager.removeUpdates(this)
                    onSuccess(location)
                }

                override fun onProviderDisabled(provider: String) = Unit
                override fun onProviderEnabled(provider: String) = Unit

                @Deprecated("Deprecated in Android")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            locationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        }
    }.onFailure {
        onError("Falha ao acessar a localização: ${it.message ?: "erro desconhecido"}.")
    }
}
