package com.tumbuhsehat.posyandu.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.tumbuhsehat.posyandu.data.local.entity.AntreanSyncEntity

@Dao
interface AntreanSyncDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(antrean: AntreanSyncEntity): Long

    @Update
    suspend fun update(antrean: AntreanSyncEntity)

    @Delete
    suspend fun delete(antrean: AntreanSyncEntity)

    @Query("SELECT * FROM antrean_sinkronisasi WHERE UPPER(status_sync) = 'PENDING' ORDER BY id ASC")
    suspend fun getPendingItems(): List<AntreanSyncEntity>

    @Query("SELECT COUNT(*) FROM antrean_sinkronisasi WHERE UPPER(status_sync) = 'PENDING'")
    fun getPendingCount(): LiveData<Int>

    @Query("UPDATE antrean_sinkronisasi SET status_sync = 'Berhasil' WHERE id = :id")
    suspend fun markAsSuccess(id: Int)

    @Query("UPDATE antrean_sinkronisasi SET status_sync = 'Gagal', error_message = :error, retry_count = retry_count + 1 WHERE id = :id")
    suspend fun markAsFailed(id: Int, error: String)

    @Query("UPDATE antrean_sinkronisasi SET status_sync = 'PENDING' WHERE UPPER(status_sync) = 'GAGAL' AND retry_count < 5")
    suspend fun resetFailedItems()

    @Query("SELECT * FROM antrean_sinkronisasi ORDER BY id DESC LIMIT 50")
    fun getRecentItems(): LiveData<List<AntreanSyncEntity>>

    @Query("DELETE FROM antrean_sinkronisasi WHERE status_sync = 'Berhasil'")
    suspend fun clearSuccessful()
}
