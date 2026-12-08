CREATE TABLE IF NOT EXISTS wilayah (
    id SERIAL PRIMARY KEY,
    nama_desa VARCHAR(100) NOT NULL,
    kecamatan VARCHAR(100) NOT NULL,
    kabupaten VARCHAR(100) NOT NULL,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS peran (
    id SERIAL PRIMARY KEY,
    nama_peran VARCHAR(50) NOT NULL,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS puskesmas (
    id SERIAL PRIMARY KEY,
    nama_puskesmas VARCHAR(150) NOT NULL,
    wilayah_id INT REFERENCES wilayah(id) ON DELETE SET NULL,
    alamat TEXT,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS posyandu (
    id SERIAL PRIMARY KEY,
    puskesmas_id INT REFERENCES puskesmas(id) ON DELETE CASCADE,
    wilayah_id INT REFERENCES wilayah(id) ON DELETE SET NULL,
    nama_posyandu VARCHAR(150) NOT NULL,
    jadwal_rutin VARCHAR(100),
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS pengguna (
    id SERIAL PRIMARY KEY,
    peran_id INT REFERENCES peran(id),
    puskesmas_id INT REFERENCES puskesmas(id) ON DELETE SET NULL,
    posyandu_id INT REFERENCES posyandu(id) ON DELETE SET NULL,
    nama_lengkap VARCHAR(150) NOT NULL,
    nik_nip VARCHAR(30) UNIQUE,
    email VARCHAR(100) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    status_aktif BOOLEAN DEFAULT TRUE,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS keluarga (
    id SERIAL PRIMARY KEY,
    no_kk VARCHAR(20) UNIQUE NOT NULL,
    nama_ayah VARCHAR(150),
    nama_ibu VARCHAR(150) NOT NULL,
    no_telepon VARCHAR(20),
    alamat_domisili TEXT,
    wilayah_id INT REFERENCES wilayah(id) ON DELETE SET NULL,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS anak (
    id SERIAL PRIMARY KEY,
    keluarga_id INT REFERENCES keluarga(id) ON DELETE CASCADE,
    posyandu_id INT REFERENCES posyandu(id) ON DELETE SET NULL,
    nik VARCHAR(20) UNIQUE,
    nama_lengkap VARCHAR(150) NOT NULL,
    jenis_kelamin VARCHAR(5) NOT NULL CHECK (jenis_kelamin IN ('L', 'P')),
    tanggal_lahir DATE NOT NULL,
    berat_lahir NUMERIC(4,2),
    panjang_lahir NUMERIC(5,2),
    status_speech VARCHAR(100) DEFAULT 'Sesuai Usia',
    catatan_speech TEXT DEFAULT NULL,
    status_motorik VARCHAR(100) DEFAULT 'Normal / Aktif',
    catatan_motorik TEXT DEFAULT NULL,
    rekomendasi_menu_spesifik TEXT DEFAULT NULL,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS rekam_tindakan_bayi (
    id SERIAL PRIMARY KEY,
    anak_id INT NOT NULL REFERENCES anak(id) ON DELETE CASCADE,
    jenis_tindakan VARCHAR(100) NOT NULL,
    tanggal_tindakan DATE NOT NULL,
    petugas_pelaksana VARCHAR(150) DEFAULT NULL,
    catatan_tindak_lanjut TEXT DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS evaluasi_klinis (
    id SERIAL PRIMARY KEY,
    anak_id INT NOT NULL REFERENCES anak(id) ON DELETE CASCADE,
    tanggal_evaluasi DATE NOT NULL,
    status_speech VARCHAR(100) NOT NULL DEFAULT 'Sesuai Usia',
    skor_speech SMALLINT NOT NULL DEFAULT 2,
    catatan_speech TEXT DEFAULT NULL,
    status_motorik VARCHAR(100) NOT NULL DEFAULT 'Normal / Aktif',
    skor_motorik SMALLINT NOT NULL DEFAULT 3,
    catatan_motorik TEXT DEFAULT NULL,
    petugas_pelaksana VARCHAR(150) DEFAULT 'Petugas Puskesmas / Kader',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE INDEX IF NOT EXISTS idx_evaluasi_klinis_anak_tgl ON evaluasi_klinis(anak_id, tanggal_evaluasi);

CREATE TABLE IF NOT EXISTS jadwal_kegiatan (
    id SERIAL PRIMARY KEY,
    posyandu_id INT REFERENCES posyandu(id) ON DELETE CASCADE,
    tanggal_kegiatan DATE NOT NULL,
    jenis_kegiatan VARCHAR(100),
    keterangan TEXT,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS kehadiran (
    id SERIAL PRIMARY KEY,
    jadwal_id INT REFERENCES jadwal_kegiatan(id) ON DELETE CASCADE,
    anak_id INT REFERENCES anak(id) ON DELETE CASCADE,
    waktu_hadir TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    status_hadir VARCHAR(30) CHECK (status_hadir IN ('Hadir', 'Izin', 'Tanpa Keterangan')),
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS pengukuran_antropometri (
    id SERIAL PRIMARY KEY,
    anak_id INT REFERENCES anak(id) ON DELETE CASCADE,
    kader_id INT REFERENCES pengguna(id) ON DELETE SET NULL,
    tanggal_ukur DATE NOT NULL,
    berat_badan NUMERIC(5,2) NOT NULL,
    tinggi_badan NUMERIC(5,2) NOT NULL,
    lingkar_kepala NUMERIC(5,2),
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS hasil_analisis_gizi (
    id SERIAL PRIMARY KEY,
    pengukuran_id INT REFERENCES pengukuran_antropometri(id) ON DELETE CASCADE,
    zscore_bbu NUMERIC(5,2),
    zscore_tbu NUMERIC(5,2),
    zscore_bbtb NUMERIC(5,2),
    status_stunting VARCHAR(30) CHECK (status_stunting IN ('Normal', 'Stunted', 'Severely Stunted')),
    status_gizi VARCHAR(50),
    indikasi_faltering BOOLEAN DEFAULT FALSE,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS standar_who_zscore (
    id SERIAL PRIMARY KEY,
    indikator VARCHAR(10) CHECK (indikator IN ('BBU', 'TBU', 'BBTB')),
    jenis_kelamin VARCHAR(5) CHECK (jenis_kelamin IN ('L', 'P')),
    bulan_usia INT,
    l_value NUMERIC(8,4),
    m_value NUMERIC(8,4),
    s_value NUMERIC(8,4),
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS bahan_pangan_lokal (
    id SERIAL PRIMARY KEY,
    nama_bahan VARCHAR(100) NOT NULL,
    kategori VARCHAR(40) CHECK (kategori IN ('Karbohidrat', 'Protein Hewani', 'Protein Nabati', 'Sayur', 'Lemak Tambahan')),
    kalori_per_100g NUMERIC(6,2),
    protein_per_100g NUMERIC(5,2),
    zat_besi_per_100g NUMERIC(5,2),
    seng_per_100g NUMERIC(5,2),
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS resep_mpasi (
    id SERIAL PRIMARY KEY,
    nama_resep VARCHAR(150) NOT NULL,
    kelompok_usia_bulan VARCHAR(20),
    total_kalori NUMERIC(6,2),
    total_protein NUMERIC(5,2),
    total_zat_besi NUMERIC(5,2),
    total_seng NUMERIC(5,2),
    cara_pembuatan TEXT,
    estimasi_biaya INT DEFAULT 5000,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS komposisi_resep (
    id SERIAL PRIMARY KEY,
    resep_id INT REFERENCES resep_mpasi(id) ON DELETE CASCADE,
    bahan_id INT REFERENCES bahan_pangan_lokal(id) ON DELETE CASCADE,
    berat_gram NUMERIC(6,2),
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS rekomendasi_diberikan (
    id SERIAL PRIMARY KEY,
    anak_id INT REFERENCES anak(id) ON DELETE CASCADE,
    resep_id INT REFERENCES resep_mpasi(id) ON DELETE SET NULL,
    tanggal_rekomendasi DATE,
    catatan_kader TEXT,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS peringatan_dini (
    id SERIAL PRIMARY KEY,
    anak_id INT REFERENCES anak(id) ON DELETE CASCADE,
    tanggal_peringatan DATE,
    jenis_peringatan VARCHAR(100),
    pesan_peringatan TEXT,
    status_tindak_lanjut VARCHAR(30) DEFAULT 'Belum Ditangani' CHECK (status_tindak_lanjut IN ('Belum Ditangani', 'Dalam Pantauan', 'Selesai')),
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS imunisasi_master (
    id SERIAL PRIMARY KEY,
    nama_vaksin VARCHAR(100) NOT NULL,
    usia_wajib_bulan INT,
    keterangan TEXT,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS catatan_imunisasi (
    id SERIAL PRIMARY KEY,
    anak_id INT REFERENCES anak(id) ON DELETE CASCADE,
    imunisasi_id INT REFERENCES imunisasi_master(id) ON DELETE CASCADE,
    tanggal_pemberian DATE NOT NULL,
    petugas_id INT REFERENCES pengguna(id) ON DELETE SET NULL,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS catatan_vitamin (
    id SERIAL PRIMARY KEY,
    anak_id INT REFERENCES anak(id) ON DELETE CASCADE,
    jenis_vitamin VARCHAR(50),
    tanggal_pemberian DATE NOT NULL,
    dosis VARCHAR(50),
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS riwayat_penyakit (
    id SERIAL PRIMARY KEY,
    anak_id INT REFERENCES anak(id) ON DELETE CASCADE,
    nama_penyakit VARCHAR(100) NOT NULL,
    tanggal_mulai DATE,
    tanggal_sembuh DATE,
    keterangan TEXT,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS perangkat_kader (
    id SERIAL PRIMARY KEY,
    pengguna_id INT REFERENCES pengguna(id) ON DELETE CASCADE,
    kode_perangkat VARCHAR(100) UNIQUE NOT NULL,
    terakhir_sinkronisasi TIMESTAMP,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS antrean_sinkronisasi (
    id SERIAL PRIMARY KEY,
    perangkat_id INT REFERENCES perangkat_kader(id) ON DELETE CASCADE,
    nama_tabel VARCHAR(100),
    id_referensi INT,
    aksi VARCHAR(15) CHECK (aksi IN ('INSERT', 'UPDATE', 'DELETE')),
    data_json JSONB,
    status_sync VARCHAR(20) DEFAULT 'Pending' CHECK (status_sync IN ('Pending', 'Berhasil', 'Gagal')),
    waktu_buat TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    waktu_sync TIMESTAMP NULL,
    synced_to_supabase BOOLEAN DEFAULT FALSE
);

ALTER TABLE wilayah DISABLE ROW LEVEL SECURITY;
ALTER TABLE peran DISABLE ROW LEVEL SECURITY;
ALTER TABLE puskesmas DISABLE ROW LEVEL SECURITY;
ALTER TABLE posyandu DISABLE ROW LEVEL SECURITY;
ALTER TABLE pengguna DISABLE ROW LEVEL SECURITY;
ALTER TABLE keluarga DISABLE ROW LEVEL SECURITY;
ALTER TABLE anak DISABLE ROW LEVEL SECURITY;
ALTER TABLE rekam_tindakan_bayi DISABLE ROW LEVEL SECURITY;
ALTER TABLE evaluasi_klinis DISABLE ROW LEVEL SECURITY;
ALTER TABLE jadwal_kegiatan DISABLE ROW LEVEL SECURITY;
ALTER TABLE kehadiran DISABLE ROW LEVEL SECURITY;
ALTER TABLE pengukuran_antropometri DISABLE ROW LEVEL SECURITY;
ALTER TABLE hasil_analisis_gizi DISABLE ROW LEVEL SECURITY;
ALTER TABLE standar_who_zscore DISABLE ROW LEVEL SECURITY;
ALTER TABLE bahan_pangan_lokal DISABLE ROW LEVEL SECURITY;
ALTER TABLE resep_mpasi DISABLE ROW LEVEL SECURITY;
ALTER TABLE komposisi_resep DISABLE ROW LEVEL SECURITY;
ALTER TABLE rekomendasi_diberikan DISABLE ROW LEVEL SECURITY;
ALTER TABLE peringatan_dini DISABLE ROW LEVEL SECURITY;
ALTER TABLE imunisasi_master DISABLE ROW LEVEL SECURITY;
ALTER TABLE catatan_imunisasi DISABLE ROW LEVEL SECURITY;
ALTER TABLE catatan_vitamin DISABLE ROW LEVEL SECURITY;
ALTER TABLE riwayat_penyakit DISABLE ROW LEVEL SECURITY;
ALTER TABLE perangkat_kader DISABLE ROW LEVEL SECURITY;
ALTER TABLE antrean_sinkronisasi DISABLE ROW LEVEL SECURITY;
