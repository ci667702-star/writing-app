package com.writingstudio.core.storage

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 갤러리(Photo Picker)에서 고른 이미지를 앱 전용 저장소로 복사한다.
 * 원본 URI 는 권한이 사라질 수 있으므로 바로 복사하고, 이후에는 내부 파일만 사용한다.
 *
 * - 사진 방향(EXIF)을 반영해 다시 저장한다.
 * - 긴 변이 [MAX_EDGE] 보다 크면 줄여서 저장 용량과 PDF 크기를 줄인다.
 * - GIF 는 원본 그대로 복사한다.
 */
class ImageImporter(
    private val contentResolver: ContentResolver,
    private val storage: ImageStorage,
) {
    suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) {
        val mime = contentResolver.getType(uri).orEmpty()
        if (mime == "image/gif") {
            val path = storage.newRelativePath("gif")
            contentResolver.openInputStream(uri)?.use { storage.copyFrom(path, it) }
                ?: error("이미지를 열 수 없습니다")
            return@withContext path
        }

        var hasAlphaSource = mime == "image/png" || mime == "image/webp"
        val source = ImageDecoder.createSource(contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val longEdge = max(w, h)
            if (longEdge > MAX_EDGE) {
                val scale = MAX_EDGE.toFloat() / longEdge
                decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
            }
            if (info.mimeType == "image/png" || info.mimeType == "image/webp") hasAlphaSource = true
        }
        try {
            val keepAlpha = hasAlphaSource && bitmap.hasAlpha()
            val path = storage.newRelativePath(if (keepAlpha) "png" else "jpg")
            storage.writeAtomically(path) { out ->
                val format = if (keepAlpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                if (!bitmap.compress(format, JPEG_QUALITY, out)) error("이미지 변환 실패")
            }
            path
        } finally {
            bitmap.recycle()
        }
    }

    companion object {
        const val MAX_EDGE = 2560
        const val JPEG_QUALITY = 90
    }
}
