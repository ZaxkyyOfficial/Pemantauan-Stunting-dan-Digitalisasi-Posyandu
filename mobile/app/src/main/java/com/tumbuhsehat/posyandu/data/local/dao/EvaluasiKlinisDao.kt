package com.tumbuhsehat.posyandu.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.tumbuhsehat.posyandu.data.local.entity.EvaluasiKlinisEntity

@Dao
interface EvaluasiKlinisDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: EvaluasiKlinisEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<EvaluasiKlinisEntity>)

    @Query("SELECT * FROM evaluasi_klinis WHERE balita_id = :balitaId ORDER BY tanggal ASC")
    suspend fun getHistoryByBalitaSync(balitaId: Int): List<EvaluasiKlinisEntity>

    @Query("SELECT * FROM evaluasi_klinis WHERE balita_id = :balitaId ORDER BY tanggal ASC")
    fun getHistoryByBalitaLive(balitaId: Int): LiveData<List<EvaluasiKlinisEntity>>

    @Query("SELECT * FROM evaluasi_klinis WHERE balita_id = :balitaId AND tanggal = :tanggal LIMIT 1")
    suspend fun getByBalitaAndTanggal(balitaId: Int, tanggal: String): EvaluasiKlinisEntity?

    @Query("SELECT * FROM evaluasi_klinis WHERE server_id = :serverId LIMIT 1")
    suspend fun getByServerId(serverId: Int): EvaluasiKlinisEntity?

    @Query("UPDATE evaluasi_klinis SET is_synced = 1, server_id = :serverId WHERE id = :localId")
    suspend fun markAsSynced(localId: Int, serverId: Int)
}
