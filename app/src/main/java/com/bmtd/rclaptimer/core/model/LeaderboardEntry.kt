package com.bmtd.rclaptimer.core.model

/** Aggregated standing for a family member across completed game sessions. */
data class LeaderboardEntry(
    val familyMemberId: String,
    val displayName: String,
    val totalPoints: Int,
    val gamesPlayed: Int,
    val wins: Int
)
