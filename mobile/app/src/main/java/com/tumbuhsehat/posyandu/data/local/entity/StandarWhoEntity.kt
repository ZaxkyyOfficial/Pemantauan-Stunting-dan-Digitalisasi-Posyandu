package com.tumbuhsehat.posyandu.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "standar_who_zscore")
data class StandarWhoEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    val indikator: String,

    @ColumnInfo(name = "jenis_kelamin")
    val jenisKelamin: String,

    @ColumnInfo(name = "bulan_usia")
    val bulanUsia: Int,

    @ColumnInfo(name = "l_value")
    val lValue: Float,

    @ColumnInfo(name = "m_value")
    val mValue: Float,

    @ColumnInfo(name = "s_value")
    val sValue: Float
)
