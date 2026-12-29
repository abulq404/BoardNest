package com.example.data

import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import kotlinx.serialization.Serializable

@Serializable
enum class AchievementId(
    val title: String,
    val description: String
) {
    FIRST_WIN("First Win", "Win your first match"),
    WIN_STREAK_5("5-Win Streak", "Win 5 matches in a row"),
    LUDO_CHAMPION("Ludo Champion", "Win a Ludo match"),
    BEAD_COLLECTOR("Bead Collector", "Win a Sholo Guti match"),
    BOX_ARCHITECT("Box Architect", "Win a Dots & Boxes match"),
    QUEEN_HUNTER("Queen Hunter", "Win a Carrom match"),
    CHECKMATE_MASTER("Checkmate Master", "Win a Chess match"),
    TWIST_TACTICIAN("Twist Tactician", "Win a Tic-Tac-Toe match"),
    BLUETOOTH_RIVAL("Bluetooth Rival", "Win a Bluetooth match"),
    ALL_ROUNDER("All-Rounder", "Win all 6 games")
}

@Serializable
data class AchievementEvaluation(
    val unlocked: Set<AchievementId>,
    val newlyUnlocked: Set<AchievementId>,
    val distinctGamesWonCount: Int
) {
    fun allRounderProgressLabel(): String = "$distinctGamesWonCount of 6 games won"
}

/**
 * Pure-JVM offline achievement evaluator across all 10 gold badges.
 */
object AchievementEvaluator {
    fun evaluate(
        records: List<MatchRecord>,
        previouslyUnlocked: Set<AchievementId> = emptySet()
    ): AchievementEvaluation {
        val valid = records.filter { it.turns > 0 }
        val wins = valid.filter { !it.isDraw && it.wonByHuman }
        val stats = StatsAndRivalry.computeAggregate(valid)
        val gamesWon = wins.map { it.gameId }.toSet()

        val unlocked = mutableSetOf<AchievementId>()
        unlocked.addAll(previouslyUnlocked)

        if (wins.isNotEmpty()) unlocked += AchievementId.FIRST_WIN
        if (stats.bestStreak >= 5) unlocked += AchievementId.WIN_STREAK_5
        if (GameId.LUDO in gamesWon) unlocked += AchievementId.LUDO_CHAMPION
        if (GameId.SHOLO_GUTI in gamesWon) unlocked += AchievementId.BEAD_COLLECTOR
        if (GameId.DOTS_AND_BOXES in gamesWon) unlocked += AchievementId.BOX_ARCHITECT
        if (GameId.CARROM in gamesWon) unlocked += AchievementId.QUEEN_HUNTER
        if (GameId.CHESS in gamesWon) unlocked += AchievementId.CHECKMATE_MASTER
        if (GameId.TIC_TAC_TOE in gamesWon) unlocked += AchievementId.TWIST_TACTICIAN
        if (wins.any { it.mode == MatchMode.BLUETOOTH }) unlocked += AchievementId.BLUETOOTH_RIVAL
        if (gamesWon.size >= GameId.entries.size) unlocked += AchievementId.ALL_ROUNDER

        val newly = unlocked - previouslyUnlocked
        return AchievementEvaluation(
            unlocked = unlocked,
            newlyUnlocked = newly,
            distinctGamesWonCount = gamesWon.size.coerceAtMost(GameId.entries.size)
        )
    }
}
