package com.writingstudio.data

import com.writingstudio.domain.model.BookDraft
import com.writingstudio.domain.model.VersionReason
import com.writingstudio.domain.usecase.TrashUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TrashAndVersionTest {
    private val env = TestEnv()

    @After
    fun tearDown() = env.close()

    private suspend fun bookWithChapter(body: String = "본문"): Pair<String, String> {
        val bookId = env.books.createBook(BookDraft(title = "작품"))
        val chapterId = env.chapters.createChapter(bookId, "1화")
        env.saveContent(chapterId, body)
        return bookId to chapterId
    }

    @Test
    fun `trashed book disappears everywhere and comes back on restore`() = runBlocking {
        val (bookId, chapterId) = bookWithChapter("찾을말 있는 본문")
        env.trash.trashBook(bookId)

        assertTrue(env.books.observeBookSummaries().first().isEmpty())
        assertNull(env.books.observeBook(bookId).first())
        assertTrue(env.chapters.search("찾을말").isEmpty())
        assertNull(env.chapters.observeRecent(chapterId).first())
        assertEquals(listOf(bookId), env.books.observeTrash().first().map { it.id })
        // 작품째 휴지통에 있는 챕터는 챕터 목록에 따로 나오지 않는다
        assertTrue(env.chapters.observeTrash().first().isEmpty())

        env.trash.restoreBook(bookId)
        assertEquals(1, env.books.observeBookSummaries().first().size)
        assertEquals(1, env.chapters.search("찾을말").size)
        assertTrue(env.books.observeTrash().first().isEmpty())
    }

    @Test
    fun `trashed chapter leaves the list and the counts`() = runBlocking {
        val (bookId, chapterId) = bookWithChapter("다섯글자임")
        env.chapters.createChapter(bookId, "2화")
        env.trash.trashChapter(chapterId)

        assertEquals(listOf("2화"), env.chapters.getChapterMetas(bookId).map { it.title })
        val summary = env.books.observeBookSummaries().first().single()
        assertEquals(1, summary.chapterCount)
        assertEquals(0, summary.totalWordCount)
        assertEquals(listOf(chapterId), env.chapters.observeTrash().first().map { it.id })
        assertEquals(1, env.chapters.getChapters(bookId).size)
        assertEquals(2, env.chapters.getChapters(bookId, includeTrashed = true).size)

        env.trash.restoreChapter(chapterId)
        assertEquals(listOf("1화", "2화"), env.chapters.getChapterMetas(bookId).map { it.title })
    }

    @Test
    fun `images survive while in trash and are cleaned when trash is emptied`() = runBlocking {
        val path = env.createImageFile("a.png")
        val (bookId, chapterId) = bookWithChapter("![그림]($path)")
        env.images.register(bookId, chapterId, path)

        env.trash.trashChapter(chapterId)
        assertFalse(env.images.deleteIfUnused(path))
        assertTrue(env.fileExists(path))

        assertEquals(1, env.trash.emptyTrash())
        assertNull(env.chapters.getChapter(chapterId))
        assertFalse(env.fileExists(path))
    }

    @Test
    fun `only items older than the retention period are purged`() = runBlocking {
        val (oldBook, _) = bookWithChapter()
        env.trash.trashBook(oldBook)
        env.now += TrashUseCase.RETENTION_MILLIS + 1
        val (newBook, _) = bookWithChapter()
        env.trash.trashBook(newBook)

        assertEquals(1, env.trash.purgeExpired())
        assertNull(env.books.getBook(oldBook))
        assertNotNull(env.books.getBook(newBook))
    }

    @Test
    fun `keeps only the five newest versions and skips duplicates`() = runBlocking {
        val (_, chapterId) = bookWithChapter()
        repeat(7) { i ->
            env.now += 1_000
            assertTrue(env.chapters.addVersion(chapterId, "1화", "버전 $i", 4, env.now, VersionReason.BEFORE_EDIT))
        }
        // 바로 전 버전과 같은 내용은 남기지 않는다
        assertFalse(env.chapters.addVersion(chapterId, "1화", "버전 6", 4, env.now, VersionReason.BEFORE_EDIT))

        val versions = env.chapters.getVersions(chapterId)
        assertEquals(listOf("버전 6", "버전 5", "버전 4", "버전 3", "버전 2"), versions.map { it.markdownContent })
        assertEquals(5, env.chapters.observeVersions(null).first().size)
    }

    @Test
    fun `restoring a version keeps the current text as a version`() = runBlocking {
        val (_, chapterId) = bookWithChapter("지금 본문")
        env.chapters.addVersion(chapterId, "1화", "옛 본문", 2, 1, VersionReason.BEFORE_EDIT)
        val old = env.chapters.getVersions(chapterId).single()

        assertTrue(env.restoreVersion(old.id))
        assertEquals("옛 본문", env.chapters.getChapter(chapterId)!!.markdownContent)
        val latest = env.chapters.getVersions(chapterId).first()
        assertEquals("지금 본문", latest.markdownContent)
        assertEquals(VersionReason.BEFORE_RESTORE, latest.reason)
    }

    @Test
    fun `images used only by an old version are kept`() = runBlocking {
        val path = env.createImageFile("b.png")
        val (bookId, chapterId) = bookWithChapter("![그림]($path)")
        env.images.register(bookId, chapterId, path)
        env.chapters.addVersion(chapterId, "1화", "![그림]($path)", 0, 1, VersionReason.BEFORE_EDIT)
        env.saveContent(chapterId, "그림을 뺀 본문")

        assertFalse(env.images.deleteIfUnused(path))
        assertTrue(env.fileExists(path))
    }

    @Test
    fun `backup keeps trash state`() = runBlocking {
        val (bookId, chapterId) = bookWithChapter()
        val second = env.chapters.createChapter(bookId, "2화")
        env.trash.trashChapter(second)
        val file = java.io.File(env.root, "b.zip")
        env.backup.writeBackup(file)

        env.trash.emptyTrash()
        env.backup.restore(file, com.writingstudio.data.backup.RestoreMode.OVERWRITE)

        assertEquals(listOf(chapterId), env.chapters.getChapterMetas(bookId).map { it.id })
        assertEquals(listOf(second), env.chapters.observeTrash().first().map { it.id })
    }
}
