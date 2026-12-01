package com.connect.chat.data.local

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.connect.chat.data.local.models.MessageType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.coroutines.resume

data class StoredMediaInfo(
    val localPath: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationSeconds: Int? = null,
    val messageType: MessageType,
    val originalSizeBytes: Long = sizeBytes
)

data class TransitMediaPayload(
    val base64: String,
    val isGzipped: Boolean
)

object LocalMediaManager {
    private const val TAG = "LocalMediaManager"
    const val MAX_TRANSIT_RAW_BYTES = 5_200_000L
    private const val TARGET_VIDEO_BYTES = 2_400_000L
    private const val TARGET_IMAGE_BYTES = 280_000L

    fun mediaDir(context: Context): File {
        val dir = File(context.filesDir, "connect_media")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun clearAllLocalMedia(context: Context) {
        runCatching {
            val dir = File(context.filesDir, "connect_media")
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
        runCatching {
            val captureDir = File(context.cacheDir, "camera_capture")
            if (captureDir.exists()) {
                captureDir.deleteRecursively()
            }
        }
    }

    /**
     * Creates a temporary file in cacheDir exposed via FileProvider for system camera
     * photo/video capture.
     */
    fun createCameraCaptureTarget(context: Context, isVideo: Boolean): Pair<File, Uri> {
        val dir = File(context.cacheDir, "camera_capture")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val stamp = System.currentTimeMillis()
        val ext = if (isVideo) "mp4" else "jpg"
        val prefix = if (isVideo) "cam_vid" else "cam_img"
        val tempFile = File(dir, "${prefix}_${stamp}_${UUID.randomUUID().toString().take(6)}.$ext")
        val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
        return tempFile to contentUri
    }

    /**
     * Moves a captured camera photo/video from temporary cache into the local vault and
     * runs media optimization/compression before sending.
     */
    suspend fun ingestCapturedFileToVault(
        context: Context,
        tempFile: File,
        isVideo: Boolean,
        prefixId: String = UUID.randomUUID().toString()
    ): StoredMediaInfo? = withContext(Dispatchers.IO) {
        try {
            if (!tempFile.exists() || tempFile.length() == 0L) {
                runCatching { tempFile.delete() }
                return@withContext null
            }

            val mimeType = if (isVideo) "video/mp4" else "image/jpeg"
            val msgType = if (isVideo) MessageType.VIDEO else MessageType.IMAGE
            val cleanName = if (isVideo) {
                "camera_video_${System.currentTimeMillis()}.mp4"
            } else {
                "camera_photo_${System.currentTimeMillis()}.jpg"
            }

            val vaultFile = File(mediaDir(context), "${prefixId.take(12)}_$cleanName")
            tempFile.copyTo(vaultFile, overwrite = true)
            runCatching { tempFile.delete() }

            val rawSize = vaultFile.length()
            if (rawSize <= 0L) {
                runCatching { vaultFile.delete() }
                return@withContext null
            }

            val initialInfo = StoredMediaInfo(
                localPath = vaultFile.absolutePath,
                fileName = cleanName,
                mimeType = mimeType,
                sizeBytes = rawSize,
                durationSeconds = if (isVideo) extractDurationSeconds(vaultFile.absolutePath) else null,
                messageType = msgType,
                originalSizeBytes = rawSize
            )

            optimizeMediaForUpload(context, initialInfo)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to ingest captured camera file", e)
            runCatching { tempFile.delete() }
            null
        }
    }

    /**
     * Copies a picked URI into the private local vault AND automatically optimizes/compresses
     * images, videos, and large audio files before sending so uploads are fast and small.
     */
    suspend fun copyUriToLocalVault(
        context: Context,
        uri: Uri,
        prefixId: String = UUID.randomUUID().toString()
    ): StoredMediaInfo? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "file_${prefixId.take(6)}"
            var reportedSize = -1L

            runCatching {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }

            val detectedMime = resolver.getType(uri)
                ?: guessMimeFromName(displayName)
                ?: "application/octet-stream"

            val safeName = sanitizeFileName(displayName)
            val ext = safeName.substringAfterLast('.', "").takeIf { it.isNotBlank() }
                ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(detectedMime)
                ?: "bin"
            val finalName = if (safeName.contains('.')) safeName else "$safeName.$ext"
            val rawFile = File(mediaDir(context), "${prefixId.take(12)}_$finalName")

            resolver.openInputStream(uri)?.use { input ->
                rawFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null

            val rawSize = if (rawFile.exists()) rawFile.length() else reportedSize.coerceAtLeast(0L)
            val msgType = classifyMessageType(detectedMime, finalName)
            val initialInfo = StoredMediaInfo(
                localPath = rawFile.absolutePath,
                fileName = finalName,
                mimeType = detectedMime,
                sizeBytes = rawSize,
                durationSeconds = if (msgType == MessageType.VIDEO || msgType == MessageType.AUDIO) {
                    extractDurationSeconds(rawFile.absolutePath)
                } else {
                    null
                },
                messageType = msgType,
                originalSizeBytes = rawSize
            )

            optimizeMediaForUpload(context, initialInfo)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy URI to local vault", e)
            null
        }
    }

    /**
     * Compresses oversized images, transcodes videos to compact H.264/AAC MP4 (480p/360p),
     * and compresses large audio files to AAC .m4a before uploading to the receiver.
     */
    suspend fun optimizeMediaForUpload(
        context: Context,
        source: StoredMediaInfo
    ): StoredMediaInfo {
        val sourceFile = File(source.localPath)
        if (!sourceFile.exists() || !sourceFile.isFile) return source

        return when (source.messageType) {
            MessageType.IMAGE -> optimizeImageFile(context, source, sourceFile)
            MessageType.VIDEO -> optimizeVideoFile(context, source, sourceFile)
            MessageType.AUDIO -> optimizeAudioFile(context, source, sourceFile)
            else -> source
        }
    }

    private suspend fun optimizeImageFile(
        context: Context,
        source: StoredMediaInfo,
        sourceFile: File
    ): StoredMediaInfo = withContext(Dispatchers.IO) {
        if (sourceFile.length() <= 220_000L && source.mimeType == "image/jpeg") {
            return@withContext source
        }
        try {
            val bitmap = decodeScaledBitmapPreservingOrientation(context, sourceFile, maxDimension = 1280)
                ?: return@withContext source

            val baseName = source.fileName.substringBeforeLast('.').ifBlank { "photo" }
            val outFile = File(mediaDir(context), "opt_${UUID.randomUUID().toString().take(8)}_$baseName.jpg")

            try {
                var quality = 82
                var encodedBytes: ByteArray
                do {
                    val baos = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    encodedBytes = baos.toByteArray()
                    quality -= 12
                } while (encodedBytes.size > TARGET_IMAGE_BYTES && quality >= 48)

                // If still large (> 650 KB), downscale once more to 960px max side
                if (encodedBytes.size > 650_000) {
                    val ratio = 960f / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
                    if (ratio < 1f) {
                        val smaller = Bitmap.createScaledBitmap(
                            bitmap,
                            (bitmap.width * ratio).toInt().coerceAtLeast(1),
                            (bitmap.height * ratio).toInt().coerceAtLeast(1),
                            true
                        )
                        val baos = ByteArrayOutputStream()
                        smaller.compress(Bitmap.CompressFormat.JPEG, 74, baos)
                        smaller.recycle()
                        val smallerBytes = baos.toByteArray()
                        if (smallerBytes.size < encodedBytes.size) {
                            encodedBytes = smallerBytes
                        }
                    }
                }

                if (encodedBytes.size < sourceFile.length() || source.mimeType != "image/jpeg") {
                    outFile.writeBytes(encodedBytes)
                    if (sourceFile.canonicalPath != outFile.canonicalPath) {
                        runCatching { sourceFile.delete() }
                    }
                    Log.d(TAG, "Image optimized: ${sourceFile.length()} -> ${outFile.length()} bytes")
                    return@withContext source.copy(
                        localPath = outFile.absolutePath,
                        fileName = "$baseName.jpg",
                        mimeType = "image/jpeg",
                        sizeBytes = outFile.length()
                    )
                }
            } finally {
                bitmap.recycle()
            }
            source
        } catch (e: Exception) {
            Log.w(TAG, "Image optimization skipped: ${e.message}")
            source
        }
    }

    private fun decodeScaledBitmapPreservingOrientation(
        context: Context,
        file: File,
        maxDimension: Int
    ): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val src = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width.coerceAtLeast(1)
                    val h = info.size.height.coerceAtLeast(1)
                    val maxSide = maxOf(w, h)
                    if (maxSide > maxDimension) {
                        val scale = maxDimension.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sample = 1
            while (maxSide / sample > maxDimension) {
                sample *= 2
            }
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun optimizeVideoFile(
        context: Context,
        source: StoredMediaInfo,
        sourceFile: File
    ): StoredMediaInfo {
        val alreadyCompactMp4 = sourceFile.length() <= 1_100_000L &&
            source.mimeType.equals("video/mp4", ignoreCase = true)
        if (alreadyCompactMp4) {
            return source
        }

        val durationSec = (source.durationSeconds ?: extractDurationSeconds(sourceFile.absolutePath) ?: 10)
            .coerceAtLeast(1)
        val shortSide = if (durationSec > 40) 360 else 480
        // Leave headroom for AAC audio (~64 kbps) + MP4 container
        val targetVideoBitrate = (((TARGET_VIDEO_BYTES * 8L) / durationSec) - 64_000L)
            .toInt()
            .coerceIn(320_000, 1_350_000)

        val baseName = source.fileName.substringBeforeLast('.').ifBlank { "video" }
        val outFile = File(mediaDir(context), "vid_${UUID.randomUUID().toString().take(8)}_$baseName.mp4")

        val success = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                var completed = false
                val inputMediaItem = MediaItem.fromUri(sourceFile.toUri())
                val videoEffects = listOf(Presentation.createForShortSide(shortSide))
                val editedMediaItem = EditedMediaItem.Builder(inputMediaItem)
                    .setEffects(Effects(emptyList(), videoEffects))
                    .build()

                val encoderFactory = DefaultEncoderFactory.Builder(context)
                    .setEnableFallback(true)
                    .setRequestedVideoEncoderSettings(
                        VideoEncoderSettings.Builder()
                            .setBitrate(targetVideoBitrate)
                            .build()
                    )
                    .build()

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoderFactory)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (!completed && continuation.isActive) {
                                completed = true
                                continuation.resume(true)
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            Log.w(TAG, "Video Transformer error: ${exportException.message}")
                            if (!completed && continuation.isActive) {
                                completed = true
                                continuation.resume(false)
                            }
                        }
                    })
                    .build()

