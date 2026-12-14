package com.writingstudio.core.storage

import com.writingstudio.core.markdown.ImageReferences
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/**
 * 앱 전용 내부 저장소의 이미지 파일을 관리한다.
 * DB 와 Markdown 에는 rootDir 기준 상대 경로(images/uuid.jpg)만 저장한다.
 */
class ImageStorage(private val rootDir: File) {

    val imagesDir: File get() = File(rootDir, ImageReferences.DIRECTORY).also { it.mkdirs() }

    /** 상대 경로를 실제 파일로. 앱 이미지 폴더 밖을 가리키면 null. */
    fun resolve(relativePath: String): File? {
        if (!ImageReferences.isSafeRelativePath(relativePath)) return null
        return File(rootDir, relativePath)
    }

    fun newRelativePath(extension: String): String =
        "${ImageReferences.DIRECTORY}/${UUID.randomUUID()}.${extension.lowercase()}"

    /**
     * 임시 파일에 먼저 쓴 뒤 이름을 바꿔, 중간에 앱이 종료돼도 깨진 이미지가 남지 않게 한다.
     */
    fun writeAtomically(relativePath: String, writer: (java.io.OutputStream) -> Unit) {
        val target = resolve(relativePath) ?: throw IOException("잘못된 이미지 경로: $relativePath")
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        try {
            temp.outputStream().use { out ->
                writer(out)
                out.flush()
                out.fd.sync()
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) throw IOException("이미지 저장 실패: $relativePath")
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    fun copyFrom(relativePath: String, input: InputStream) {
        writeAtomically(relativePath) { out -> input.copyTo(out) }
    }

    fun delete(relativePath: String): Boolean {
        val file = resolve(relativePath) ?: return false
        return !file.exists() || file.delete()
    }

    /** 저장된 이미지 파일 목록 (상대 경로, 마지막 수정 시각) */
    fun listFiles(): List<Pair<String, Long>> =
        imagesDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".tmp") }
            ?.map { "${ImageReferences.DIRECTORY}/${it.name}" to it.lastModified() }
            .orEmpty()

    /** 오래된 .tmp 조각 정리 */
    fun deleteTempFiles() {
        imagesDir.listFiles()?.filter { it.name.endsWith(".tmp") }?.forEach { it.delete() }
    }
}
