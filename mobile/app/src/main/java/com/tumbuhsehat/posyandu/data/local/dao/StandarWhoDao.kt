package com.tumbuhsehat.posyandu.data.local.dao

import androidx.room.*
import com.tumbuhsehat.posyandu.data.local.entity.StandarWhoEntity

@Dao
interface StandarWhoDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(standar: StandarWhoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(standarList: List<StandarWhoEntity>)

    @Query("""
        SELECT * FROM standar_who_zscore 
        WHERE indikator = :indikator 
        AND jenis_kelamin = :jenisKelamin 
        AND bulan_usia = :bulanUsia 
        LIMIT 1
    """)
    suspend fun getLmsParams(
        indikator: String,
        jenisKelamin: String,
        bulanUsia: Int
    ): StandarWhoEntity?

    @Query("""
        SELECT * FROM standar_who_zscore 
        WHERE indikator = :indikator 
        AND jenis_kelamin = :jenisKelamin 
        ORDER BY bulan_usia ASC
    """)
    suspend fun getCurves(indikator: String, jenisKelamin: String): List<StandarWhoEntity>

    @Query("SELECT COUNT(*) FROM standar_who_zscore")
    suspend fun getCount(): Int

    @Query("DELETE FROM standar_who_zscore")
    suspend fun deleteAll()
}
