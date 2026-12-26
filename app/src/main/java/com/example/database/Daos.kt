package com.example.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportDao {
    @Query("SELECT * FROM reports ORDER BY detectedAt DESC")
    fun observeAll(): Flow<List<ReportEntity>>

    @Query("SELECT * FROM reports WHERE reportId = :reportId LIMIT 1")
    suspend fun getById(reportId: String): ReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReportEntity)

    @Query("UPDATE reports SET status = :status WHERE reportId = :reportId")
    suspend fun updateStatus(reportId: String, status: String)

    @Query("DELETE FROM reports WHERE reportId = :reportId")
    suspend fun deleteById(reportId: String)

    @Query("DELETE FROM reports")
    suspend fun clearAll()
}

@Dao
interface QuickReplyDao {
    @Query("SELECT * FROM quick_replies ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<QuickReplyEntity>>

    @Query("SELECT COUNT(*) FROM quick_replies")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: QuickReplyEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<QuickReplyEntity>)

    @Update
    suspend fun update(entity: QuickReplyEntity)

    @Delete
    suspend fun delete(entity: QuickReplyEntity)
}

@Dao
interface PunishmentDao {
    @Query("SELECT * FROM punishment_templates ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<PunishmentTemplateEntity>>

    @Query("SELECT COUNT(*) FROM punishment_templates")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PunishmentTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<PunishmentTemplateEntity>)

    @Update
    suspend fun update(entity: PunishmentTemplateEntity)

    @Delete
    suspend fun delete(entity: PunishmentTemplateEntity)
}

@Dao
interface ActionLogDao {
    @Query("SELECT * FROM action_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeRecent(): Flow<List<ActionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ActionLogEntity)

    @Query("DELETE FROM action_logs")
    suspend fun clearAll()
}
