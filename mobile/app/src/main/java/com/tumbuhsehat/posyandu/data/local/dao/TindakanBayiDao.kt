package com.tumbuhsehat.posyandu.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.tumbuhsehat.posyandu.data.local.entity.TindakanBayiEntity

@Dao
interface TindakanBayiDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tindakan: TindakanBayiEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<TindakanBayiEntity>)

    @Query("SELECT * FROM rekam_tindakan_bayi WHERE anak_id = :anakId ORDER BY tanggal_tindakan DESC, id DESC")
    fun getTindakanByAnak(anakId: Int): LiveData<List<TindakanBayiEntity>>

    @Query("SELECT * FROM rekam_tindakan_bayi WHERE anak_id = :anakId ORDER BY tanggal_tindakan DESC, id DESC")
    suspend fun getTindakanByAnakSync(anakId: Int): List<TindakanBayiEntity>

    @Query("SELECT * FROM rekam_tindakan_bayi WHERE server_id = :serverId LIMIT 1")
    suspend fun getTindakanByServerId(serverId: Int): TindakanBayiEntity?

    @Query("SELECT * FROM rekam_tindakan_bayi WHERE is_synced = 0")
    suspend fun getUnsyncedTindakan(): List<TindakanBayiEntity>

    @Query("UPDATE rekam_tindakan_bayi SET is_synced = 1, server_id = :serverId WHERE id = :localId")
    suspend fun markAsSynced(localId: Int, serverId: Int)
}