                continuation.invokeOnCancellation {
                    runCatching { transformer.cancel() }
                    runCatching { outFile.delete() }
                }

                try {
                    transformer.start(editedMediaItem, outFile.absolutePath)
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to start video transformer: ${t.message}")
                    if (!completed && continuation.isActive) {
                        completed = true
                        continuation.resume(false)
                    }
                }
            }
        }

        return withContext(Dispatchers.IO) {
            if (success && outFile.exists() && outFile.length() > 0L &&
                (outFile.length() < sourceFile.length() || !source.mimeType.equals("video/mp4", ignoreCase = true))
            ) {
                val compressedDuration = extractDurationSeconds(outFile.absolutePath) ?: source.durationSeconds
                Log.d(TAG, "Video optimized: ${sourceFile.length()} -> ${outFile.length()} bytes")
                runCatching { sourceFile.delete() }
                source.copy(
                    localPath = outFile.absolutePath,
                    fileName = "$baseName.mp4",
                    mimeType = "video/mp4",
                    sizeBytes = outFile.length(),
                    durationSeconds = compressedDuration
                )
            } else {
                runCatching { outFile.delete() }
                source
            }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun optimizeAudioFile(
        context: Context,
        source: StoredMediaInfo,
        sourceFile: File
    ): StoredMediaInfo {
        if (sourceFile.length() <= 1_400_000L) {
            return source
        }
        val baseName = source.fileName.substringBeforeLast('.').ifBlank { "audio" }
        val outFile = File(mediaDir(context), "aud_${UUID.randomUUID().toString().take(8)}_$baseName.m4a")

        val success = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                var completed = false
                val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(sourceFile.toUri()))
                    .setRemoveVideo(true)
                    .build()

                val transformer = Transformer.Builder(context)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (!completed && continuation.isActive) {
                                completed = true
                                continuation.resume(true)
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            if (!completed && continuation.isActive) {
                                completed = true
                                continuation.resume(false)
                            }
                        }
                    })
                    .build()

                continuation.invokeOnCancellation {
                    runCatching { transformer.cancel() }
                    runCatching { outFile.delete() }
                }

                try {
                    transformer.start(editedMediaItem, outFile.absolutePath)
                } catch (_: Throwable) {
                    if (!completed && continuation.isActive) {
                        completed = true
                        continuation.resume(false)
                    }
                }
            }
        }

        return withContext(Dispatchers.IO) {
            if (success && outFile.exists() && outFile.length() in 1L until sourceFile.length()) {
                val compressedDuration = extractDurationSeconds(outFile.absolutePath) ?: source.durationSeconds
                Log.d(TAG, "Audio optimized: ${sourceFile.length()} -> ${outFile.length()} bytes")
                runCatching { sourceFile.delete() }
                source.copy(
                    localPath = outFile.absolutePath,
                    fileName = "$baseName.m4a",
                    mimeType = "audio/mp4",
                    sizeBytes = outFile.length(),
                    durationSeconds = compressedDuration
                )
            } else {
                runCatching { outFile.delete() }
                source
            }
        }
    }

    suspend fun saveBase64ToLocalVault(
        context: Context,
        messageId: String,
        fileName: String?,
        mimeType: String?,
        base64Payload: String,
        isGzipped: Boolean = false
    ): StoredMediaInfo? = withContext(Dispatchers.IO) {
        try {
            val decodedBytes = Base64.decode(base64Payload, Base64.DEFAULT)
            val bytes = if (isGzipped) {
                GZIPInputStream(ByteArrayInputStream(decodedBytes)).use { it.readBytes() }
            } else {
                decodedBytes
            }
            if (bytes.isEmpty()) return@withContext null

            val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
            val fallbackExt = when {
                resolvedMime.startsWith("video/") -> "mp4"
                resolvedMime.startsWith("audio/") -> "m4a"
                resolvedMime.startsWith("image/") -> "jpg"
                else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(resolvedMime) ?: "bin"
            }
            val rawName = fileName?.takeIf { it.isNotBlank() } ?: "connect_${messageId.take(8)}.$fallbackExt"
            val safeName = sanitizeFileName(rawName)
            val finalName = if (safeName.contains('.')) safeName else "$safeName.$fallbackExt"
            val destFile = File(mediaDir(context), "${messageId.take(12)}_$finalName")
            destFile.writeBytes(bytes)

            val msgType = classifyMessageType(resolvedMime, finalName)
            val duration = if (msgType == MessageType.VIDEO || msgType == MessageType.AUDIO) {
                extractDurationSeconds(destFile.absolutePath)
            } else {
                null
            }

            StoredMediaInfo(
                localPath = destFile.absolutePath,
                fileName = finalName,
                mimeType = resolvedMime,
                sizeBytes = destFile.length(),
                durationSeconds = duration,
                messageType = msgType
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode received media payload", e)
            null
        }
    }

    fun encodeForTransit(localPath: String?, mimeType: String?): TransitMediaPayload? {
        if (localPath.isNullOrBlank()) return null
        return try {
            val file = File(localPath)
            if (!file.exists() || !file.isFile) return null

            val rawBytes = file.readBytes()
            if (rawBytes.isEmpty()) return null

            // Try GZIP compression for non-already-compressed documents/files
            val isAlreadyCompressed = mimeType?.startsWith("video/") == true ||
                mimeType?.startsWith("image/jpeg") == true ||
                mimeType?.startsWith("audio/mp4") == true ||
                mimeType?.startsWith("audio/mpeg") == true

            var payloadBytes = rawBytes
            var gzipped = false

            if (!isAlreadyCompressed) {
                val gzipOut = ByteArrayOutputStream()
                GZIPOutputStream(gzipOut).use { it.write(rawBytes) }
                val compressed = gzipOut.toByteArray()
                if (compressed.size < rawBytes.size) {
                    payloadBytes = compressed
                    gzipped = true
                }
            }

            if (payloadBytes.size > MAX_TRANSIT_RAW_BYTES) {
                Log.w(TAG, "File ${file.name} (${payloadBytes.size} bytes) exceeds transit cap ($MAX_TRANSIT_RAW_BYTES).")
                return null
            }

            TransitMediaPayload(
                base64 = Base64.encodeToString(payloadBytes, Base64.NO_WRAP),
                isGzipped = gzipped
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to encode media for transit: ${e.message}")
            null
        }
    }

    suspend fun loadPreviewBitmap(
        context: Context,
        pathOrUri: String?,
        isVideo: Boolean
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (pathOrUri.isNullOrBlank()) return@withContext null
        try {
            if (isVideo) {
                val retriever = MediaMetadataRetriever()
                try {
                    if (pathOrUri.startsWith("content://")) {
                        retriever.setDataSource(context, pathOrUri.toUri())
                    } else {
                        val file = File(pathOrUri)
                        if (!file.exists() || file.length() == 0L) return@withContext null
                        retriever.setDataSource(file.absolutePath)
                    }
                    retriever.getFrameAtTime(300_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                } finally {
                    runCatching { retriever.release() }
                }
            } else {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (pathOrUri.startsWith("content://")) {
                    context.contentResolver.openInputStream(pathOrUri.toUri())?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                    val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, 900, 900)
                    val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    context.contentResolver.openInputStream(pathOrUri.toUri())?.use {
                        BitmapFactory.decodeStream(it, null, decOpts)
                    }
                } else {
                    val file = File(pathOrUri)
                    if (!file.exists()) return@withContext null
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, 900, 900)
                    val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeFile(file.absolutePath, decOpts)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Preview bitmap load warning: ${e.message}")
            null
        }
    }

    fun openWithSystemViewer(
        context: Context,
        pathOrUri: String?,
        mimeType: String?
    ): Boolean {
        if (pathOrUri.isNullOrBlank()) return false
        return try {
            val contentUri = if (pathOrUri.startsWith("content://")) {
                pathOrUri.toUri()
            } else {
                val file = File(pathOrUri)
                if (!file.exists()) return false
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
                ?: guessMimeFromName(pathOrUri)
                ?: "*/*"

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, resolvedMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open with"))
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open file with system viewer: ${e.message}")
            false
        }
    }

    fun resolvePlayableUri(context: Context, pathOrUri: String): Uri? {
        return try {
            if (pathOrUri.startsWith("content://")) {
                pathOrUri.toUri()
            } else {
                val file = File(pathOrUri)
                if (!file.exists() || file.length() == 0L) null else Uri.fromFile(file)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun extractDurationSeconds(localPath: String): Int? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(localPath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            ms?.let { (it / 1000L).toInt().coerceAtLeast(1) }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun classifyMessageType(mimeType: String, fileName: String): MessageType {
        val lowerMime = mimeType.lowercase()
        val lowerName = fileName.lowercase()
        return when {
            lowerMime.startsWith("image/") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                lowerName.endsWith(".png") || lowerName.endsWith(".webp") || lowerName.endsWith(".gif") ->
                MessageType.IMAGE
            lowerMime.startsWith("video/") || lowerName.endsWith(".mp4") || lowerName.endsWith(".mkv") ||
                lowerName.endsWith(".webm") || lowerName.endsWith(".mov") || lowerName.endsWith(".3gp") ->
                MessageType.VIDEO
            lowerMime.startsWith("audio/") || lowerName.endsWith(".m4a") || lowerName.endsWith(".mp3") ||
                lowerName.endsWith(".aac") || lowerName.endsWith(".wav") || lowerName.endsWith(".ogg") ->
                MessageType.AUDIO
            else -> MessageType.FILE
        }
    }

    fun formatDuration(seconds: Int?): String {
        val s = (seconds ?: 0).coerceAtLeast(0)
        val mins = s / 60
        val secs = s % 60
        return String.format(Locale.getDefault(), "%d:%02d", mins, secs)
    }

    fun formatFileSize(sizeBytes: Long?): String {
        val bytes = sizeBytes ?: return "Local file"
        if (bytes < 0L) return "Local file"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    suspend fun saveMediaToPublicDevice(
        context: Context,
        pathOrUri: String?,
        fileName: String?,
        mimeType: String?,
        messageType: MessageType
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(!pathOrUri.isNullOrBlank()) { "Media file is not stored on this device." }
            val resolvedName = sanitizeFileName(
                fileName?.takeIf { it.isNotBlank() }
                    ?: "connect_${System.currentTimeMillis()}"
            )
            val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
                ?: guessMimeFromName(resolvedName)
                ?: when (messageType) {
                    MessageType.IMAGE -> "image/jpeg"
                    MessageType.VIDEO -> "video/mp4"
                    MessageType.AUDIO -> "audio/mp4"
                    else -> "application/octet-stream"
                }

            fun openSourceStream() = if (pathOrUri.startsWith("content://")) {
                context.contentResolver.openInputStream(pathOrUri.toUri())
            } else {
                val f = File(pathOrUri)
                if (f.exists()) f.inputStream() else null
            } ?: error("Source file could not be read.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val (collection, relativePath, label) = when (messageType) {
                    MessageType.IMAGE -> Triple(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        "${Environment.DIRECTORY_PICTURES}/Connect",
                        "Pictures/Connect"
                    )
                    MessageType.VIDEO -> Triple(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        "${Environment.DIRECTORY_MOVIES}/Connect",
                        "Movies/Connect"
                    )
                    MessageType.AUDIO -> Triple(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        "${Environment.DIRECTORY_MUSIC}/Connect",
                        "Music/Connect"
                    )
                    else -> Triple(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        "${Environment.DIRECTORY_DOWNLOADS}/Connect",
                        "Downloads/Connect"
                    )
                }

                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, resolvedName)
                    put(MediaStore.MediaColumns.MIME_TYPE, resolvedMime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val resolver = context.contentResolver
                val destUri = resolver.insert(collection, values)
                    ?: error("Could not create destination entry.")

                try {
                    openSourceStream().use { input ->
                        resolver.openOutputStream(destUri)?.use { output ->
                            input.copyTo(output)
                        } ?: error("Could not open output stream.")
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(destUri, values, null, null)
                } catch (t: Throwable) {
                    runCatching { resolver.delete(destUri, null, null) }
                    throw t
                }
                "Saved to $label/$resolvedName"
            } else {
                @Suppress("DEPRECATION")
                val downloadsDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "Connect"
                )
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                val destFile = File(downloadsDir, resolvedName)
                openSourceStream().use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                "Saved to Downloads/Connect/$resolvedName"
            }
        }
    }

    suspend fun saveTextToPublicDevice(
        context: Context,
        senderName: String,
        timestamp: Long,
        text: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = "connect_note_$timestamp.txt"
            val formattedBody = buildString {
                appendLine("Connect — Device-Only Message Export")
                appendLine("From: $senderName")
                appendLine("Timestamp: $timestamp")
                appendLine("----------------------------------------")
                appendLine(text)
            }
            val bytes = formattedBody.toByteArray(Charsets.UTF_8)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Connect")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create text export.")
                try {
                    resolver.openOutputStream(destUri)?.use { it.write(bytes) }
                        ?: error("Could not write text export.")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(destUri, values, null, null)
                } catch (t: Throwable) {
                    runCatching { resolver.delete(destUri, null, null) }
                    throw t
                }
                "Saved to Downloads/Connect/$fileName"
            } else {
                @Suppress("DEPRECATION")
                val downloadsDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "Connect"
                )
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                File(downloadsDir, fileName).writeBytes(bytes)
                "Saved to Downloads/Connect/$fileName"
            }
        }
    }

    suspend fun saveProfileAvatar(context: Context, uid: String, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, 512, 512)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return@withContext null
            val destFile = File(mediaDir(context), "profile_avatar_${sanitizeFileName(uid)}.jpg")
            destFile.outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            bmp.recycle()
            destFile.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save profile avatar: ${e.message}")
            null
        }
    }

    fun deleteLocalVaultFile(context: Context, pathOrUri: String?) {
        if (pathOrUri.isNullOrBlank() || pathOrUri.startsWith("content://")) return
        runCatching {
            val target = File(pathOrUri)
            val vaultDir = mediaDir(context).canonicalPath
            if (target.exists() && target.canonicalPath.startsWith(vaultDir)) {
                target.delete()
            }
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun guessMimeFromName(name: String): String? {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext.isBlank()) return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "file" }
    }
}

