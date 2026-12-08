package com.tumbuhsehat.posyandu.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "evaluasi_klinis",
    indices = [Index(value = ["balita_id", "tanggal"])]
)
data class EvaluasiKlinisEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "balita_id")
    val balitaId: Int,

    @ColumnInfo(name = "tanggal")
    val tanggal: String,

    @ColumnInfo(name = "status_speech")
    val statusSpeech: String = "Sesuai Usia",

    @ColumnInfo(name = "skor_speech")
    val skorSpeech: Int = 2,

    @ColumnInfo(name = "catatan_speech")
    val catatanSpeech: String? = null,

    @ColumnInfo(name = "status_motorik")
    val statusMotorik: String = "Normal / Aktif",

    @ColumnInfo(name = "skor_motorik")
    val skorMotorik: Int = 3,

    @ColumnInfo(name = "catatan_motorik")
    val catatanMotorik: String? = null,

    @ColumnInfo(name = "petugas_pelaksana")
    val petugasPelaksana: String? = null,

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false,

    @ColumnInfo(name = "server_id")
    val serverId: Int? = null
)
