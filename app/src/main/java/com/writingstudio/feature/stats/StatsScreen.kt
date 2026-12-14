package com.writingstudio.feature.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.writingstudio.appViewModel
import com.writingstudio.core.common.Formatters
import com.writingstudio.core.design.AppTopBar
import com.writingstudio.core.design.EmptyState
import com.writingstudio.domain.model.BookStatus
import com.writingstudio.domain.model.BookSummary
import com.writingstudio.domain.repository.BookRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class StatsViewModel(books: BookRepository) : ViewModel() {
    data class UiState(
        val loading: Boolean = true,
        val totalChars: Int = 0,
        val bookCount: Int = 0,
        val chapterCount: Int = 0,
        val completeCount: Int = 0,
        val books: List<BookSummary> = emptyList(),
    ) {
        val maxChars: Int get() = books.maxOfOrNull { it.totalWordCount } ?: 0
    }

    val state: StateFlow<UiState> = books.observeBookSummaries().map { list ->
        UiState(
            loading = false,
            totalChars = list.sumOf { it.totalWordCount },
            bookCount = list.size,
            chapterCount = list.sumOf { it.chapterCount },
            completeCount = list.count { it.book.status == BookStatus.COMPLETE },
            books = list.sortedByDescending { it.totalWordCount },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())
}

@Composable
fun StatsScreen(modifier: Modifier, onOpenBook: (String) -> Unit) {
    val vm = appViewModel { StatsViewModel(it.bookRepository) }
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(modifier = modifier, topBar = { AppTopBar(title = "통계", onBack = null) }) { padding ->
        if (!state.loading && state.bookCount == 0) {
            EmptyState(
                icon = Icons.Outlined.BarChart,
                title = "아직 통계가 없어요",
                message = "작품을 만들고 글을 쓰면 글자 수가 여기에 모입니다.",
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp)) {
                        Text("전체 본문 글자 수", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Formatters.chars(state.totalChars), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Markdown 기호·이미지 경로를 뺀 공백 포함 글자 수",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("작품", Formatters.count(state.bookCount), Modifier.weight(1f))
                    StatTile("챕터", Formatters.count(state.chapterCount), Modifier.weight(1f))
                    StatTile("완결", Formatters.count(state.completeCount), Modifier.weight(1f))
                }
            }
            item {
                Text(
                    "작품별",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            items(state.books, key = { it.book.id }) { summary ->
                val fraction = if (state.maxChars == 0) 0f else summary.totalWordCount.toFloat() / state.maxChars
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onOpenBook(summary.book.id) }
                        .padding(vertical = 6.dp),
                ) {
                    Row {
                        Text(
                            summary.book.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${Formatters.chars(summary.totalWordCount)} · 챕터 ${summary.chapterCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                                .height(6.dp)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp), modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}
