// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** The picture behind a new tab, of which the browser keeps a copy of its own. */
class HomePicture(private val context: Context, private val file: File, private val scope: CoroutineScope) {
    private val _image = MutableStateFlow<ImageBitmap?>(null)
    val image: StateFlow<ImageBitmap?> = _image.asStateFlow()

    fun start() {
        scope.launch(Dispatchers.IO) {
            if (file.exists()) _image.value = decode(ImageDecoder.createSource(file))?.asImageBitmap()
        }
    }

    /** Uses a picture of the user from now on. Returns whether it is one. */
    suspend fun use(picture: Uri): Boolean = withContext(Dispatchers.IO) {
        val bitmap = decode(ImageDecoder.createSource(context.contentResolver, picture)) ?: return@withContext false
        try {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        } catch (error: IOException) {
            Log.w(TAG, "The picture could not be kept", error)
            return@withContext false
        }
        _image.value = bitmap.asImageBitmap()
        true
    }

    private fun decode(source: ImageDecoder.Source): Bitmap? = try {
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val side = maxOf(info.size.width, info.size.height)
            if (side > MAXIMUM_SIDE) {
                decoder.setTargetSize(
                    (info.size.width.toLong() * MAXIMUM_SIDE / side).toInt().coerceAtLeast(1),
                    (info.size.height.toLong() * MAXIMUM_SIDE / side).toInt().coerceAtLeast(1),
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (error: IOException) {
        Log.w(TAG, "The picture could not be read", error)
        null
    }

    private companion object {
        const val TAG = "HomePicture"
        const val MAXIMUM_SIDE = 2400
        const val QUALITY = 90
    }
}
