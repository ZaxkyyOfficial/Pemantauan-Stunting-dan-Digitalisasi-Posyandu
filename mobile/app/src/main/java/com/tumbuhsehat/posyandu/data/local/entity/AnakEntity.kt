package com.tumbuhsehat.posyandu.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "anak")
data class AnakEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "keluarga_id")
    val keluargaId: Int? = null,

    val nik: String? = null,

    @ColumnInfo(name = "nama_lengkap")
    val namaLengkap: String,

    @ColumnInfo(name = "jenis_kelamin")
    val jenisKelamin: String,

    @ColumnInfo(name = "tanggal_lahir")
    val tanggalLahir: String,

    @ColumnInfo(name = "berat_lahir")
    val beratLahir: Float? = null,

    @ColumnInfo(name = "panjang_lahir")
    val panjangLahir: Float? = null,

    @ColumnInfo(name = "nama_ibu")
    val namaIbu: String? = null,

    @ColumnInfo(name = "nama_ayah")
    val namaAyah: String? = null,

    @ColumnInfo(name = "no_telepon")
    val noTelepon: String? = null,

    @ColumnInfo(name = "alamat_domisili")
    val alamatDomisili: String? = null,

    @ColumnInfo(name = "no_kk")
    val noKk: String? = null,

    @ColumnInfo(name = "posyandu_id")
    val posyanduId: Int = 1,

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false,

    @ColumnInfo(name = "server_id")
    val serverId: Int? = null,

    @ColumnInfo(name = "status_speech")
    val statusSpeech: String? = "Sesuai Usia",

    @ColumnInfo(name = "catatan_speech")
    val catatanSpeech: String? = null,

    @ColumnInfo(name = "status_motorik")
    val statusMotorik: String? = "Normal / Aktif",

    @ColumnInfo(name = "catatan_motorik")
    val catatanMotorik: String? = null,

    @ColumnInfo(name = "rekomendasi_menu_spesifik")
    val rekomendasiMenuSpesifik: String? = null
)
