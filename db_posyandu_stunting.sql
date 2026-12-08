CREATE DATABASE IF NOT EXISTS db_posyandu_stunting CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE db_posyandu_stunting;

CREATE TABLE wilayah (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nama_desa VARCHAR(100) NOT NULL,
    kecamatan VARCHAR(100) NOT NULL,
    kabupaten VARCHAR(100) NOT NULL,
    synced_to_supabase TINYINT(1) DEFAULT 0
);

CREATE TABLE peran (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nama_peran VARCHAR(50) NOT NULL,
    synced_to_supabase TINYINT(1) DEFAULT 0
);

CREATE TABLE puskesmas (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nama_puskesmas VARCHAR(150) NOT NULL,
    wilayah_id INT,
    alamat TEXT,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (wilayah_id) REFERENCES wilayah(id) ON DELETE SET NULL
);

CREATE TABLE posyandu (
    id INT AUTO_INCREMENT PRIMARY KEY,
    puskesmas_id INT,
    wilayah_id INT,
    nama_posyandu VARCHAR(150) NOT NULL,
    jadwal_rutin VARCHAR(100),
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (puskesmas_id) REFERENCES puskesmas(id) ON DELETE CASCADE,
    FOREIGN KEY (wilayah_id) REFERENCES wilayah(id) ON DELETE SET NULL
);

CREATE TABLE pengguna (
    id INT AUTO_INCREMENT PRIMARY KEY,
    peran_id INT,
    puskesmas_id INT NULL,
    posyandu_id INT NULL,
    nama_lengkap VARCHAR(150) NOT NULL,
    nik_nip VARCHAR(30) UNIQUE,
    email VARCHAR(100) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    status_aktif BOOLEAN DEFAULT TRUE,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (peran_id) REFERENCES peran(id),
    FOREIGN KEY (puskesmas_id) REFERENCES puskesmas(id) ON DELETE SET NULL,
    FOREIGN KEY (posyandu_id) REFERENCES posyandu(id) ON DELETE SET NULL
);

CREATE TABLE keluarga (
    id INT AUTO_INCREMENT PRIMARY KEY,
    no_kk VARCHAR(20) UNIQUE NOT NULL,
    nama_ayah VARCHAR(150),
    nama_ibu VARCHAR(150) NOT NULL,
    no_telepon VARCHAR(20),
    alamat_domisili TEXT,
    wilayah_id INT,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (wilayah_id) REFERENCES wilayah(id) ON DELETE SET NULL
);

CREATE TABLE anak (
    id INT AUTO_INCREMENT PRIMARY KEY,
    keluarga_id INT,
    posyandu_id INT,
    nik VARCHAR(20) UNIQUE,
    nama_lengkap VARCHAR(150) NOT NULL,
    jenis_kelamin ENUM('L', 'P') NOT NULL,
    tanggal_lahir DATE NOT NULL,
    berat_lahir DECIMAL(4,2),
    panjang_lahir DECIMAL(5,2),
    status_speech VARCHAR(100) DEFAULT 'Sesuai Usia',
    catatan_speech TEXT DEFAULT NULL,
    status_motorik VARCHAR(100) DEFAULT 'Normal / Aktif',
    catatan_motorik TEXT DEFAULT NULL,
    rekomendasi_menu_spesifik TEXT DEFAULT NULL,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (keluarga_id) REFERENCES keluarga(id) ON DELETE CASCADE,
    FOREIGN KEY (posyandu_id) REFERENCES posyandu(id) ON DELETE SET NULL
);

CREATE TABLE rekam_tindakan_bayi (
    id INT AUTO_INCREMENT PRIMARY KEY,
    anak_id INT NOT NULL,
    jenis_tindakan VARCHAR(100) NOT NULL,
    tanggal_tindakan DATE NOT NULL,
    petugas_pelaksana VARCHAR(150) DEFAULT NULL,
    catatan_tindak_lanjut TEXT DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (anak_id) REFERENCES anak(id) ON DELETE CASCADE
);

CREATE TABLE jadwal_kegiatan (
    id INT AUTO_INCREMENT PRIMARY KEY,
    posyandu_id INT,
    tanggal_kegiatan DATE NOT NULL,
    jenis_kegiatan VARCHAR(100),
    keterangan TEXT,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (posyandu_id) REFERENCES posyandu(id) ON DELETE CASCADE
);

CREATE TABLE kehadiran (
    id INT AUTO_INCREMENT PRIMARY KEY,
    jadwal_id INT,
    anak_id INT,
    waktu_hadir DATETIME DEFAULT CURRENT_TIMESTAMP,
    status_hadir ENUM('Hadir', 'Izin', 'Tanpa Keterangan'),
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (jadwal_id) REFERENCES jadwal_kegiatan(id) ON DELETE CASCADE,
    FOREIGN KEY (anak_id) REFERENCES anak(id) ON DELETE CASCADE
);

CREATE TABLE pengukuran_antropometri (
    id INT AUTO_INCREMENT PRIMARY KEY,
    anak_id INT,
    kader_id INT,
    tanggal_ukur DATE NOT NULL,
    berat_badan DECIMAL(5,2) NOT NULL,
    tinggi_badan DECIMAL(5,2) NOT NULL,
    lingkar_kepala DECIMAL(5,2),
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (anak_id) REFERENCES anak(id) ON DELETE CASCADE,
    FOREIGN KEY (kader_id) REFERENCES pengguna(id) ON DELETE SET NULL
);

