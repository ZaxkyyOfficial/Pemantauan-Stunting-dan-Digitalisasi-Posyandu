package com.tumbuhsehat.posyandu.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pengukuran_antropometri",
    foreignKeys = [
        ForeignKey(
            entity = AnakEntity::class,
            parentColumns = ["id"],
            childColumns = ["anak_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["anak_id"])]
)
data class PengukuranEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "anak_id")
    val anakId: Int,

    @ColumnInfo(name = "tanggal_ukur")
    val tanggalUkur: String,

    @ColumnInfo(name = "berat_badan")
    val beratBadan: Float,

    @ColumnInfo(name = "tinggi_badan")
    val tinggiBadan: Float,

    @ColumnInfo(name = "lingkar_kepala")
    val lingkarKepala: Float? = null,

    @ColumnInfo(name = "kader_id")
    val kaderId: Int? = null,

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false,

    @ColumnInfo(name = "server_id")
    val serverId: Int? = null
)
