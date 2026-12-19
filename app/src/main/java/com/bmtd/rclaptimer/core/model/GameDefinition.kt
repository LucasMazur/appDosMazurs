package com.bmtd.rclaptimer.core.model

/**
 * Structured, versioned description of a game.
 * AI-created games should be represented as data and interpreted by the shared engine,
 * never as arbitrary executable code.
 */
data class GameDefinition(
    val id: String,
    val title: String,
    val description: String,
    val category: GameCategory,
    val rulesVersion: Int = 1,
    val scoring: ScoringDefinition,
    val isBuiltIn: Boolean = false,
    val createdAtEpochMillis: Long
)

enum class GameCategory {
    QUIZ,
    CHARADES,
    KARAOKE,
    RC_CARS,
    SPORTS,
    BOARD_GAME,
    PARTY,
    CUSTOM
}

data class ScoringDefinition(
    val pointsForWin: Int = 3,
    val pointsForDraw: Int = 1,
    val pointsForParticipation: Int = 0,
    val lowerScoreWins: Boolean = false
)
