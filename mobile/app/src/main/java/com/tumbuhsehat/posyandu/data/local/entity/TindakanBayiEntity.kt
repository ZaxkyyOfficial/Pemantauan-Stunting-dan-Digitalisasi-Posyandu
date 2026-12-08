package com.tumbuhsehat.posyandu.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "rekam_tindakan_bayi")
data class TindakanBayiEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "anak_id")
    val anakId: Int,

    @ColumnInfo(name = "jenis_tindakan")
    val jenisTindakan: String,

    @ColumnInfo(name = "tanggal_tindakan")
    val tanggalTindakan: String,

    @ColumnInfo(name = "petugas_pelaksana")
    val petugasPelaksana: String? = null,

    @ColumnInfo(name = "catatan_tindak_lanjut")
    val catatanTindakLanjut: String? = null,

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false,

    @ColumnInfo(name = "server_id")
    val serverId: Int? = null
)