CREATE TABLE hasil_analisis_gizi (
    id INT AUTO_INCREMENT PRIMARY KEY,
    pengukuran_id INT,
    zscore_bbu DECIMAL(5,2),
    zscore_tbu DECIMAL(5,2),
    zscore_bbtb DECIMAL(5,2),
    status_stunting ENUM('Normal', 'Stunted', 'Severely Stunted'),
    status_gizi VARCHAR(50),
    indikasi_faltering BOOLEAN DEFAULT FALSE,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (pengukuran_id) REFERENCES pengukuran_antropometri(id) ON DELETE CASCADE
);

CREATE TABLE standar_who_zscore (
    id INT AUTO_INCREMENT PRIMARY KEY,
    indikator ENUM('BBU', 'TBU', 'BBTB'),
    jenis_kelamin ENUM('L', 'P'),
    bulan_usia INT,
    l_value DECIMAL(8,4),
    m_value DECIMAL(8,4),
    s_value DECIMAL(8,4),
    synced_to_supabase TINYINT(1) DEFAULT 0
);

CREATE TABLE bahan_pangan_lokal (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nama_bahan VARCHAR(100) NOT NULL,
    kategori ENUM('Karbohidrat', 'Protein Hewani', 'Protein Nabati', 'Sayur', 'Lemak Tambahan'),
    kalori_per_100g DECIMAL(6,2),
    protein_per_100g DECIMAL(5,2),
    zat_besi_per_100g DECIMAL(5,2),
    seng_per_100g DECIMAL(5,2),
    synced_to_supabase TINYINT(1) DEFAULT 0
);

CREATE TABLE resep_mpasi (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nama_resep VARCHAR(150) NOT NULL,
    kelompok_usia_bulan VARCHAR(20),
    total_kalori DECIMAL(6,2),
    total_protein DECIMAL(5,2),
    total_zat_besi DECIMAL(5,2),
    total_seng DECIMAL(5,2),
    cara_pembuatan TEXT,
    estimasi_biaya INT DEFAULT 5000,
    synced_to_supabase TINYINT(1) DEFAULT 0
);

CREATE TABLE komposisi_resep (
    id INT AUTO_INCREMENT PRIMARY KEY,
    resep_id INT,
    bahan_id INT,
    berat_gram DECIMAL(6,2),
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (resep_id) REFERENCES resep_mpasi(id) ON DELETE CASCADE,
    FOREIGN KEY (bahan_id) REFERENCES bahan_pangan_lokal(id) ON DELETE CASCADE
);

CREATE TABLE rekomendasi_diberikan (
    id INT AUTO_INCREMENT PRIMARY KEY,
    anak_id INT,
    resep_id INT,
    tanggal_rekomendasi DATE,
    catatan_kader TEXT,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (anak_id) REFERENCES anak(id) ON DELETE CASCADE,
    FOREIGN KEY (resep_id) REFERENCES resep_mpasi(id) ON DELETE SET NULL
);

CREATE TABLE peringatan_dini (
    id INT AUTO_INCREMENT PRIMARY KEY,
    anak_id INT,
    tanggal_peringatan DATE,
    jenis_peringatan VARCHAR(100),
    pesan_peringatan TEXT,
    status_tindak_lanjut ENUM('Belum Ditangani', 'Dalam Pantauan', 'Selesai') DEFAULT 'Belum Ditangani',
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (anak_id) REFERENCES anak(id) ON DELETE CASCADE
);

CREATE TABLE imunisasi_master (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nama_vaksin VARCHAR(100) NOT NULL,
    usia_wajib_bulan INT,
    keterangan TEXT,
    synced_to_supabase TINYINT(1) DEFAULT 0
);

CREATE TABLE catatan_imunisasi (
    id INT AUTO_INCREMENT PRIMARY KEY,
    anak_id INT,
    imunisasi_id INT,
    tanggal_pemberian DATE NOT NULL,
    petugas_id INT,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (anak_id) REFERENCES anak(id) ON DELETE CASCADE,
    FOREIGN KEY (imunisasi_id) REFERENCES imunisasi_master(id) ON DELETE CASCADE,
    FOREIGN KEY (petugas_id) REFERENCES pengguna(id) ON DELETE SET NULL
);

CREATE TABLE catatan_vitamin (
    id INT AUTO_INCREMENT PRIMARY KEY,
    anak_id INT,
    jenis_vitamin VARCHAR(50),
    tanggal_pemberian DATE NOT NULL,
    dosis VARCHAR(50),
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (anak_id) REFERENCES anak(id) ON DELETE CASCADE
);

CREATE TABLE riwayat_penyakit (
    id INT AUTO_INCREMENT PRIMARY KEY,
    anak_id INT,
    nama_penyakit VARCHAR(100) NOT NULL,
    tanggal_mulai DATE,
    tanggal_sembuh DATE,
    keterangan TEXT,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (anak_id) REFERENCES anak(id) ON DELETE CASCADE
);

CREATE TABLE perangkat_kader (
    id INT AUTO_INCREMENT PRIMARY KEY,
    pengguna_id INT,
    kode_perangkat VARCHAR(100) UNIQUE NOT NULL,
    terakhir_sinkronisasi DATETIME,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (pengguna_id) REFERENCES pengguna(id) ON DELETE CASCADE
);

CREATE TABLE antrean_sinkronisasi (
    id INT AUTO_INCREMENT PRIMARY KEY,
    perangkat_id INT,
    nama_tabel VARCHAR(100),
    id_referensi INT,
    aksi ENUM('INSERT', 'UPDATE', 'DELETE'),
    data_json JSON,
    status_sync ENUM('Pending', 'Berhasil', 'Gagal') DEFAULT 'Pending',
    waktu_buat DATETIME DEFAULT CURRENT_TIMESTAMP,
    waktu_sync DATETIME NULL,
    synced_to_supabase TINYINT(1) DEFAULT 0,
    FOREIGN KEY (perangkat_id) REFERENCES perangkat_kader(id) ON DELETE CASCADE
);