class VoiceNoteRecorder(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startedAtMs: Long = 0L
    private var tickerJob: Job? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording = _isRecording.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0)
    val elapsedSeconds = _elapsedSeconds.asStateFlow()

    fun startRecording(): Boolean {
        stopAndDiscard()
        return try {
            val file = File(LocalMediaManager.mediaDir(context), "voice_${UUID.randomUUID().toString().take(10)}.m4a")
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(48_000)
                setAudioSamplingRate(32_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            currentFile = file
            startedAtMs = System.currentTimeMillis()
            _elapsedSeconds.value = 0
            _isRecording.value = true

            tickerJob = scope.launch {
                while (isActive && _isRecording.value) {
                    _elapsedSeconds.value = ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt()
                    delay(250)
                }
            }
            true
        } catch (e: Exception) {
            Log.e("VoiceNoteRecorder", "Failed to start recording", e)
            stopAndDiscard()
            false
        }
    }

    fun stopAndSave(): StoredMediaInfo? {
        tickerJob?.cancel()
        tickerJob = null
        val file = currentFile
        val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt().coerceAtLeast(1)
        _isRecording.value = false
        _elapsedSeconds.value = 0

        try {
            recorder?.stop()
        } catch (_: Exception) {
            runCatching { file?.delete() }
            releaseRecorder()
            return null
        }
        releaseRecorder()

        if (file == null || !file.exists() || file.length() == 0L) {
            runCatching { file?.delete() }
            return null
        }

        val duration = LocalMediaManager.extractDurationSeconds(file.absolutePath) ?: elapsed
        return StoredMediaInfo(
            localPath = file.absolutePath,
            fileName = file.name,
            mimeType = "audio/mp4",
            sizeBytes = file.length(),
            durationSeconds = duration,
            messageType = MessageType.AUDIO
        )
    }

    fun stopAndDiscard() {
        tickerJob?.cancel()
        tickerJob = null
        _isRecording.value = false
        _elapsedSeconds.value = 0
        runCatching { recorder?.stop() }
        releaseRecorder()
        runCatching { currentFile?.delete() }
        currentFile = null
    }

    private fun releaseRecorder() {
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
    }
}

