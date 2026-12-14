package com.writingstudio.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.writingstudio.feature.backup.BackupScreen
import com.writingstudio.feature.book.BookDetailScreen
import com.writingstudio.feature.book.BookEditScreen
import com.writingstudio.feature.book.BookImagesScreen
import com.writingstudio.feature.editor.EditorScreen
import com.writingstudio.feature.export.ExportScreen
import com.writingstudio.feature.main.MainScreen
import com.writingstudio.feature.reader.ReaderScreen
import com.writingstudio.feature.search.SearchScreen
import com.writingstudio.feature.settings.HelpScreen
import kotlinx.serialization.Serializable

@Serializable data object MainRoute
@Serializable data class BookDetailRoute(val bookId: String)
@Serializable data class BookEditRoute(val bookId: String? = null)
@Serializable data class EditorRoute(val chapterId: String, val query: String? = null)
@Serializable data class ReaderRoute(val chapterId: String)
@Serializable data class BookImagesRoute(val bookId: String)
@Serializable data class ExportRoute(val bookId: String)
@Serializable data object BackupRoute
@Serializable data object SearchRoute
@Serializable data object HelpRoute

/** 빠르게 두 번 눌러도 첫 화면이 사라지지 않도록 */
private fun NavController.safePop() {
    if (previousBackStackEntry != null) popBackStack()
}

@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    NavHost(
        navController = nav,
        startDestination = MainRoute,
        // 과한 애니메이션 없이 짧은 페이드만
        enterTransition = { fadeIn(tween(150)) },
        exitTransition = { fadeOut(tween(150)) },
        popEnterTransition = { fadeIn(tween(150)) },
        popExitTransition = { fadeOut(tween(150)) },
    ) {
        composable<MainRoute> {
            MainScreen(
                onOpenBook = { nav.navigate(BookDetailRoute(it)) },
                onCreateBook = { nav.navigate(BookEditRoute(null)) },
                onEditBook = { nav.navigate(BookEditRoute(it)) },
                onOpenChapter = { nav.navigate(EditorRoute(it)) },
                onSearch = { nav.navigate(SearchRoute) },
                onBackup = { nav.navigate(BackupRoute) },
                onHelp = { nav.navigate(HelpRoute) },
            )
        }
        composable<BookDetailRoute> { entry ->
            val route = entry.toRoute<BookDetailRoute>()
            BookDetailScreen(
                bookId = route.bookId,
                onBack = { nav.safePop() },
                onEditInfo = { nav.navigate(BookEditRoute(route.bookId)) },
                onOpenChapter = { nav.navigate(EditorRoute(it)) },
                onRead = { nav.navigate(ReaderRoute(it)) },
                onManageImages = { nav.navigate(BookImagesRoute(route.bookId)) },
                onExport = { nav.navigate(ExportRoute(route.bookId)) },
            )
        }
        composable<BookEditRoute> { entry ->
            val route = entry.toRoute<BookEditRoute>()
            BookEditScreen(
                bookId = route.bookId,
                onBack = { nav.safePop() },
                onSaved = { savedId ->
                    if (route.bookId == null) {
                        nav.navigate(BookDetailRoute(savedId)) { popUpTo<BookEditRoute> { inclusive = true } }
                    } else {
                        nav.safePop()
                    }
                },
            )
        }
        composable<EditorRoute> { entry ->
            val route = entry.toRoute<EditorRoute>()
            EditorScreen(
                chapterId = route.chapterId,
                initialQuery = route.query,
                onBack = { nav.safePop() },
                onOpenReader = { chapterId ->
                    nav.navigate(ReaderRoute(chapterId)) { popUpTo<EditorRoute> { inclusive = true } }
                },
            )
        }
        composable<ReaderRoute> { entry ->
            val route = entry.toRoute<ReaderRoute>()
            ReaderScreen(
                chapterId = route.chapterId,
                onBack = { nav.safePop() },
                onEdit = { chapterId ->
                    nav.navigate(EditorRoute(chapterId)) { popUpTo<ReaderRoute> { inclusive = true } }
                },
            )
        }
        composable<BookImagesRoute> { entry ->
            BookImagesScreen(bookId = entry.toRoute<BookImagesRoute>().bookId, onBack = { nav.safePop() })
        }
        composable<ExportRoute> { entry ->
            ExportScreen(bookId = entry.toRoute<ExportRoute>().bookId, onBack = { nav.safePop() })
        }
        composable<BackupRoute> {
            BackupScreen(onBack = { nav.safePop() })
        }
        composable<SearchRoute> {
            SearchScreen(
                onBack = { nav.safePop() },
                onOpenBook = { nav.navigate(BookDetailRoute(it)) },
                onOpenChapter = { chapterId, query -> nav.navigate(EditorRoute(chapterId, query)) },
            )
        }
        composable<HelpRoute> {
            HelpScreen(onBack = { nav.safePop() })
        }
    }
}
