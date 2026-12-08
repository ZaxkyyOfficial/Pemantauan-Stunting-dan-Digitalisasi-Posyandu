package com.tumbuhsehat.posyandu.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "antrean_sinkronisasi")
data class AntreanSyncEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "nama_tabel")
    val namaTabel: String,

    @ColumnInfo(name = "id_referensi")
    val idReferensi: Int,

    val aksi: String,

    @ColumnInfo(name = "data_json")
    val dataJson: String,

    @ColumnInfo(name = "status_sync")
    val statusSync: String = "Pending",

    @ColumnInfo(name = "created_at")
    val createdAt: String,

    @ColumnInfo(name = "error_message")
    val errorMessage: String? = null,

    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0
)
