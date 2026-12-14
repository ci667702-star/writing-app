package com.writingstudio.data

import com.writingstudio.domain.model.BookDraft
import com.writingstudio.domain.model.BookStatus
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
class RepositoryTest {
    private val env = TestEnv()

    @After
    fun tearDown() = env.close()

    @Test
    fun `create and update book with tags`() = runBlocking {
        val id = env.books.createBook(BookDraft(title = "첫 작품", author = "나", tags = listOf("판타지", " 판타지 ", "성장")))
        val book = env.books.getBook(id)!!
        assertEquals("첫 작품", book.title)
        assertEquals(listOf("판타지", "성장"), book.tags)

        env.books.updateBook(id, BookDraft(title = "고친 제목", status = BookStatus.COMPLETE, tags = listOf("완결")))
        val updated = env.books.getBook(id)!!
        assertEquals("고친 제목", updated.title)
        assertEquals(BookStatus.COMPLETE, updated.status)
        assertEquals(listOf("완결"), updated.tags)
    }

    @Test
    fun `new books are placed first in manual order`() = runBlocking {
        val a = env.books.createBook(BookDraft(title = "A"))
        val b = env.books.createBook(BookDraft(title = "B"))
        val order = env.books.getAllBooks().sortedBy { it.sortOrder }.map { it.id }
        assertEquals(listOf(b, a), order)

        env.books.reorderBooks(listOf(a, b))
        assertEquals(listOf(a, b), env.books.getAllBooks().sortedBy { it.sortOrder }.map { it.id })
    }

    @Test
    fun `chapters keep order and saving updates counts and book time`() = runBlocking {
        val bookId = env.books.createBook(BookDraft(title = "작품"))
        val c1 = env.chapters.createChapter(bookId, "1화")
        val c2 = env.chapters.createChapter(bookId, "2화")
        assertEquals(listOf(c1, c2), env.chapters.getChapterMetas(bookId).map { it.id })

        env.now += 60_000
        val stats = env.saveContent(c1, "**안녕** 하세요\n\n![그림](images/x.jpg)")
        assertEquals(6, stats!!.characters)
        val chapter = env.chapters.getChapter(c1)!!
        assertEquals("**안녕** 하세요\n\n![그림](images/x.jpg)", chapter.markdownContent) // 원본 그대로
        assertEquals(6, chapter.wordCount)
        assertEquals(env.now, env.books.getBook(bookId)!!.updatedAt)

        val summary = env.books.observeBookSummaries().first().single()
        assertEquals(2, summary.chapterCount)
        assertEquals(6, summary.totalWordCount)

        env.chapters.reorderChapters(bookId, listOf(c2, c1))
        assertEquals(listOf(c2, c1), env.chapters.getChapterMetas(bookId).map { it.id })
    }

    @Test
    fun `saving a deleted chapter reports failure`() = runBlocking {
        assertNull(env.saveContent("missing", "글"))
    }

    @Test
    fun `full text search finds body text`() = runBlocking {
        val bookId = env.books.createBook(BookDraft(title = "검색 작품"))
        val c = env.chapters.createChapter(bookId, "1화")
        env.saveContent(c, "아주 긴 앞부분 ".repeat(20) + "찾을단어 가 여기 있다")
        val hits = env.chapters.search("찾을단어")
        assertEquals(1, hits.size)
        assertEquals("검색 작품", hits[0].bookTitle)
        assertTrue(hits[0].snippet.contains("찾을단어"))
        assertTrue(env.chapters.search("없는단어").isEmpty())
    }

    @Test
    fun `search ignores English case but matches Korean and titles as is`() = runBlocking {
        val bookId = env.books.createBook(BookDraft(title = "작품"))
        val c = env.chapters.createChapter(bookId, "프롤로그")
        env.saveContent(c, "본문 중간에 PDF 라는 말과 50% 할인이 있다")
        assertEquals(1, env.chapters.search("pdf").size)
        assertEquals(1, env.chapters.search("Pdf 라는").size)
        assertEquals(1, env.chapters.search("50%").size)
        assertEquals(1, env.chapters.search("프롤로그").size) // 제목
        assertTrue(env.chapters.search("51%").isEmpty())
    }

    @Test
    fun `deleting a chapter removes only images nobody else uses`() = runBlocking {
        val bookId = env.books.createBook(BookDraft(title = "작품"))
        val c1 = env.chapters.createChapter(bookId, "1화")
        val c2 = env.chapters.createChapter(bookId, "2화")
        val only = env.createImageFile("only.jpg")
        val shared = env.createImageFile("shared.jpg")
        env.images.register(bookId, c1, only)
        env.images.register(bookId, c1, shared)
        env.saveContent(c1, "![a]($only)\n\n![b]($shared)")
        env.saveContent(c2, "![b]($shared)")

        env.deleteChapter(c1)

        assertNull(env.chapters.getChapter(c1))
        assertFalse(env.fileExists(only))
        assertNull(env.images.getByPath(only))
        assertTrue(env.fileExists(shared))
        assertNotNull(env.images.getByPath(shared))
    }

    @Test
    fun `deleting a book keeps images used by another book`() = runBlocking {
        val a = env.books.createBook(BookDraft(title = "A"))
        val b = env.books.createBook(BookDraft(title = "B"))
        val cover = env.createImageFile("cover.jpg")
        val sharedImg = env.createImageFile("shared.jpg")
        env.books.setCover(a, cover)
        env.images.register(a, null, cover)
        env.images.register(a, null, sharedImg)
        val cb = env.chapters.createChapter(b, "B-1")
        env.saveContent(cb, "![s]($sharedImg)")

        env.deleteBook(a)

        assertNull(env.books.getBook(a))
        assertFalse(env.fileExists(cover))
        assertTrue(env.fileExists(sharedImg))
        assertEquals(b, env.images.getByPath(sharedImg)!!.bookId)
    }

    @Test
    fun `orphan cleanup respects grace period and references`() = runBlocking {
        val bookId = env.books.createBook(BookDraft(title = "작품"))
        val c = env.chapters.createChapter(bookId, "1화")
        val referenced = env.createImageFile("ref.jpg")
        val orphan = env.createImageFile("orphan.jpg")
        env.saveContent(c, "![r]($referenced)")
        // 파일 수정 시각보다 충분히 뒤로 시계를 옮긴다
        env.now = System.currentTimeMillis() + 2 * 60 * 60 * 1000

        assertEquals(1, env.images.cleanupOrphanFiles(graceMillis = 60 * 60 * 1000))
        assertTrue(env.fileExists(referenced))
        assertFalse(env.fileExists(orphan))

        val fresh = env.createImageFile("fresh.jpg")
        env.now = System.currentTimeMillis()
        assertEquals(0, env.images.cleanupOrphanFiles(graceMillis = 60 * 60 * 1000))
        assertTrue(env.fileExists(fresh))
    }
}
