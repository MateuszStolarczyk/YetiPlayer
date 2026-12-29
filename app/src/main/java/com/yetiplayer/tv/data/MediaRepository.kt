package com.yetiplayer.tv.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MediaRepository {
    suspend fun scan(context: Context): List<MediaFile> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val result = ArrayList<MediaFile>()

        val audioProjection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE
        )

        resolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            audioProjection,
            null,
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
            val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)

            while (cursor.moveToNext()) {
                val name = cursor.stringOrEmpty(nameCol)
                if (!name.endsWith(".mp3", ignoreCase = true)) continue

                val id = cursor.longOrZero(idCol)
                val title = cursor.stringOrEmpty(titleCol).ifBlank { name.substringBeforeLast('.') }
                val artist = cursor.stringOrEmpty(artistCol).cleanUnknown()
                val album = cursor.stringOrEmpty(albumCol).cleanUnknown()
                val duration = cursor.longOrZero(durationCol)
                val mime = cursor.stringOrEmpty(mimeCol).ifBlank { "audio/mpeg" }
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

                result += MediaFile(
                    id = id,
                    uri = uri,
                    displayName = name,
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = duration,
                    type = MediaType.AUDIO,
                    mimeType = mime
                )
            }
        }

        val videoProjection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.MIME_TYPE
        )

        resolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            videoProjection,
            null,
            null,
            "${MediaStore.Video.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
            val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
            val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)

            while (cursor.moveToNext()) {
                val name = cursor.stringOrEmpty(nameCol)
                if (!name.endsWith(".mp4", ignoreCase = true)) continue

                val id = cursor.longOrZero(idCol)
                val title = cursor.stringOrEmpty(titleCol).ifBlank { name.substringBeforeLast('.') }
                val duration = cursor.longOrZero(durationCol)
                val mime = cursor.stringOrEmpty(mimeCol).ifBlank { "video/mp4" }
                val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)

                result += MediaFile(
                    id = id,
                    uri = uri,
                    displayName = name,
                    title = title,
                    artist = "Wideo lokalne",
                    album = "",
                    durationMs = duration,
                    type = MediaType.VIDEO,
                    mimeType = mime
                )
            }
        }

        result.sortedWith(
            compareBy<MediaFile> { it.title.lowercase() }
                .thenBy { it.type.ordinal }
        )
    }

    private fun android.database.Cursor.stringOrEmpty(index: Int): String {
        return if (index >= 0 && !isNull(index)) getString(index).orEmpty() else ""
    }

    private fun android.database.Cursor.longOrZero(index: Int): Long {
        return if (index >= 0 && !isNull(index)) getLong(index) else 0L
    }

    private fun String.cleanUnknown(): String {
        return if (isBlank() || equals("<unknown>", true) || equals("unknown", true)) "" else this
    }
}
