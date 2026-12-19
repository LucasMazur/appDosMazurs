package com.bmtd.rclaptimer.core.model

/** A played instance of a game, optionally attached to a trip tournament. */
data class GameSession(
    val id: String,
    val gameDefinitionId: String,
    val tournamentId: String? = null,
    val status: SessionStatus = SessionStatus.IN_PROGRESS,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long? = null
)

enum class SessionStatus {
    IN_PROGRESS,
    COMPLETED,
    CANCELLED
}

/** Final result for one family member in a session. */
data class ParticipantResult(
    val id: String,
    val sessionId: String,
    val familyMemberId: String,
    val placement: Int? = null,
    val rawScore: Double? = null,
    val pointsAwarded: Int,
    val isWinner: Boolean = false
)

/** A family trip competition spanning multiple game sessions. */
data class Tournament(
    val id: String,
    val title: String,
    val startedAtEpochMillis: Long,
    val endedAtEpochMillis: Long? = null,
    val isActive: Boolean = true
)
