package com.writingstudio.data.repository

import android.net.Uri
import com.writingstudio.core.common.newId
import com.writingstudio.core.database.AppDatabase
import com.writingstudio.core.database.ImageEntity
import com.writingstudio.core.storage.ImageImporter
import com.writingstudio.core.storage.ImageStorage
import com.writingstudio.data.local.toDomain
import com.writingstudio.domain.model.BookImage
import com.writingstudio.domain.model.BookRef
import com.writingstudio.domain.model.ImageUsage
import com.writingstudio.domain.repository.ImageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class ImageRepositoryImpl(
    private val db: AppDatabase,
    private val storage: ImageStorage,
    private val importer: ImageImporter?,
    private val clock: () -> Long = System::currentTimeMillis,
) : ImageRepository {

    private val imageDao = db.imageDao()
    private val chapterDao = db.chapterDao()
    private val bookDao = db.bookDao()
    private val versionDao = db.versionDao()

    override suspend fun importToStorage(uri: Uri): String =
        (importer ?: error("이미지 가져오기를 사용할 수 없습니다")).import(uri)

    override suspend fun register(bookId: String, chapterId: String?, relativePath: String): BookImage {
        val existing = imageDao.getByPath(relativePath)
        val entity = existing?.copy(bookId = bookId, chapterId = chapterId ?: existing.chapterId)
            ?: ImageEntity(newId(), bookId, chapterId, relativePath, clock())
        imageDao.upsert(entity)
        return entity.toDomain()
    }

    override fun observeImages(bookId: String): Flow<List<BookImage>> =
        imageDao.observeForBook(bookId).map { list -> list.map { it.toDomain() } }

    override suspend fun getImages(bookId: String): List<BookImage> =
        imageDao.getForBook(bookId).map { it.toDomain() }

    override suspend fun getByPath(relativePath: String): BookImage? = imageDao.getByPath(relativePath)?.toDomain()

    override suspend fun usageOf(relativePath: String): ImageUsage = ImageUsage(
        chapters = chapterDao.findReferencing(relativePath).map { it.toDomain() },
        coverOf = bookDao.booksUsingCover(relativePath).map { BookRef(it.id, it.title) },
        versionCount = versionDao.countReferencing(relativePath),
    )

    override suspend fun moveToBook(imageId: String, bookId: String) {
        imageDao.moveToBook(imageId, bookId)
    }

    override suspend fun delete(relativePath: String) {
        imageDao.getByPath(relativePath)?.let { imageDao.delete(it.id) }
        withContext(Dispatchers.IO) { storage.delete(relativePath) }
    }

    override suspend fun deleteIfUnused(relativePath: String): Boolean {
        if (usageOf(relativePath).isUsed) return false
        delete(relativePath)
        return true
    }

    override suspend fun cleanupOrphanFiles(graceMillis: Long): Int = withContext(Dispatchers.IO) {
        storage.deleteTempFiles()
        val known = imageDao.allPaths().toHashSet()
        val limit = clock() - graceMillis
        var removed = 0
        for ((path, modified) in storage.listFiles()) {
            if (path in known || modified > limit) continue
            if (usageOf(path).isUsed) continue
            if (storage.delete(path)) removed++
        }
        removed
    }

    override fun resolve(relativePath: String): File? = storage.resolve(relativePath)
}
