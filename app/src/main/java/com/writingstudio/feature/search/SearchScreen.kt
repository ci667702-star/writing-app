package com.writingstudio.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.writingstudio.appViewModel
import com.writingstudio.core.design.BookCover
import com.writingstudio.domain.model.BookSummary
import com.writingstudio.domain.model.SearchHit
import com.writingstudio.domain.repository.BookRepository
import com.writingstudio.domain.repository.ChapterRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

class SearchViewModel(
    books: BookRepository,
    private val chapters: ChapterRepository,
) : ViewModel() {

    data class Results(
        val query: String = "",
        val books: List<BookSummary> = emptyList(),
        val chapters: List<SearchHit> = emptyList(),
    )

    val query = MutableStateFlow("")

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val results: StateFlow<Results> = combine(query.debounce(250), books.observeBookSummaries()) { q, all -> q.trim() to all }
        .mapLatest { (q, all) ->
            if (q.isEmpty()) {
                Results()
            } else {
                Results(
                    query = q,
                    books = all.filter { matches(it, q) },
                    chapters = chapters.search(q),
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Results())

    private fun matches(summary: BookSummary, q: String): Boolean {
        val book = summary.book
        return listOfNotNull(book.title, book.author, book.description, book.genre).any { it.contains(q, ignoreCase = true) } ||
            book.tags.any { it.contains(q.removePrefix("#"), ignoreCase = true) }
    }
}

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenBook: (String) -> Unit,
    onOpenChapter: (chapterId: String, query: String) -> Unit,
) {
    val vm = appViewModel { SearchViewModel(it.bookRepository, it.chapterRepository) }
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().height(60.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로") }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(40.dp)
                                .padding(end = 4.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {}
                            if (query.isEmpty()) {
                                Text(
                                    "제목, 태그, 본문 내용",
                                    color = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { vm.query.value = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).focusRequester(focusRequester),
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { vm.query.value = "" }) { Icon(Icons.Filled.Close, contentDescription = "지우기") }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
        ) {
            if (results.query.isNotEmpty() && results.books.isEmpty() && results.chapters.isEmpty()) {
                item {
                    Text(
                        "'${results.query}'에 대한 결과가 없어요.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            if (results.books.isNotEmpty()) {
                item { SectionTitle("작품 ${results.books.size}") }
                items(results.books, key = { "b-" + it.book.id }) { summary ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenBook(summary.book.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BookCover(summary.book.coverImagePath, Modifier.width(36.dp).height(48.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(highlight(summary.book.title, results.query), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val tags = summary.book.tags.joinToString(" ") { "#$it" }
                            Text(
                                listOf(summary.book.author, summary.book.genre.orEmpty(), tags).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (results.chapters.isNotEmpty()) {
                item { SectionTitle("본문 ${results.chapters.size}") }
                items(results.chapters, key = { "c-" + it.chapterId }) { hit ->
                    Column(
                        Modifier.fillMaxWidth().clickable { onOpenChapter(hit.chapterId, results.query) }.padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(
                            "${hit.chapterTitle} · ${hit.bookTitle}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            highlight(cleanSnippet(hit.snippet), results.query),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 20.dp))
                }
            }
        }
    }
}

private val imagePattern = Regex("""!\[[^\]]*]\([^)]*\)""")
private val linkPattern = Regex("""\[([^\]]*)]\([^)]*\)""")
private val blockMarkPattern = Regex("""(?m)^\s*(#{1,6}|>|[-*+]|\d+\.)\s+|^\s*(---|\*\*\*)\s*$""")
private val inlineMarkPattern = Regex("""\*\*|__|~~|`|\*""")
private val spacePattern = Regex("""\s+""")

/** 검색 결과 미리보기용: Markdown 기호를 걷어 낸 한 줄 텍스트 (원문은 바꾸지 않음) */
internal fun cleanSnippet(raw: String): String = raw
    .replace(imagePattern, " ")
    .replace(linkPattern, "$1")
    .replace(blockMarkPattern, " ")
    .replace(inlineMarkPattern, "")
    .replace(spacePattern, " ")
    .trim()

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun highlight(text: String, query: String): AnnotatedString {
    val color = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        append(text)
        if (query.isEmpty()) return@buildAnnotatedString
        var index = text.indexOf(query, ignoreCase = true)
        while (index >= 0) {
            addStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold), index, index + query.length)
            index = text.indexOf(query, index + query.length, ignoreCase = true)
        }
    }
}
