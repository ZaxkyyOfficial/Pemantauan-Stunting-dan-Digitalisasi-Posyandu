package com.tumbuhsehat.posyandu.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "hasil_analisis_gizi",
    foreignKeys = [
        ForeignKey(
            entity = PengukuranEntity::class,
            parentColumns = ["id"],
            childColumns = ["pengukuran_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["pengukuran_id"])]
)
data class HasilAnalisisEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "pengukuran_id")
    val pengukuranId: Int,

    @ColumnInfo(name = "zscore_bbu")
    val zscoreBbu: Float? = null,

    @ColumnInfo(name = "zscore_tbu")
    val zscoreTbu: Float? = null,

    @ColumnInfo(name = "zscore_bbtb")
    val zscoreBbtb: Float? = null,

    @ColumnInfo(name = "status_stunting")
    val statusStunting: String? = null,

    @ColumnInfo(name = "status_gizi")
    val statusGizi: String? = null,

    @ColumnInfo(name = "indikasi_faltering")
    val indikasiFaltering: Boolean = false
)
