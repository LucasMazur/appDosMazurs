package com.bmtd.rclaptimer.core.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.bmtd.rclaptimer.core.model.FamilyMember
import com.bmtd.rclaptimer.core.model.GameCategory
import com.bmtd.rclaptimer.core.model.GameDefinition
import com.bmtd.rclaptimer.core.model.GameSession
import com.bmtd.rclaptimer.core.model.LeaderboardEntry
import com.bmtd.rclaptimer.core.model.ParticipantResult
import com.bmtd.rclaptimer.core.model.ScoringDefinition
import com.bmtd.rclaptimer.core.model.SessionStatus
import com.bmtd.rclaptimer.core.model.Tournament

/**
 * Offline-first SQLite persistence for APP DOS MAZURS.
 *
 * The existing RC garage database remains separate and untouched.
 * Result rows are retained as historical snapshots after a session completes.
 */
class FamilyCompetitionDb(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE family_members (
                id TEXT PRIMARY KEY NOT NULL,
                display_name TEXT NOT NULL,
                avatar_uri TEXT,
                is_active INTEGER NOT NULL DEFAULT 1,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE game_definitions (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                category TEXT NOT NULL,
                rules_version INTEGER NOT NULL DEFAULT 1,
                points_for_win INTEGER NOT NULL DEFAULT 3,
                points_for_draw INTEGER NOT NULL DEFAULT 1,
                points_for_participation INTEGER NOT NULL DEFAULT 0,
                lower_score_wins INTEGER NOT NULL DEFAULT 0,
                is_built_in INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE tournaments (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                started_at INTEGER NOT NULL,
                ended_at INTEGER,
                is_active INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE game_sessions (
                id TEXT PRIMARY KEY NOT NULL,
                game_definition_id TEXT NOT NULL,
                tournament_id TEXT,
                status TEXT NOT NULL,
                started_at INTEGER NOT NULL,
                finished_at INTEGER,
                FOREIGN KEY(game_definition_id) REFERENCES game_definitions(id) ON DELETE RESTRICT,
                FOREIGN KEY(tournament_id) REFERENCES tournaments(id) ON DELETE SET NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE participant_results (
                id TEXT PRIMARY KEY NOT NULL,
                session_id TEXT NOT NULL,
                family_member_id TEXT NOT NULL,
                placement INTEGER,
                raw_score REAL,
                points_awarded INTEGER NOT NULL DEFAULT 0,
                is_winner INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(session_id) REFERENCES game_sessions(id) ON DELETE CASCADE,
                FOREIGN KEY(family_member_id) REFERENCES family_members(id) ON DELETE RESTRICT,
                UNIQUE(session_id, family_member_id)
            )
            """.trimIndent()
        )

        db.execSQL("CREATE INDEX idx_sessions_tournament ON game_sessions(tournament_id)")
        db.execSQL("CREATE INDEX idx_sessions_game ON game_sessions(game_definition_id)")
        db.execSQL("CREATE INDEX idx_results_member ON participant_results(family_member_id)")
        db.execSQL("CREATE INDEX idx_results_session ON participant_results(session_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema changes must be additive migrations to preserve history.
    }

    fun saveFamilyMember(member: FamilyMember) {
        val values = ContentValues().apply {
            put("id", member.id)
            put("display_name", member.displayName)
            put("avatar_uri", member.avatarUri)
            put("is_active", member.isActive.toIntValue())
            put("created_at", member.createdAtEpochMillis)
        }
        writableDatabase.insertWithOnConflict(
            "family_members", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getFamilyMembers(activeOnly: Boolean = false): List<FamilyMember> {
        val members = mutableListOf<FamilyMember>()
        val selection = if (activeOnly) "is_active = 1" else null
        readableDatabase.query(
            "family_members", null, selection, null, null, null, "display_name COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                members += FamilyMember(
                    id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                    displayName = cursor.getString(cursor.getColumnIndexOrThrow("display_name")),
                    avatarUri = cursor.getStringOrNull("avatar_uri"),
                    isActive = cursor.getInt(cursor.getColumnIndexOrThrow("is_active")) == 1,
                    createdAtEpochMillis = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"))
                )
            }
        }
        return members
    }

    fun setFamilyMemberActive(memberId: String, active: Boolean): Boolean {
        val values = ContentValues().apply { put("is_active", active.toIntValue()) }
        return writableDatabase.update("family_members", values, "id = ?", arrayOf(memberId)) > 0
    }

    fun saveGameDefinition(game: GameDefinition) {
        val values = ContentValues().apply {
            put("id", game.id)
            put("title", game.title)
            put("description", game.description)
            put("category", game.category.name)
            put("rules_version", game.rulesVersion)
            put("points_for_win", game.scoring.pointsForWin)
            put("points_for_draw", game.scoring.pointsForDraw)
            put("points_for_participation", game.scoring.pointsForParticipation)
            put("lower_score_wins", game.scoring.lowerScoreWins.toIntValue())
            put("is_built_in", game.isBuiltIn.toIntValue())
            put("created_at", game.createdAtEpochMillis)
        }
        writableDatabase.insertWithOnConflict(
            "game_definitions", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getGameDefinitions(): List<GameDefinition> {
        val games = mutableListOf<GameDefinition>()
        readableDatabase.query("game_definitions", null, null, null, null, null, "title COLLATE NOCASE ASC")
            .use { cursor ->
                while (cursor.moveToNext()) {
                    games += GameDefinition(
                        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                        title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                        description = cursor.getString(cursor.getColumnIndexOrThrow("description")),
                        category = GameCategory.valueOf(cursor.getString(cursor.getColumnIndexOrThrow("category"))),
                        rulesVersion = cursor.getInt(cursor.getColumnIndexOrThrow("rules_version")),
                        scoring = ScoringDefinition(
                            pointsForWin = cursor.getInt(cursor.getColumnIndexOrThrow("points_for_win")),
                            pointsForDraw = cursor.getInt(cursor.getColumnIndexOrThrow("points_for_draw")),
                            pointsForParticipation = cursor.getInt(cursor.getColumnIndexOrThrow("points_for_participation")),
                            lowerScoreWins = cursor.getInt(cursor.getColumnIndexOrThrow("lower_score_wins")) == 1
                        ),
                        isBuiltIn = cursor.getInt(cursor.getColumnIndexOrThrow("is_built_in")) == 1,
                        createdAtEpochMillis = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"))
                    )
                }
            }
        return games
    }

    fun saveTournament(tournament: Tournament) {
        val values = ContentValues().apply {
            put("id", tournament.id)
            put("title", tournament.title)
            put("started_at", tournament.startedAtEpochMillis)
            put("ended_at", tournament.endedAtEpochMillis)
            put("is_active", tournament.isActive.toIntValue())
        }
        writableDatabase.insertWithOnConflict(
            "tournaments", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun saveGameSession(session: GameSession) {
        val values = ContentValues().apply {
            put("id", session.id)
            put("game_definition_id", session.gameDefinitionId)
            put("tournament_id", session.tournamentId)
            put("status", session.status.name)
            put("started_at", session.startedAtEpochMillis)
            put("finished_at", session.finishedAtEpochMillis)
        }
        writableDatabase.insertWithOnConflict(
            "game_sessions", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun saveParticipantResult(result: ParticipantResult) {
        val values = ContentValues().apply {
            put("id", result.id)
            put("session_id", result.sessionId)
            put("family_member_id", result.familyMemberId)
            put("placement", result.placement)
            put("raw_score", result.rawScore)
            put("points_awarded", result.pointsAwarded)
            put("is_winner", result.isWinner.toIntValue())
        }
        writableDatabase.insertWithOnConflict(
            "participant_results", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getResultsForSession(sessionId: String): List<ParticipantResult> {
        val results = mutableListOf<ParticipantResult>()
        readableDatabase.query(
            "participant_results", null, "session_id = ?", arrayOf(sessionId),
            null, null, "placement ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results += ParticipantResult(
                    id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                    sessionId = cursor.getString(cursor.getColumnIndexOrThrow("session_id")),
                    familyMemberId = cursor.getString(cursor.getColumnIndexOrThrow("family_member_id")),
                    placement = cursor.getIntOrNull("placement"),
                    rawScore = cursor.getDoubleOrNull("raw_score"),
                    pointsAwarded = cursor.getInt(cursor.getColumnIndexOrThrow("points_awarded")),
                    isWinner = cursor.getInt(cursor.getColumnIndexOrThrow("is_winner")) == 1
                )
            }
        }
        return results
    }


    /**
     * Returns standings for completed sessions only.
     * Pass tournamentId to calculate a trip-specific table; null calculates all-time standings.
     */
    fun getLeaderboard(tournamentId: String? = null): List<LeaderboardEntry> {
        val standings = mutableListOf<LeaderboardEntry>()
        val tournamentFilter = if (tournamentId == null) "" else " AND s.tournament_id = ?"
        val args = if (tournamentId == null) emptyArray() else arrayOf(tournamentId)

        val sql = """
            SELECT
                m.id AS member_id,
                m.display_name AS member_name,
                COALESCE(SUM(r.points_awarded), 0) AS total_points,
                COUNT(DISTINCT s.id) AS games_played,
                COALESCE(SUM(CASE WHEN r.is_winner = 1 THEN 1 ELSE 0 END), 0) AS wins
            FROM family_members m
            INNER JOIN participant_results r ON r.family_member_id = m.id
            INNER JOIN game_sessions s ON s.id = r.session_id
            WHERE s.status = ?$tournamentFilter
            GROUP BY m.id, m.display_name
            ORDER BY total_points DESC, wins DESC, games_played DESC, member_name COLLATE NOCASE ASC
        """.trimIndent()

        val queryArgs = if (tournamentId == null) {
            arrayOf(SessionStatus.COMPLETED.name)
        } else {
            arrayOf(SessionStatus.COMPLETED.name, tournamentId)
        }

        readableDatabase.rawQuery(sql, queryArgs).use { cursor ->
            while (cursor.moveToNext()) {
                standings += LeaderboardEntry(
                    familyMemberId = cursor.getString(cursor.getColumnIndexOrThrow("member_id")),
                    displayName = cursor.getString(cursor.getColumnIndexOrThrow("member_name")),
                    totalPoints = cursor.getInt(cursor.getColumnIndexOrThrow("total_points")),
                    gamesPlayed = cursor.getInt(cursor.getColumnIndexOrThrow("games_played")),
                    wins = cursor.getInt(cursor.getColumnIndexOrThrow("wins"))
                )
            }
        }
        return standings
    }

    /** Marks a session completed and records its finish timestamp atomically. */
    fun completeSession(sessionId: String, finishedAtEpochMillis: Long): Boolean {
        val values = ContentValues().apply {
            put("status", SessionStatus.COMPLETED.name)
            put("finished_at", finishedAtEpochMillis)
        }
        return writableDatabase.update(
            "game_sessions", values, "id = ? AND status = ?",
            arrayOf(sessionId, SessionStatus.IN_PROGRESS.name)
        ) > 0
    }

    private fun Boolean.toIntValue(): Int = if (this) 1 else 0

    private fun android.database.Cursor.getStringOrNull(column: String): String? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getString(index)
    }

    private fun android.database.Cursor.getIntOrNull(column: String): Int? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getInt(index)
    }

    private fun android.database.Cursor.getDoubleOrNull(column: String): Double? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getDouble(index)
    }

    companion object {
        private const val DATABASE_NAME = "app_dos_mazurs.db"
        private const val DATABASE_VERSION = 1
    }
}
