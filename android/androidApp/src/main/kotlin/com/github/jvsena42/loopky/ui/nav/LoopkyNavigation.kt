package com.github.jvsena42.loopky.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.github.jvsena42.loopky.ui.decks.DeckDetailRoute
import com.github.jvsena42.loopky.ui.decks.DeckEditorRoute
import com.github.jvsena42.loopky.ui.decks.EditCardRoute
import com.github.jvsena42.loopky.ui.importflow.AskAiRoute
import com.github.jvsena42.loopky.ui.importflow.BulkImportRoute
import com.github.jvsena42.loopky.ui.importflow.PasteRoute
import com.github.jvsena42.loopky.ui.importflow.PublishDeckRoute
import com.github.jvsena42.loopky.ui.importflow.TriageEditCardRoute
import com.github.jvsena42.loopky.ui.importflow.TriageRoute
import com.github.jvsena42.loopky.ui.settings.SettingsRoute
import com.github.jvsena42.loopky.ui.study.StudySessionRoute

/**
 * [pendingOpen] is what the app was opened with — a `pubky://` address or a deck file. It is held
 * rather than navigated to immediately: a cold start lands on onboarding while the session is
 * restored, and pushing a profile on top of that would put an unusable screen behind the sign-in
 * flow. [onPendingOpenHandled] fires once it is consumed, so a second tap still opens it.
 */
