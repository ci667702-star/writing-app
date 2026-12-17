package com.writingstudio.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(val label: String) { SYSTEM("시스템"), LIGHT("라이트"), DARK("다크") }

@Serializable
enum class FontChoice(val label: String) { SANS("고딕"), SERIF("명조"), MONO("고정폭") }

@Serializable
enum class ReaderTheme(val label: String) { SYSTEM("앱 테마"), PAPER("종이"), SEPIA("세피아"), DARK("어둡게") }

@Serializable
enum class LibrarySort(val label: String) {
    UPDATED("최근 수정순"),
    CREATED("만든 날짜순"),
    TITLE("제목순"),
    MANUAL("직접 정렬"),
}

@Serializable
enum class LibraryLayout { GRID, LIST }

/**
 * 앱 설정. DataStore 에 JSON 으로 저장되며, 필드를 추가해도 기본값으로 안전하게 읽힌다.
 */
@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    // 글쓰기
    val editorFont: FontChoice = FontChoice.SANS,
    val editorFontSize: Int = 17,
    val editorLineSpacing: Float = 1.6f,
    val autosaveEnabled: Boolean = true,
    val autosaveDelaySeconds: Int = 2,
    /** 에디터 도구 막대에서 숨긴 버튼 id (feature/editor/ToolbarTools.kt, 웹앱 lib/toolbar.ts 와 같다) */
    val editorToolbarHidden: List<String> = emptyList(),
    // 읽기
    val readerFont: FontChoice = FontChoice.SERIF,
    val readerFontSize: Int = 18,
    val readerLineSpacing: Float = 1.8f,
    val readerMarginDp: Int = 24,
    val readerMaxWidthDp: Int = 640,
    val readerTheme: ReaderTheme = ReaderTheme.PAPER,
    // 작품
    val defaultAuthor: String = "",
    val librarySort: LibrarySort = LibrarySort.UPDATED,
    val libraryLayout: LibraryLayout = LibraryLayout.GRID,
    // 상태
    val lastEditedChapterId: String? = null,
    val lastBackupAt: Long? = null,
    val helpSeen: Boolean = false,
    // PDF
    val pdfOptions: PdfOptions = PdfOptions(),
) {
    companion object {
        const val MIN_EDITOR_FONT = 13
        const val MAX_EDITOR_FONT = 26
        const val MIN_READER_FONT = 13
        const val MAX_READER_FONT = 30
    }
}
