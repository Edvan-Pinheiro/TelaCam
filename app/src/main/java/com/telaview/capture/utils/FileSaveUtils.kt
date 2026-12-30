package com.telaview.capture.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileSaveUtils {

    private const val COPY_BUFFER_SIZE = 64 * 1024

    private fun currentTimestamp(): String {
        return SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    }

    fun saveBitmapToGallery(context: Context, bitmap: Bitmap): Uri? {
        val fileName = "TELACAM_IMG_${currentTimestamp()}.jpg"

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/TelaCam")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }

                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                    ?: return null

                try {
                    val out = resolver.openOutputStream(uri)
                        ?: throw IOException("Could not open output stream for $uri")
                    out.use { stream ->
                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 96, stream)) {
                            throw IOException("Bitmap JPEG compression failed")
                        }
                        stream.flush()
                    }
                    contentValues.clear()
                    contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                    uri
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    null
                }
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "TelaCam"
                )
                if (!dir.exists() && !dir.mkdirs()) return null
                val file = File(dir, fileName)
                FileOutputStream(file).use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 96, stream)) {
                        throw IOException("Bitmap JPEG compression failed")
                    }
                    stream.flush()
                }
                val values = ContentValues().apply {
                    @Suppress("DEPRECATION")
                    put(MediaStore.Images.Media.DATA, file.absolutePath)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                }
                context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            }
        } catch (e: Exception) {
            null
        }
    }

    fun createVideoOutputFile(context: Context): File {
        val fileName = "TELACAM_VID_${currentTimestamp()}.mp4"
        val dir = File(context.filesDir, "videos").apply { if (!exists()) mkdirs() }
        return File(dir, fileName)
    }

    fun exportVideoToGallery(context: Context, videoFile: File): Uri? {
        if (!videoFile.exists() || videoFile.length() == 0L) {
            videoFile.delete()
            return null
        }

        return try {
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, videoFile.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/TelaCam")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }

                val resolver = context.contentResolver
                val insertedUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)
                    ?: return null

                try {
                    val out = resolver.openOutputStream(insertedUri)
                        ?: throw IOException("Could not open video stream for $insertedUri")
                    out.use { outStream ->
                        videoFile.inputStream().use { inStream ->
                            inStream.copyTo(outStream, COPY_BUFFER_SIZE)
                        }
                        outStream.flush()
                    }
                    contentValues.clear()
                    contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(insertedUri, contentValues, null, null)
                    insertedUri
                } catch (e: Exception) {
                    resolver.delete(insertedUri, null, null)
                    return null
                }
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "TelaCam"
                )
                if (!dir.exists() && !dir.mkdirs()) return null
                val destFile = File(dir, videoFile.name)
                videoFile.copyTo(destFile, overwrite = true, bufferSize = COPY_BUFFER_SIZE)
                val values = ContentValues().apply {
                    @Suppress("DEPRECATION")
                    put(MediaStore.Video.Media.DATA, destFile.absolutePath)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                }
                context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            }
            if (uri != null) {
                videoFile.delete()
            }
            uri
        } catch (e: Exception) {
            null
        }
    }

    fun cleanupTempVideos(context: Context) {
        try {
            val dir = File(context.filesDir, "videos")
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        } catch (_: Exception) {
        }
    }
}