class VoiceNotePlayer(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _playingMessageId = MutableStateFlow<String?>(null)
    val playingMessageId = _playingMessageId.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress = _progress.asStateFlow()

    fun togglePlay(messageId: String, pathOrUri: String?) {
        if (_playingMessageId.value == messageId) {
            stop()
            return
        }
        stop()
        if (pathOrUri.isNullOrBlank()) return

        try {
            val player = MediaPlayer().apply {
                if (pathOrUri.startsWith("content://")) {
                    setDataSource(context, pathOrUri.toUri())
                } else {
                    val file = File(pathOrUri)
                    if (!file.exists()) return
                    setDataSource(file.absolutePath)
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _playingMessageId.value = messageId
            _progress.value = 0f

            player.setOnCompletionListener {
                stop()
            }

            progressJob = scope.launch {
                while (isActive && _playingMessageId.value == messageId) {
                    val duration = player.duration.coerceAtLeast(1)
                    val pos = player.currentPosition.coerceIn(0, duration)
                    _progress.value = pos.toFloat() / duration.toFloat()
                    delay(120)
                }
            }
        } catch (e: Exception) {
            Log.w("VoiceNotePlayer", "Playback warning: ${e.message}")
            stop()
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.stop()
            }
        }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        _playingMessageId.value = null
        _progress.value = 0f
    }
}
