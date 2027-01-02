// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Size
import android.view.Surface
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ResultMetadataType
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executor

/**
 * What is in a code.
 *
 * @param content its bytes as they are, if it has any. Most codes are made from a text.
 */
class ScannedCode(val text: String, val content: ByteArray?)

/**
 * Finds codes in what the camera sees. The pictures stay in the browser, and are gone at once.
 *
 * @param onFound gets what is in a code, on the thread of the camera.
 */
class CodeScanner(context: Context, private val onFound: (ScannedCode) -> Unit) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private val thread = HandlerThread("CodeScanner").apply { start() }
    private val executor = Executor { Handler(thread.looper).post(it) }
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE, BarcodeFormat.AZTEC, BarcodeFormat.DATA_MATRIX),
                DecodeHintType.TRY_HARDER to true,
            ),
        )
    }
    private val images = ImageReader.newInstance(SIZE.width, SIZE.height, ImageFormat.YUV_420_888, 2)
    private var camera: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var isClosed = false

    /** The camera on the back of the device, or any other if there is none. */
    private val id: String? = try {
        fun isOnBack(id: String) = manager.getCameraCharacteristics(id)[CameraCharacteristics.LENS_FACING] == CameraMetadata.LENS_FACING_BACK
        manager.cameraIdList.run { find(::isOnBack) ?: firstOrNull() }
    } catch (error: CameraAccessException) {
        Log.w(TAG, "The cameras are not there", error)
        null
    }

    val canLight: Boolean = try {
        id?.let { manager.getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_AVAILABLE] } == true
    } catch (_: CameraAccessException) {
        false
    }

    /** Shows what the camera sees on a surface, which has [SIZE]. The user has to let the browser use the camera before. */
    @SuppressLint("MissingPermission")
    fun open(preview: Surface, onFailed: () -> Unit) {
        val id = id ?: return onFailed()
        images.setOnImageAvailableListener({ it.acquireLatestImage()?.use(::look) }, Handler(thread.looper))
        try {
            manager.openCamera(
                id,
                executor,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(device: CameraDevice) {
                        camera = device
                        if (isClosed) device.close() else begin(device, preview, onFailed)
                    }

                    override fun onDisconnected(device: CameraDevice) = device.close()

                    override fun onError(device: CameraDevice, error: Int) {
                        Log.w(TAG, "The camera stopped with error $error")
                        device.close()
                        onFailed()
                    }
                },
            )
        } catch (error: CameraAccessException) {
            Log.w(TAG, "The camera cannot be used", error)
            onFailed()
        } catch (error: SecurityException) {
            Log.w(TAG, "The browser may not use the camera", error)
            onFailed()
        }
    }

    private fun begin(device: CameraDevice, preview: Surface, onFailed: () -> Unit) {
        val outputs = listOf(OutputConfiguration(preview), OutputConfiguration(images.surface))
        val callback = object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(configured: CameraCaptureSession) {
                session = configured
                show(preview, isLit = false)
            }

            override fun onConfigureFailed(configured: CameraCaptureSession) = onFailed()
        }
        try {
            device.createCaptureSession(SessionConfiguration(SessionConfiguration.SESSION_REGULAR, outputs, executor, callback))
        } catch (error: CameraAccessException) {
            Log.w(TAG, "The camera cannot begin", error)
            onFailed()
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "The surface is gone", error)
        }
    }

    /** @param isLit whether the light of the camera is on. */
    fun show(preview: Surface, isLit: Boolean) {
        val session = session ?: return
        try {
            val request = session.device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(preview)
                addTarget(images.surface)
                set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.FLASH_MODE, if (isLit) CameraMetadata.FLASH_MODE_TORCH else CameraMetadata.FLASH_MODE_OFF)
            }
            session.setSingleRepeatingRequest(request.build(), executor, object : CameraCaptureSession.CaptureCallback() {})
        } catch (error: CameraAccessException) {
            Log.w(TAG, "The camera is gone", error)
        } catch (_: IllegalStateException) {
            // The user left in the meantime.
        }
    }

    private fun look(image: Image) {
        if (isClosed) return
        // Codes are black and white, so the brightness says it all.
        val plane = image.planes[0]
        val pixels = ByteArray(plane.buffer.remaining()).also(plane.buffer::get)
        val rows = pixels.size / plane.rowStride
        val source = PlanarYUVLuminanceSource(pixels, plane.rowStride, rows, 0, 0, image.width, minOf(image.height, rows), false)
        try {
            val code = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
            val segments = code.resultMetadata?.get(ResultMetadataType.BYTE_SEGMENTS) as? List<*>
            onFound(ScannedCode(code.text, segments?.filterIsInstance<ByteArray>()?.reduceOrNull(ByteArray::plus)))
        } catch (_: NotFoundException) {
            // There is none in most pictures.
        } finally {
            reader.reset()
        }
    }

    fun close() {
        isClosed = true
        session?.close()
        camera?.close()
        images.close()
        thread.quitSafely()
    }

    companion object {
        private const val TAG = "CodeScanner"

        /** Every camera can do this. */
        val SIZE = Size(1280, 720)
    }
}
