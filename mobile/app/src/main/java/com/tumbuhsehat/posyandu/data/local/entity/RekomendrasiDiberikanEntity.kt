package com.tumbuhsehat.posyandu.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "rekomendasi_diberikan")
data class RekomendrasiDiberikanEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "anak_id")
    val anakId: Int,

    @ColumnInfo(name = "resep_id")
    val resepId: Int,

    @ColumnInfo(name = "nama_resep")
    val namaResep: String,

    @ColumnInfo(name = "tanggal_rekomendasi")
    val tanggalRekomendasi: String,

    @ColumnInfo(name = "kader_id")
    val kaderId: Int? = null,

    @ColumnInfo(name = "catatan")
    val catatan: String? = null,

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false
)
