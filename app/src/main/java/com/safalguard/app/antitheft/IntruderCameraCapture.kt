package com.safalguard.app.antitheft

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat
import com.safalguard.app.SafalGuardApp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Silent, zero-preview front-camera single-frame capture using Camera2 API.
 * Saves to app-private storage and optionally copies to MediaStore Pictures/SafalGuard.
 */
object IntruderCameraCapture {

    private const val DIR_NAME = "intruder_photos"
    private const val CAPTURE_TIMEOUT_MS = 8_000L

    fun getPhotoDir(context: Context): File {
        return File(context.filesDir, DIR_NAME).apply { mkdirs() }
    }

    fun listPhotos(context: Context): List<File> {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { file ->
            file.isFile && file.name.endsWith(".jpg", ignoreCase = true)
        }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    fun deletePhoto(file: File): Boolean = runCatching { file.delete() }.getOrDefault(false)

    fun clearAllPhotos(context: Context) {
        listPhotos(context).forEach { runCatching { it.delete() } }
    }

    fun exportToGallery(context: Context, file: File): Boolean {
        return runCatching {
            val bytes = file.readBytes()
            saveBytesToGallery(context, bytes, file.name)
        }.getOrDefault(false)
    }

    private fun saveBytesToGallery(context: Context, bytes: ByteArray, fileName: String): Boolean {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/SafalGuard"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
            } ?: return false
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return true
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "SafalGuard"
        ).apply { mkdirs() }
        val target = File(dir, fileName)
        target.writeBytes(bytes)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            @Suppress("DEPRECATION")
            put(MediaStore.Images.Media.DATA, target.absolutePath)
        }
        resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        return true
    }

    @SuppressLint("MissingPermission")
    fun captureSingleFrontPhoto(
        context: Context,
        onComplete: (File?) -> Unit
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            onComplete(null)
            return
        }

        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        if (cameraManager == null) {
            onComplete(null)
            return
        }

        val frontCameraId = findFrontCameraId(cameraManager)
        if (frontCameraId == null) {
            onComplete(null)
            return
        }

        val size = selectMinimalJpegSize(cameraManager, frontCameraId)
        val thread = HandlerThread("SafalGuardCam").apply { start() }
        val camHandler = Handler(thread.looper)
        val finished = AtomicBoolean(false)

        var cameraDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null
        var imageReader: ImageReader? = null

        fun cleanupAndFinish(savedFile: File?) {
            if (!finished.compareAndSet(false, true)) return
            camHandler.removeCallbacksAndMessages(null)
            runCatching { captureSession?.close() }
            runCatching { cameraDevice?.close() }
            runCatching { imageReader?.close() }
            runCatching { thread.quitSafely() }
            onComplete(savedFile)
        }

        camHandler.postDelayed({ cleanupAndFinish(null) }, CAPTURE_TIMEOUT_MS)

        runCatching {
            val reader = ImageReader.newInstance(size.width, size.height, ImageFormat.JPEG, 1)
            imageReader = reader
            reader.setOnImageAvailableListener({ r ->
                val image = runCatching { r.acquireLatestImage() }.getOrNull()
                if (image == null) {
                    cleanupAndFinish(null)
                    return@setOnImageAvailableListener
                }
                val saved = try {
                    val buffer = image.planes[0].buffer
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val name = "intruder_$stamp.jpg"
                    val outFile = File(getPhotoDir(context), name)
                    outFile.writeBytes(bytes)
                    if (SafalGuardApp.instance.preferences.current.saveIntruderToGallery) {
                        runCatching { saveBytesToGallery(context, bytes, name) }
                    }
                    outFile
                } catch (_: Throwable) {
                    null
                } finally {
                    image.close()
                }
                cleanupAndFinish(saved)
            }, camHandler)

            cameraManager.openCamera(
                frontCameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraDevice = camera
                        runCatching {
                            @Suppress("DEPRECATION")
                            camera.createCaptureSession(
                                listOf(reader.surface),
                                object : CameraCaptureSession.StateCallback() {
                                    override fun onConfigured(session: CameraCaptureSession) {
                                        captureSession = session
                                        runCatching {
                                            val request = camera.createCaptureRequest(
                                                CameraDevice.TEMPLATE_STILL_CAPTURE
                                            ).apply {
                                                addTarget(reader.surface)
                                                set(
                                                    CaptureRequest.CONTROL_AF_MODE,
                                                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                                                )
                                                set(
                                                    CaptureRequest.CONTROL_AE_MODE,
                                                    CaptureRequest.CONTROL_AE_MODE_ON
                                                )
                                            }.build()
                                            session.capture(request, null, camHandler)
                                        }.onFailure {
                                            cleanupAndFinish(null)
                                        }
                                    }

                                    override fun onConfigureFailed(session: CameraCaptureSession) {
                                        cleanupAndFinish(null)
                                    }
                                },
                                camHandler
                            )
                        }.onFailure {
                            cleanupAndFinish(null)
                        }
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        cleanupAndFinish(null)
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        cleanupAndFinish(null)
                    }
                },
                camHandler
            )
        }.onFailure {
            cleanupAndFinish(null)
        }
    }

    private fun findFrontCameraId(manager: CameraManager): String? {
        return runCatching {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
            }
        }.getOrNull()
    }

    private fun selectMinimalJpegSize(manager: CameraManager, cameraId: String): Size {
        val sizes = runCatching {
            manager.getCameraCharacteristics(cameraId)
                .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(ImageFormat.JPEG)
        }.getOrNull()?.sortedBy { it.width * it.height }

        if (sizes.isNullOrEmpty()) return Size(640, 480)
        return sizes.firstOrNull { it.width >= 480 && it.height >= 360 } ?: sizes.first()
    }
}
