package com.yetiplayer.tv.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlin.math.max

/**
 * Cover priority:
 * 1. Embedded MP3 artwork.
 * 2. Middle frame of a local MP4 with a matching title (audio fallback).
 * 3. Deezer album artwork lookup for MP3.
 * 4. Middle frame of the MP4 itself.
 *
 * Results are stored in the app cache so they are not downloaded or decoded on every redraw.
 */
object ArtworkRepository {
    private val workSlots = Semaphore(2)

    suspend fun coverFor(
        context: Context,
        media: MediaFile,
        relatedLocalVideo: MediaFile? = null
    ): String? = withContext(Dispatchers.IO) {
        workSlots.withPermit {
        val cacheFile = cacheFile(context, media.uri.toString())
        if (cacheFile.exists() && cacheFile.length() > 0L) return@withPermit Uri.fromFile(cacheFile).toString()

        val output = when (media.type) {
            MediaType.VIDEO -> extractMiddleFrame(context, media.uri, cacheFile)
            MediaType.AUDIO -> {
                val embedded = extractEmbeddedArtwork(context, media.uri, cacheFile)
                if (embedded) {
                    true
                } else {
                    val remote = findDeezerCover(media.title, media.artist)
                    if (remote != null && downloadImage(remote, cacheFile)) {
                        true
                    } else if (relatedLocalVideo != null) {
                        val relatedFile = cacheFile(context, relatedLocalVideo.uri.toString())
                        if (relatedFile.exists() && relatedFile.length() > 0L) {
                            copyFile(relatedFile, cacheFile)
                        } else {
                            extractMiddleFrame(context, relatedLocalVideo.uri, cacheFile)
                        }
                    } else {
                        false
                    }
                }
            }
        }

        if (output && cacheFile.exists() && cacheFile.length() > 0L) Uri.fromFile(cacheFile).toString() else null
        }
    }

    private fun cacheFile(context: Context, key: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
        val directory = File(context.cacheDir, "covers")
        if (!directory.exists()) directory.mkdirs()
        return File(directory, "$digest.jpg")
    }

    private fun extractEmbeddedArtwork(context: Context, uri: Uri, target: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val picture = retriever.embeddedPicture ?: return false
            FileOutputStream(target).use { it.write(picture) }
            true
        } catch (_: Exception) {
            false
        } finally {
            try { retriever.release() } catch (_: Exception) { }
        }
    }

    private fun extractMiddleFrame(context: Context, uri: Uri, target: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val middleUs = max(0L, durationMs / 2L) * 1_000L
            val bitmap = if (android.os.Build.VERSION.SDK_INT >= 27) {
                retriever.getScaledFrameAtTime(
                    middleUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    720,
                    405
                ) ?: retriever.getFrameAtTime(middleUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.getFrameAtTime(middleUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: return false

            val scaled = scaleToWideThumb(bitmap)
            FileOutputStream(target).use { stream ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 86, stream)
            }
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            true
        } catch (_: Exception) {
            false
        } finally {
            try { retriever.release() } catch (_: Exception) { }
        }
    }

    private fun scaleToWideThumb(source: Bitmap): Bitmap {
        val targetRatio = 16f / 9f
        val sourceRatio = source.width.toFloat() / source.height.coerceAtLeast(1).toFloat()
        val cropWidth: Int
        val cropHeight: Int
        if (sourceRatio > targetRatio) {
            cropHeight = source.height
            cropWidth = (source.height * targetRatio).toInt().coerceAtMost(source.width)
        } else {
            cropWidth = source.width
            cropHeight = (source.width / targetRatio).toInt().coerceAtMost(source.height)
        }
        val left = (source.width - cropWidth) / 2
        val top = (source.height - cropHeight) / 2
        val cropped = Bitmap.createBitmap(source, left, top, cropWidth, cropHeight)
        val maxWidth = 720
        val width = minOf(maxWidth, cropped.width)
        val height = (width / targetRatio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(cropped, width, height, true)
        if (cropped !== source && cropped !== scaled) cropped.recycle()
        return scaled
    }

    private fun findDeezerCover(title: String, artist: String): String? {
        if (title.isBlank()) return null
        val query = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://api.deezer.com/search/track?q=$encoded&limit=8")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 6_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "YetiPlayer/1.0 (Android TV media player)")
        }
        return try {
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            val tracks = root.optJSONArray("data") ?: return null
            val wantedTitle = normalize(title)
            val wantedArtist = normalize(artist)
            var bestUrl: String? = null
            var bestScore = -1

            for (index in 0 until tracks.length()) {
                val track = tracks.optJSONObject(index) ?: continue
                val candidateTitle = normalize(track.optString("title"))
                val candidateArtist = normalize(track.optJSONObject("artist")?.optString("name").orEmpty())
                var score = 0
                if (candidateTitle == wantedTitle) score += 4
                else if (candidateTitle.contains(wantedTitle) || wantedTitle.contains(candidateTitle)) score += 2
                if (wantedArtist.isNotBlank()) {
                    if (candidateArtist == wantedArtist) score += 4
                    else if (candidateArtist.contains(wantedArtist) || wantedArtist.contains(candidateArtist)) score += 2
                }
                val album = track.optJSONObject("album")
                val cover = album?.optString("cover_xl")?.takeIf { it.startsWith("https://") }
                    ?: album?.optString("cover_big")?.takeIf { it.startsWith("https://") }
                if (cover != null && score > bestScore) {
                    bestScore = score
                    bestUrl = cover
                }
            }
            if (bestScore >= if (wantedArtist.isBlank()) 2 else 6) bestUrl else null
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun normalize(value: String): String = value
        .lowercase()
        .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
        .replace(Regex("\\b(feat|ft|featuring)\\b.*$"), " ")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

    private fun downloadImage(url: String, target: File): Boolean {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 8_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "YetiPlayer/1.0")
        }
        return try {
            connection.connect()
            if (connection.responseCode !in 200..299) return false
            val contentType = connection.contentType.orEmpty()
            if (!contentType.startsWith("image/")) return false
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > 8 * 1024 * 1024) return false
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
            FileOutputStream(target).use { it.write(bytes) }
            true
        } catch (_: Exception) {
            false
        } finally {
            connection.disconnect()
        }
    }

    private fun copyFile(source: File, target: File): Boolean {
        return try {
            source.inputStream().use { input -> target.outputStream().use { output -> input.copyTo(output) } }
            true
        } catch (_: Exception) {
            false
        }
    }
}
