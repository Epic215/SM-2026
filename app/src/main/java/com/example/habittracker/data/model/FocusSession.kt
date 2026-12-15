package com.example.habittracker.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

/** One session of a focus block (built-in FOCUS habit). */
@Entity(
    tableName = "focus_sessions",
    foreignKeys = [
        ForeignKey(
            entity = Habit::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("habitId", "date")],
)
data class FocusSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    /** Day of the block. */
    val date: LocalDate,
    /** 1..N within the block. */
    val sessionIndex: Int,
    /** Epoch millis. */
    val startedAt: Long,
    /** Epoch millis; null while the session is running. */
    val endedAt: Long? = null,
    /** False when interrupted (which also ends the whole block). */
    val completed: Boolean = false,
)
