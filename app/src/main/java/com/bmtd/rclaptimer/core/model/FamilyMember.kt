package com.bmtd.rclaptimer.core.model

/**
 * A person who can participate in family games and tournaments.
 * IDs are stable UUID strings so records remain portable between devices.
 */
data class FamilyMember(
    val id: String,
    val displayName: String,
    val avatarUri: String? = null,
    val isActive: Boolean = true,
    val createdAtEpochMillis: Long
)