@Composable
internal fun LoopkyNavHost(
    pendingOpen: PendingOpen? = null,
    onPendingOpenHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    val currentPendingHandled by rememberUpdatedState(onPendingOpenHandled)

    /**
     * Whether the launch has already been routed off the onboarding screen.
     *
     * Onboarding is the start destination because the persisted session can only be read
     * asynchronously, so every launch lands here first and then steps aside. This flips as soon as it
     * does, which is what tells the *second* and later arrivals apart from the first: those are all
     * deliberate (the guest banner, a sign-in prompt, signing out), and a screen that steps aside
     * when it is asked for is a screen that cannot be reached.
     *
     * Held here rather than as a nav argument so the existing `navigateTo(Routes.ONBOARDING)` call
     * sites keep their duplicate-destination guard, which compares against the bare route pattern.
     */
    var launchRouted by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pendingOpen, currentRoute) {
        if (pendingOpen == null || currentRoute == null || currentRoute == Routes.ONBOARDING) {
            return@LaunchedEffect
        }
        navController.routePendingOpen(pendingOpen, onHandled = currentPendingHandled)
    }

    NavHost(navController = navController, startDestination = Routes.MAIN) {
        composable(
            route = Routes.MAIN,
            arguments = listOf(
                navArgument("guest") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
            ),
        ) { entry ->
            MainScreen(
                isGuest = false,
                // Pushed rather than replacing, so "Not now" and the back gesture both land the
                // visitor back where they were browsing. Everything that *completes* a sign-in
                // clears the whole stack — see [goHomeSignedIn] — so the guest shell underneath
                // can never be returned to once there is an account.
                onSignIn = {},
                onNavigateDeckDetail = { deckId, author ->
                    navController.navigateTo(Routes.deckDetail(deckId, author))
                },
                onNavigateCreateDeck = {
                    // Deck creation always starts at the Paste import flow.
                    navController.navigateTo(Routes.IMPORT_PASTE)
                },
                onNavigateImport = {
                    navController.navigateTo(Routes.IMPORT_PASTE)
                },
                onNavigateImportFile = {
                    navController.navigateTo(Routes.IMPORT_BULK, pattern = Routes.IMPORT_BULK_ROUTE)
                },
                onNavigateAskAi = { navController.navigateTo(Routes.IMPORT_ASK_AI) },
                onNavigateTag = { tag -> navController.navigateTo(Routes.tagBrowse(tag)) },
                onNavigateStudy = { deckId ->
                    navController.navigateTo(Routes.study(deckId))
                },
                onNavigateSettings = {
                    navController.navigateTo(Routes.settings())
                },
                onSignOut = {},
            )
        }
        composable(
            route = Routes.SETTINGS,
            arguments = listOf(
                navArgument("focus") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            SettingsRoute(
                onBack = { navController.popBackStack() },
                onSignedOut = {},
                focus = entry.arguments?.getString("focus"),
                onBackUpNow = {},
                onOpenBlockedUsers = {},
                onOpenSessions = {},
            )
        }
        composable(
            route = Routes.DECK_DETAIL,
            arguments = listOf(
                navArgument("deckId") { type = NavType.StringType },
                navArgument("author") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            val deckId = backStackEntry.arguments?.getString("deckId") ?: return@composable
            val author = backStackEntry.arguments?.getString("author")
            DeckDetailRoute(
                deckId = deckId,
                authorPubky = author,
                onBack = { navController.popBackStack() },
                onEditDeck = { id -> navController.navigateTo(Routes.deckEditor(id)) },
                onEditCard = { dId, cId -> navController.navigateTo(Routes.editCard(dId, cId)) },
                onStudy = { id -> navController.navigateTo(Routes.study(id)) },
                onStudyGrade = { id, grade -> navController.navigateTo(Routes.studyGrade(id, grade.name)) },
                onPreview = { id -> navController.navigateTo(Routes.studyPreview(id, author)) },
                onSignIn = {},
                onOpenTag = { tag -> navController.navigateTo(Routes.tagBrowse(tag)) },
                onOpenProfile = {},
                // The clone is what the user now owns, so replace the source in the back stack
                // rather than stacking a near-identical screen on top of it.
                onOpenClone = { id ->
                    navController.popBackStack()
                    navController.navigateTo(Routes.deckDetail(id))
                },
            )
        }
        composable(
            route = Routes.TAG_BROWSE,
            arguments = listOf(navArgument("tag") { type = NavType.StringType }),
        ) { backStackEntry ->
            val tag = backStackEntry.arguments?.getString("tag") ?: return@composable
            com.github.jvsena42.loopky.ui.decks.PrivateTagRoute(
                tag = tag,
                onBack = { navController.popBackStack() },
                onStudy = { grade, shuffled -> navController.navigateTo(Routes.studyTag(tag, grade?.name, shuffled)) },
                onOpenDeck = { deckId -> navController.navigateTo(Routes.deckDetail(deckId, null)) },
            )
        }
        composable(
            route = Routes.DECK_EDITOR,
            arguments = listOf(navArgument("deckId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val deckId = backStackEntry.arguments?.getString("deckId")
            DeckEditorRoute(
                deckId = deckId,
                onBack = { navController.popBackStack() },
                onEditCard = { dId, cId -> navController.navigateTo(Routes.editCard(dId, cId)) },
                onNewCard = { dId -> navController.navigateTo(Routes.newCard(dId)) },
                onSaved = { savedDeckId ->
                    navController.popBackStack()
                    // Replaces the deck screen the editor was opened from: it still shows the deck
                    // as it was, and Back would go through it.
                    val openedFromDetail = navController.currentDestination?.route == Routes.DECK_DETAIL
                    navController.navigateTo(Routes.deckDetail(savedDeckId)) {
                        if (openedFromDetail) popUpTo(Routes.DECK_DETAIL) { inclusive = true }
                    }
                },
                onOpenSettings = { navController.navigateTo(Routes.settings(Routes.SETTINGS_FOCUS_UNSPLASH)) },
                onSignedOut = {},
            )
        }
        composable(Routes.IMPORT_PASTE) {
            PasteRoute(
                onCancel = { navController.popBackStack() },
                onNext = { navController.navigateTo(Routes.IMPORT_TRIAGE) },
            )
        }
        composable(Routes.IMPORT_ASK_AI) {
            AskAiRoute(
                onBack = { navController.popBackStack() },
                onReview = { navController.navigateTo(Routes.IMPORT_TRIAGE) },
            )
        }
        composable(
            route = Routes.IMPORT_BULK_ROUTE,
            arguments = listOf(
                navArgument("request") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            // Straight to the shared commit screen: a file import is confirmed once on the
            // summary, not card-by-card through triage.
            BulkImportRoute(
                answering = backStackEntry.arguments?.getString("request"),
                incoming = (pendingOpen as? PendingOpen.File)?.state,
                onIncomingHandled = currentPendingHandled,
                onBack = { navController.popBackStack() },
                onContinue = { navController.navigateTo(Routes.IMPORT_PUBLISH) },
            )
        }
        composable(Routes.IMPORT_TRIAGE) {
            TriageRoute(
                onBack = { navController.popBackStack() },
                onEditCard = { rowIndex -> navController.navigateTo(Routes.triageEditCard(rowIndex)) },
                onNext = { navController.navigateTo(Routes.IMPORT_PUBLISH) },
            )
        }
        composable(
            route = Routes.IMPORT_TRIAGE_EDIT,
            arguments = listOf(navArgument("rowIndex") { type = NavType.IntType }),
        ) { backStackEntry ->
            val rowIndex = backStackEntry.arguments?.getInt("rowIndex") ?: return@composable
            TriageEditCardRoute(
                rowIndex = rowIndex,
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigateTo(Routes.settings(Routes.SETTINGS_FOCUS_UNSPLASH)) },
            )
        }
        composable(Routes.IMPORT_PUBLISH) {
            PublishDeckRoute(
                onBack = { navController.popBackStack() },
                onPublished = { deckId ->
                    // Pop both import screens and navigate to deck detail
                    navController.popBackStack(Routes.MAIN, inclusive = false)
                    navController.navigateTo(Routes.deckDetail(deckId))
                },
                onOpenSettings = { navController.navigateTo(Routes.settings(Routes.SETTINGS_FOCUS_UNSPLASH)) },
                onSignedOut = {},
            )
        }
        cardEditorDestinations(navController)
        composable(
            route = Routes.STUDY,
            arguments = listOf(
                navArgument("deckId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("studyTag") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("shuffleTag") {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument("grade") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("preview") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("author") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            val deckId = backStackEntry.arguments?.getString("deckId")
            StudySessionRoute(
                deckId = deckId,
                isPreview = backStackEntry.arguments?.getString("preview").toBoolean(),
                previewAuthorPubky = backStackEntry.arguments?.getString("author"),
                initialGrade = com.github.jvsena42.loopky.domain.model.SrsGrade.entries.firstOrNull { it.name == backStackEntry.arguments?.getString("grade") },
                studyTag = backStackEntry.arguments?.getString("studyTag"),
                shuffleTag = backStackEntry.arguments?.getBoolean("shuffleTag") == true,
                onClose = { navController.popBackStack() },
                onSignIn = {},
            )
        }
    }
}

/**
 * The card editor, reached either on an existing card or on one that does not exist yet. Two routes
 * rather than a flag on one: the "new" route has a segment fewer, so the two patterns cannot both
 * match the same URL.
 */
private fun NavGraphBuilder.cardEditorDestinations(navController: NavHostController) {
    composable(
        route = Routes.EDIT_CARD,
        arguments = listOf(
            navArgument("deckId") { type = NavType.StringType },
            navArgument("cardId") { type = NavType.StringType },
        ),
    ) { backStackEntry ->
        val deckId = backStackEntry.arguments?.getString("deckId") ?: return@composable
        val cardId = backStackEntry.arguments?.getString("cardId") ?: return@composable
        EditCardRoute(
            deckId = deckId,
            cardId = cardId,
            onBack = { navController.popBackStack() },
            onOpenSettings = { navController.navigateTo(Routes.settings(Routes.SETTINGS_FOCUS_UNSPLASH)) },
        )
    }
    composable(
        route = Routes.NEW_CARD,
        arguments = listOf(navArgument("deckId") { type = NavType.StringType }),
    ) { backStackEntry ->
        val deckId = backStackEntry.arguments?.getString("deckId") ?: return@composable
        // Blank card id: the editor mints one and appends the card on save.
        EditCardRoute(
            deckId = deckId,
            cardId = "",
            onBack = { navController.popBackStack() },
            onOpenSettings = { navController.navigateTo(Routes.settings(Routes.SETTINGS_FOCUS_UNSPLASH)) },
        )
    }
}

private fun NavController.routePendingOpen(pendingOpen: PendingOpen, onHandled: () -> Unit) {
    if (pendingOpen is PendingOpen.File) navigateTo(Routes.IMPORT_BULK, pattern = Routes.IMPORT_BULK_ROUTE)
}
