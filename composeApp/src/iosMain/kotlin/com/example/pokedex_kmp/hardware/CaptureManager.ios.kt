@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.pokedex_kmp.hardware

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.pokedex_kmp.currentRootViewController
import kotlinx.cinterop.useContents
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusDenied
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVAuthorizationStatusRestricted
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.CoreLocation.CLAuthorizationStatus
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

private class IosCaptureManager : NSObject(), CaptureManager,
    UIImagePickerControllerDelegateProtocol,
    UINavigationControllerDelegateProtocol,
    CLLocationManagerDelegateProtocol {

    private var resultCallback: ((NativeCaptureResult) -> Unit)? = null
    private var photoPath: String? = null
    private var waitingForLocationPermission = false

    private val locationManager = CLLocationManager().apply {
        delegate = this@IosCaptureManager
        desiredAccuracy = kCLLocationAccuracyBest
    }

    override fun capturePhotoAndLocation(onResult: (NativeCaptureResult) -> Unit) {
        if (resultCallback != null) {
            onResult(NativeCaptureResult.Failure("Já existe uma captura em andamento."))
            return
        }

        resultCallback = onResult
        photoPath = null
        requestCameraPermission()
    }

    private fun requestCameraPermission() {
        when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
            AVAuthorizationStatusAuthorized -> requestLocationPermissionBeforeCamera()

            AVAuthorizationStatusNotDetermined -> {
                AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
                    dispatch_async(dispatch_get_main_queue()) {
                        if (granted) {
                            requestLocationPermissionBeforeCamera()
                        } else {
                            fail(
                                "A permissão da câmera foi negada. Ative-a nos Ajustes para registrar a foto da captura.",
                                true,
                            )
                        }
                    }
                }
            }

            AVAuthorizationStatusDenied, AVAuthorizationStatusRestricted -> {
                fail(
                    "A permissão da câmera está desativada. Ative-a nos Ajustes para registrar a foto da captura.",
                    true,
                )
            }

            else -> fail("Não foi possível verificar a permissão da câmera neste dispositivo.")
        }
    }

    private fun requestLocationPermissionBeforeCamera() {
        if (!CLLocationManager.locationServicesEnabled()) {
            fail("Os Serviços de Localização estão desativados. Ative-os nos Ajustes e tente novamente.")
            return
        }

        handleLocationAuthorization(locationManager.authorizationStatus)
    }

    private fun handleLocationAuthorization(status: CLAuthorizationStatus) {
        when (status) {
            kCLAuthorizationStatusAuthorizedAlways,
            kCLAuthorizationStatusAuthorizedWhenInUse -> {
                waitingForLocationPermission = false
                showCamera()
            }

            kCLAuthorizationStatusNotDetermined -> {
                waitingForLocationPermission = true
                locationManager.requestWhenInUseAuthorization()
            }

            kCLAuthorizationStatusDenied,
            kCLAuthorizationStatusRestricted -> {
                waitingForLocationPermission = false
                fail(
                    "A permissão de localização foi negada. Ative-a nos Ajustes para salvar as coordenadas da captura.",
                    true,
                )
            }

            else -> fail("Não foi possível verificar a permissão de localização.")
        }
    }

    private fun showCamera() {
        val source = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
        if (!UIImagePickerController.isSourceTypeAvailable(source)) {
            fail("A câmera não está disponível no simulador. Execute o aplicativo em um iPhone real.")
            return
        }

        val picker = UIImagePickerController().apply {
            sourceType = source
            allowsEditing = false
            delegate = this@IosCaptureManager
        }

        topController()?.presentViewController(
            picker,
            animated = true,
            completion = null,
        ) ?: fail("Não foi possível abrir a câmera.")
    }

    override fun imagePickerController(
        picker: UIImagePickerController,
        didFinishPickingMediaWithInfo: Map<Any?, *>,
    ) {
        val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        picker.dismissViewControllerAnimated(true, completion = null)

        if (image == null) {
            fail("A imagem capturada não pôde ser processada.")
            return
        }

        val path = saveImage(image)
        if (path == null) {
            fail("Não foi possível salvar a foto no armazenamento local.")
            return
        }

        photoPath = path
        locationManager.requestLocation()
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, completion = null)
        fail("A captura da foto foi cancelada.")
    }

    private fun saveImage(image: UIImage): String? {
        val documents = NSSearchPathForDirectoriesInDomains(
            NSDocumentDirectory,
            NSUserDomainMask,
            true,
        ).firstOrNull() as? String ?: return null

        val directory = "$documents/captured_photos"
        NSFileManager.defaultManager.createDirectoryAtPath(
            directory,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )

        val timestamp = platform.Foundation.NSDate().timeIntervalSince1970
        val path = "$directory/pokemon_$timestamp.jpg"
        val data = UIImageJPEGRepresentation(image, 0.9) ?: return null
        return if (data.writeToFile(path, atomically = true)) path else null
    }

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        if (!waitingForLocationPermission) return
        handleLocationAuthorization(manager.authorizationStatus)
    }

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        val location = didUpdateLocations.lastOrNull() as? CLLocation
        val path = photoPath

        if (location == null || path == null) {
            fail("Não foi possível obter uma localização válida.")
            return
        }

        val (latitude, longitude) = location.coordinate.useContents {
            latitude to longitude
        }

        resultCallback?.invoke(
            NativeCaptureResult.Success(
                NativeCaptureData(
                    photoPath = path,
                    latitude = latitude,
                    longitude = longitude,
                )
            )
        )
        clear()
    }

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
        fail("Falha ao obter a localização: ${didFailWithError.localizedDescription}.")
    }

    override fun openAppSettings() {
        NSURL(string = UIApplicationOpenSettingsURLString)?.let {
            UIApplication.sharedApplication.openURL(it)
        }
    }

    override fun openMap(latitude: Double, longitude: Double) {
        NSURL(
            string = "http://maps.apple.com/?ll=$latitude,$longitude&q=Captura%20do%20Pokemon"
        )?.let {
            UIApplication.sharedApplication.openURL(it)
        }
    }

    private fun topController(): platform.UIKit.UIViewController? {
        var controller = currentRootViewController()
        while (controller?.presentedViewController != null) {
            controller = controller.presentedViewController
        }
        return controller
    }

    private fun fail(message: String, canOpenSettings: Boolean = false) {
        resultCallback?.invoke(
            NativeCaptureResult.Failure(
                message = message,
                canOpenSettings = canOpenSettings,
            )
        )
        photoPath?.let {
            NSFileManager.defaultManager.removeItemAtPath(it, error = null)
        }
        clear()
    }

    private fun clear() {
        resultCallback = null
        photoPath = null
        waitingForLocationPermission = false
    }
}

@Composable
actual fun rememberCaptureManager(): CaptureManager = remember { IosCaptureManager() }
