package com.connect.chat.data.local

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.core.content.FileProvider
import com.connect.chat.data.local.models.MessageType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID

data class StoredMediaInfo(
    val localPath: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationSeconds: Int? = null,
    val messageType: MessageType
)

object LocalMediaManager {
    private const val TAG = "LocalMediaManager"
    private const val MAX_TRANSIT_RAW_BYTES = 2_500_000L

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
    }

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
            val destFile = File(mediaDir(context), "${prefixId.take(12)}_$finalName")

            resolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null

            val actualSize = if (destFile.exists()) destFile.length() else reportedSize.coerceAtLeast(0L)
            val msgType = classifyMessageType(detectedMime, finalName)
            val durationSec = if (msgType == MessageType.VIDEO || msgType == MessageType.AUDIO) {
                extractDurationSeconds(destFile.absolutePath)
            } else {
                null
            }

            StoredMediaInfo(
                localPath = destFile.absolutePath,
                fileName = finalName,
                mimeType = detectedMime,
                sizeBytes = actualSize,
                durationSeconds = durationSec,
                messageType = msgType
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy URI to local vault", e)
            null
        }
    }

    suspend fun saveBase64ToLocalVault(
        context: Context,
        messageId: String,
        fileName: String?,
        mimeType: String?,
        base64Payload: String
    ): StoredMediaInfo? = withContext(Dispatchers.IO) {
        try {
            val bytes = Base64.decode(base64Payload, Base64.DEFAULT)
            val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(resolvedMime) ?: "bin"
            val rawName = fileName?.takeIf { it.isNotBlank() } ?: "connect_${messageId.take(8)}.$ext"
            val safeName = sanitizeFileName(rawName)
            val finalName = if (safeName.contains('.')) safeName else "$safeName.$ext"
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

    fun encodeForTransit(localPath: String?, mimeType: String?): String? {
        if (localPath.isNullOrBlank()) return null
        return try {
            val file = File(localPath)
            if (!file.exists() || !file.isFile) return null

            if (mimeType?.startsWith("image/") == true) {
                val bytes = compressImageIfNeeded(file)
                if (bytes != null && bytes.size <= MAX_TRANSIT_RAW_BYTES) {
                    return Base64.encodeToString(bytes, Base64.NO_WRAP)
                }
            }

            if (file.length() > MAX_TRANSIT_RAW_BYTES) {
                Log.w(TAG, "File ${file.name} (${file.length()} bytes) exceeds transit size cap.")
                return null
            }
            val bytes = file.readBytes()
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to encode media for transit: ${e.message}")
            null
        }
    }

    private fun compressImageIfNeeded(file: File): ByteArray? {
        if (file.length() <= 350_000L) {
            return file.readBytes()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sampleSize = 1
        while (maxDim / sampleSize > 1280) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
        return try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
            out.toByteArray()
        } finally {
            bitmap.recycle()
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
                        retriever.setDataSource(context, Uri.parse(pathOrUri))
                    } else {
                        val file = File(pathOrUri)
                        if (!file.exists()) return@withContext null
                        retriever.setDataSource(file.absolutePath)
                    }
                    retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                } finally {
                    runCatching { retriever.release() }
                }
            } else {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (pathOrUri.startsWith("content://")) {
                    context.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                    val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, 900, 900)
                    val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    context.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use {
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
                Uri.parse(pathOrUri)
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

    fun resolvePlayableUri(context: Context, pathOrUri: String): Uri {
        return if (pathOrUri.startsWith("content://")) {
            Uri.parse(pathOrUri)
        } else {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(pathOrUri))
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
                lowerName.endsWith(".webm") || lowerName.endsWith(".mov") ->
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
                context.contentResolver.openInputStream(Uri.parse(pathOrUri))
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
            val fileName = "connect_note_${timestamp}.txt"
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
                setAudioEncodingBitRate(96_000)
                setAudioSamplingRate(44_100)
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
                    setDataSource(context, Uri.parse(pathOrUri))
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
