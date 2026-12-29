package com.example.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.MainActivity
import com.example.core.engine.Difficulty
import com.example.core.engine.GameId
import com.example.core.engine.GameSnapshot
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import com.example.data.AppSettings
import com.example.ui.components.GameArtworkIcon
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.BoardNestTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeNavigationAndIconsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun allGameArtworkIconsRenderWithoutError() {
        assertEquals(6, GameId.entries.size)
        composeRule.setContent {
            BoardNestTheme {
                Row {
                    GameId.entries.forEach { gameId ->
                        GameArtworkIcon(gameId = gameId, showResumeBadge = gameId == GameId.DOTS_AND_BOXES)
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun homeCardsResumeDismissSettingsAndComingSoonWorkWithoutConflict() {
        var selectedGame: GameId? = null
        var resumeClicked = 0
        var discardConfirmed = 0
        var settingsClicked = 0

        val fakeSaved = GameSnapshot(
            gameId = GameId.DOTS_AND_BOXES,
            mode = MatchMode.COMPUTER,
            difficulty = Difficulty.MEDIUM,
            seats = listOf(
                PlayerSeat(0, "Player 1", SeatKind.HUMAN, 0),
                PlayerSeat(1, "Computer", SeatKind.COMPUTER, 1),
            ),
            rules = RuleConfig(),
            serializedState = "{}",
            checksum = "abc",
            savedAtEpochMs = 1L,
        )

        composeRule.setContent {
            BoardNestTheme {
                HomeScreen(
                    savedMatch = fakeSaved,
                    settings = AppSettings(),
                    onResumeSaved = { resumeClicked++ },
                    onDiscardSaved = { discardConfirmed++ },
                    onSelectGame = { selectedGame = it },
                    onOpenSettings = { settingsClicked++ },
                )
            }
        }

        // Verify short descriptions replace numeric player-range subtitles
        composeRule.onNodeWithText("Match in progress").assertIsDisplayed()
        composeRule.onNodeWithText("Roll, race & capture").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Strategic 16-bead battle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Connect dots, claim boxes").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Flick striker, pocket coins").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Timeless tactical duel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Three in a row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("2–4 Players").assertDoesNotExist()
        composeRule.onNodeWithText("1–2 Players").assertDoesNotExist()
        composeRule.onNodeWithText("1–4 Players").assertDoesNotExist()

        // Resume card body opens match directly (no conflict with X button)
        composeRule.onNodeWithTag("resume_match_card").performScrollTo().performClick()
        assertEquals(1, resumeClicked)
        assertEquals(0, discardConfirmed)

        // Playable games call onSelectGame
        composeRule.onNodeWithTag("game_card_dots_and_boxes").performScrollTo().performClick()
        assertEquals(GameId.DOTS_AND_BOXES, selectedGame)

        composeRule.onNodeWithTag("game_card_ludo").performScrollTo().performClick()
        assertEquals(GameId.LUDO, selectedGame)

        composeRule.onNodeWithTag("game_card_sholo_guti").performScrollTo().performClick()
        assertEquals(GameId.SHOLO_GUTI, selectedGame)

        // Settings gear opens Settings
        composeRule.onNodeWithTag("settings_icon_button").performScrollTo().performClick()
        assertEquals(1, settingsClicked)

        // All 5 games including Carrom and Chess now call onSelectGame directly (zero Coming soon modal)
        composeRule.onNodeWithTag("game_card_carrom").performScrollTo().performClick()
        assertEquals(GameId.CARROM, selectedGame)

        composeRule.onNodeWithTag("game_card_chess").performScrollTo().performClick()
        assertEquals(GameId.CHESS, selectedGame)

        composeRule.onNodeWithTag("game_card_tic_tac_toe").performScrollTo().performClick()
        assertEquals(GameId.TIC_TAC_TOE, selectedGame)
        composeRule.onNodeWithText("Coming soon").assertDoesNotExist()

        // Trailing X opens discard confirmation dialog without firing resume
        composeRule.onNodeWithTag("resume_dismiss_button").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Discard").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        assertEquals(1, discardConfirmed)
        assertEquals(1, resumeClicked)
        assertTrue(selectedGame != null)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FullActivityNavigationFlowTest {

    @get:Rule
    val activityRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun fullDotsAndBoxesFlowAndSettingsNavigation() {
        activityRule.mainClock.advanceTimeBy(1200L)
        activityRule.waitForIdle()

        // Home -> Dots & Boxes -> Mode -> (instant tap Computer) -> Difficulty -> (instant tap Medium) -> Board
        activityRule.onNodeWithTag("game_card_dots_and_boxes").assertIsDisplayed().performClick()
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("mode_continue_button").assertDoesNotExist()
        activityRule.onNodeWithTag("mode_computer").assertIsDisplayed().performClick()
        activityRule.mainClock.advanceTimeBy(200L)
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("difficulty_play_button").assertDoesNotExist()
        activityRule.onNodeWithTag("difficulty_medium").assertIsDisplayed().performClick()
        activityRule.mainClock.advanceTimeBy(200L)
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("dots_board_canvas").assertIsDisplayed()
        activityRule.onNodeWithTag("undo_button").assertDoesNotExist()

        // Board -> Pause -> Back/Exit without saving -> Home
        activityRule.onNodeWithTag("pause_button").performClick()
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("pause_discard_exit_button").assertIsDisplayed().performClick()
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("confirm_discard_exit_button").assertIsDisplayed().performClick()
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("game_card_dots_and_boxes").assertIsDisplayed()

        // Home -> Settings -> Back
        activityRule.onNodeWithTag("settings_icon_button").performClick()
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("profile_card").assertIsDisplayed()
        activityRule.onNodeWithTag("back_button").performClick()
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("game_card_dots_and_boxes").assertIsDisplayed()

        // Home -> Ludo -> Mode -> verify clean header, no Continue button & renamed preset chips -> Back
        activityRule.onNodeWithTag("game_card_ludo").performScrollTo().performClick()
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("mode_computer").assertIsDisplayed()
        activityRule.onNodeWithTag("mode_continue_button").assertDoesNotExist()
        activityRule.onNodeWithText("2–4 Players").assertDoesNotExist()
        activityRule.onNodeWithText("Quick 1/6").assertDoesNotExist()
        activityRule.onNodeWithText("Custom").performScrollTo().assertIsDisplayed()
        activityRule.onNodeWithText("Quick Start").performScrollTo().performClick()
        activityRule.waitForIdle()
        activityRule.onNodeWithText("Exit yard on 1 or 6").performScrollTo().assertIsDisplayed()
        activityRule.onNodeWithTag("back_button").performScrollTo().performClick()
        activityRule.mainClock.advanceTimeBy(300L)
        activityRule.waitForIdle()

        // Home -> Sholo Guti -> Mode -> Back
        activityRule.onNodeWithTag("game_card_sholo_guti").performScrollTo().performClick()
        activityRule.mainClock.advanceTimeBy(300L)
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("mode_computer").assertIsDisplayed()
        activityRule.onNodeWithTag("mode_continue_button").assertDoesNotExist()
        activityRule.onNodeWithTag("back_button").performScrollTo().performClick()
        activityRule.mainClock.advanceTimeBy(300L)
        activityRule.waitForIdle()

        // Home -> Carrom -> Mode (with 4 presets) -> Back
        activityRule.onNodeWithTag("game_card_carrom").performScrollTo().performClick()
        activityRule.mainClock.advanceTimeBy(400L)
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("mode_computer").assertIsDisplayed()
        activityRule.onNodeWithTag("mode_continue_button").assertDoesNotExist()
        activityRule.onNodeWithTag("carrom_preset_classic").performScrollTo().assertIsDisplayed()
        activityRule.onNodeWithTag("carrom_preset_icf").performScrollTo().assertIsDisplayed()
        activityRule.onNodeWithTag("back_button").performScrollTo().performClick()
        activityRule.mainClock.advanceTimeBy(300L)
        activityRule.waitForIdle()

        // Home -> Chess -> Mode (with clock chips) -> Back
        activityRule.onNodeWithTag("game_card_chess").performScrollTo().performClick()
        activityRule.mainClock.advanceTimeBy(400L)
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("mode_computer").assertIsDisplayed()
        activityRule.onNodeWithTag("mode_continue_button").assertDoesNotExist()
        activityRule.onNodeWithTag("chess_clock_600").performScrollTo().assertIsDisplayed()
        activityRule.onNodeWithTag("back_button").performScrollTo().performClick()
        activityRule.mainClock.advanceTimeBy(300L)
        activityRule.waitForIdle()
        activityRule.onNodeWithTag("game_card_ludo").performScrollTo().assertIsDisplayed()
    }
}
