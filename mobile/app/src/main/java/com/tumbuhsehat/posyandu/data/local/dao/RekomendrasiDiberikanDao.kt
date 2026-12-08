package com.tumbuhsehat.posyandu.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.tumbuhsehat.posyandu.data.local.entity.RekomendrasiDiberikanEntity

@Dao
interface RekomendrasiDiberikanDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rekomendasi: RekomendrasiDiberikanEntity): Long

    @Query("SELECT * FROM rekomendasi_diberikan WHERE anak_id = :anakId ORDER BY tanggal_rekomendasi DESC")
    fun getByAnakId(anakId: Int): LiveData<List<RekomendrasiDiberikanEntity>>

    @Query("SELECT COUNT(*) FROM rekomendasi_diberikan WHERE anak_id = :anakId AND resep_id = :resepId")
    suspend fun countByAnakAndResep(anakId: Int, resepId: Int): Int

    @Query("SELECT * FROM rekomendasi_diberikan WHERE is_synced = 0")
    suspend fun getUnsynced(): List<RekomendrasiDiberikanEntity>

    @Query("UPDATE rekomendasi_diberikan SET is_synced = 1 WHERE id = :localId")
    suspend fun markAsSynced(localId: Int)
}
