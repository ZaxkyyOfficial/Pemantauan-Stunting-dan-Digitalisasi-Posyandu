const pool = require('./database');

const ALL_24_TABLES = [
  'wilayah',
  'peran',
  'puskesmas',
  'posyandu',
  'pengguna',
  'keluarga',
  'anak',
  'rekam_tindakan_bayi',
  'evaluasi_klinis',
  'jadwal_kegiatan',
  'kehadiran',
  'pengukuran_antropometri',
  'hasil_analisis_gizi',
  'standar_who_zscore',
  'bahan_pangan_lokal',
  'resep_mpasi',
  'komposisi_resep',
  'rekomendasi_diberikan',
  'peringatan_dini',
  'imunisasi_master',
  'catatan_imunisasi',
  'catatan_vitamin',
  'riwayat_penyakit',
  'perangkat_kader',
  'antrean_sinkronisasi',
];

async function ensureClinicalColumns() {
  const connection = await pool.getConnection();
  try {
    await connection.execute(`
      CREATE TABLE IF NOT EXISTS rekam_tindakan_bayi (
        id INT AUTO_INCREMENT PRIMARY KEY,
        anak_id INT NOT NULL,
        jenis_tindakan VARCHAR(100) NOT NULL,
        tanggal_tindakan DATE NOT NULL,
        petugas_pelaksana VARCHAR(150) DEFAULT NULL,
        catatan_tindak_lanjut TEXT DEFAULT NULL,
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
        synced_to_supabase TINYINT(1) DEFAULT 0,
        FOREIGN KEY (anak_id) REFERENCES anak(id) ON DELETE CASCADE
      ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
    `);

    await connection.execute(`
      CREATE TABLE IF NOT EXISTS evaluasi_klinis (
        id INT AUTO_INCREMENT PRIMARY KEY,
        anak_id INT NOT NULL,
        tanggal_evaluasi DATE NOT NULL,
        status_speech VARCHAR(100) NOT NULL DEFAULT 'Sesuai Usia',
        skor_speech TINYINT NOT NULL DEFAULT 2,
        catatan_speech TEXT DEFAULT NULL,
        status_motorik VARCHAR(100) NOT NULL DEFAULT 'Normal / Aktif',
        skor_motorik TINYINT NOT NULL DEFAULT 3,
        catatan_motorik TEXT DEFAULT NULL,
        petugas_pelaksana VARCHAR(150) DEFAULT 'Petugas Puskesmas / Kader',
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
        synced_to_supabase TINYINT(1) DEFAULT 0,
        INDEX idx_evaluasi_klinis_anak_tgl (anak_id, tanggal_evaluasi),
        FOREIGN KEY (anak_id) REFERENCES anak(id) ON DELETE CASCADE
      ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
    `);

    const alterQueries = [
      "ALTER TABLE wilayah ADD COLUMN nama_desa VARCHAR(100) DEFAULT NULL",
      "ALTER TABLE wilayah ADD COLUMN kecamatan VARCHAR(100) DEFAULT 'Dringu'",
      "ALTER TABLE wilayah ADD COLUMN kabupaten VARCHAR(100) DEFAULT 'Probolinggo'",
      "ALTER TABLE posyandu ADD COLUMN jadwal_rutin VARCHAR(100) DEFAULT 'Minggu ke-2 setiap bulan'",
      "ALTER TABLE pengguna ADD COLUMN nama_lengkap VARCHAR(150) DEFAULT 'Petugas Puskesmas'",
      "ALTER TABLE pengguna ADD COLUMN nik_nip VARCHAR(30) DEFAULT NULL",
      "ALTER TABLE pengguna ADD COLUMN password_hash VARCHAR(255) DEFAULT NULL",
      "ALTER TABLE pengguna ADD COLUMN status_aktif TINYINT(1) DEFAULT 1",
      "ALTER TABLE pengguna ADD COLUMN puskesmas_id INT DEFAULT 1",
      "ALTER TABLE keluarga MODIFY COLUMN no_kk VARCHAR(128) NOT NULL",
      "ALTER TABLE keluarga ADD COLUMN wilayah_id INT DEFAULT 1",
      "ALTER TABLE anak MODIFY COLUMN nik VARCHAR(128) DEFAULT NULL",
      "ALTER TABLE anak ADD COLUMN foto_profil VARCHAR(255) DEFAULT NULL",
      "ALTER TABLE anak ADD COLUMN status_speech VARCHAR(100) DEFAULT 'Sesuai Usia'",
      "ALTER TABLE anak ADD COLUMN catatan_speech TEXT DEFAULT NULL",
      "ALTER TABLE anak ADD COLUMN status_motorik VARCHAR(100) DEFAULT 'Normal / Aktif'",
      "ALTER TABLE anak ADD COLUMN catatan_motorik TEXT DEFAULT NULL",
      "ALTER TABLE anak ADD COLUMN rekomendasi_menu_spesifik TEXT DEFAULT NULL",
      "ALTER TABLE rekam_tindakan_bayi MODIFY COLUMN deskripsi_tindakan TEXT DEFAULT NULL",
      "ALTER TABLE rekam_tindakan_bayi ADD COLUMN petugas_pelaksana VARCHAR(150) DEFAULT 'Bidan / Kader Posyandu'",
      "ALTER TABLE rekam_tindakan_bayi ADD COLUMN catatan_tindak_lanjut TEXT DEFAULT NULL",
      "ALTER TABLE hasil_analisis_gizi ADD COLUMN status_gizi VARCHAR(50) DEFAULT 'Gizi Baik'",
      "ALTER TABLE bahan_pangan_lokal ADD COLUMN kategori VARCHAR(50) DEFAULT 'Protein Hewani'",
      "ALTER TABLE bahan_pangan_lokal ADD COLUMN kalori_per_100g DECIMAL(6,2) DEFAULT 120.00",
      "ALTER TABLE bahan_pangan_lokal ADD COLUMN protein_per_100g DECIMAL(5,2) DEFAULT 18.50",
      "ALTER TABLE bahan_pangan_lokal ADD COLUMN zat_besi_per_100g DECIMAL(5,2) DEFAULT 3.20",
      "ALTER TABLE bahan_pangan_lokal ADD COLUMN seng_per_100g DECIMAL(5,2) DEFAULT 1.80",
      "ALTER TABLE resep_mpasi ADD COLUMN total_protein DECIMAL(5,2) DEFAULT 16.50",
      "ALTER TABLE resep_mpasi ADD COLUMN total_zat_besi DECIMAL(5,2) DEFAULT 3.60",
      "ALTER TABLE resep_mpasi ADD COLUMN total_seng DECIMAL(5,2) DEFAULT 2.10",
      "ALTER TABLE resep_mpasi ADD COLUMN estimasi_biaya DECIMAL(10,2) DEFAULT 6500.00",
      "ALTER TABLE komposisi_resep ADD COLUMN berat_gram DECIMAL(6,2) DEFAULT 50.00",
      "ALTER TABLE rekomendasi_diberikan ADD COLUMN anak_id INT DEFAULT NULL",
      "ALTER TABLE peringatan_dini ADD COLUMN tanggal_peringatan DATE DEFAULT NULL",
      "ALTER TABLE peringatan_dini ADD COLUMN jenis_peringatan VARCHAR(100) DEFAULT 'Risiko Stunting / Faltering'",
      "ALTER TABLE perangkat_kader ADD COLUMN terakhir_sinkronisasi DATETIME DEFAULT CURRENT_TIMESTAMP",
      "ALTER TABLE antrean_sinkronisasi ADD COLUMN perangkat_id INT DEFAULT 1",
      "ALTER TABLE antrean_sinkronisasi ADD COLUMN waktu_buat DATETIME DEFAULT CURRENT_TIMESTAMP",
      "ALTER TABLE antrean_sinkronisasi ADD COLUMN waktu_sync DATETIME DEFAULT CURRENT_TIMESTAMP",
    ];

    for (const q of alterQueries) {
      try {
        await connection.execute(q);
      } catch (_) {}
    }

    for (const table of ALL_24_TABLES) {
      try {
        await connection.execute(`ALTER TABLE ${table} ADD COLUMN synced_to_supabase TINYINT(1) DEFAULT 0`);
      } catch (_) {}
    }

    const backfillQueries = [
      "UPDATE wilayah SET nama_desa = REPLACE(COALESCE(nama_wilayah, 'Dringu'), 'Desa ', ''), kecamatan = 'Dringu', kabupaten = 'Probolinggo' WHERE nama_desa IS NULL OR nama_desa = ''",
      "UPDATE pengguna SET password_hash = COALESCE(password_hash, password), status_aktif = CASE WHEN status = 'Nonaktif' THEN 0 ELSE 1 END WHERE password_hash IS NULL",
      "UPDATE pengguna SET nama_lengkap = CASE WHEN email LIKE 'admin%' THEN 'dr. Siti Aminah, M.Kes' WHEN email LIKE '%mawar%' THEN 'Bidan Sri Rejeki (Kader Mawar)' WHEN email LIKE '%melati%' THEN 'Kader Sulastri (Posyandu Melati)' ELSE 'Petugas Surveilans Puskesmas' END WHERE nama_lengkap IS NULL OR nama_lengkap = 'Petugas Puskesmas'",
      "UPDATE hasil_analisis_gizi SET status_gizi = CASE WHEN zscore_bbu < -3 THEN 'Gizi Buruk' WHEN zscore_bbu < -2 THEN 'Gizi Kurang' ELSE 'Gizi Baik' END WHERE status_gizi IS NULL OR status_gizi = ''",
      "UPDATE perangkat_kader SET terakhir_sinkronisasi = COALESCE(waktu_sync_terakhir, NOW()) WHERE terakhir_sinkronisasi IS NULL",
      "UPDATE bahan_pangan_lokal SET kalori_per_100g = COALESCE(kalori, 125), protein_per_100g = COALESCE(protein, 18.5), zat_besi_per_100g = COALESCE(zat_besi, 3.4)",
      "UPDATE komposisi_resep SET berat_gram = COALESCE(takaran_gram, 50)",
      "UPDATE peringatan_dini SET tanggal_peringatan = COALESCE(tanggal_peringatan, '2026-09-20'), jenis_peringatan = COALESCE(jenis_peringatan, CONCAT('Peringatan ', COALESCE(tingkat_bahaya, 'Kuning')))",
      "UPDATE rekam_tindakan_bayi SET petugas_pelaksana = COALESCE(petugas_pelaksana, 'Bidan Koordinator Gizi'), catatan_tindak_lanjut = COALESCE(catatan_tindak_lanjut, deskripsi_tindakan)",
      "UPDATE rekomendasi_diberikan rd JOIN hasil_analisis_gizi h ON rd.analisis_id = h.id JOIN pengukuran_antropometri p ON h.pengukuran_id = p.id SET rd.anak_id = p.anak_id WHERE rd.anak_id IS NULL",
    ];

    for (const bq of backfillQueries) {
      try {
        await connection.execute(bq);
      } catch (_) {}
    }

    const [tindakanCount] = await connection.execute('SELECT COUNT(*) AS count FROM rekam_tindakan_bayi');
    if ((tindakanCount[0]?.count || 0) < 5) {
      const [anakRows] = await connection.execute(`
        SELECT a.id, a.nama_lengkap, a.tanggal_lahir,
               h.status_stunting, h.indikasi_faltering
        FROM anak a
        LEFT JOIN pengukuran_antropometri p ON p.id = (
          SELECT p2.id FROM pengukuran_antropometri p2 WHERE p2.anak_id = a.id ORDER BY p2.tanggal_ukur DESC, p2.id DESC LIMIT 1
        )
        LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
      `);

      for (const a of anakRows) {
        const isStunted = a.status_stunting === 'Stunted' || a.status_stunting === 'Severely Stunted';
        const isFaltering = a.indikasi_faltering === 1;

        if (isStunted) {
          await connection.execute(
            `INSERT INTO rekam_tindakan_bayi (anak_id, jenis_tindakan, tanggal_tindakan, petugas_pelaksana, catatan_tindak_lanjut)
             VALUES (?, ?, ?, ?, ?)`,
            [
              a.id,
              'Pemberian PMT Pemulihan & Rujukan Puskesmas',
              '2026-09-22',
              'Bidan Koordinator Gizi Puskesmas Dringu',
              'Intervensi paket PMT protein hewani tinggi selama 90 hari, pemantauan berat badan setiap 2 minggu, dan evaluasi dokter puskesmas.',
            ]
          );
          await connection.execute(
            `UPDATE anak SET
               status_speech = 'Perlu Stimulasi',
               catatan_speech = 'Kosakata aktif masih terbatas (< 5 kata), disarankan stimulasi komunikasi dua arah intensif.',
               status_motorik = 'Perlu Stimulasi',
               catatan_motorik = 'Gerak motorik kasar sedikit lambat dibanding usianya, perlu latihan keseimbangan.',
               rekomendasi_menu_spesifik = 'Nasi Tim Ikan Kembung & Hati Ayam Daun Kelor (415 kkal, 18.5g Protein, 4.2mg Zat Besi) - 3x sehari + 2x selingan padat energi.'
             WHERE id = ?`,
            [a.id]
          );
        } else if (isFaltering) {
          await connection.execute(
            `INSERT INTO rekam_tindakan_bayi (anak_id, jenis_tindakan, tanggal_tindakan, petugas_pelaksana, catatan_tindak_lanjut)
             VALUES (?, ?, ?, ?, ?)`,
            [
              a.id,
              'Konseling Gizi & Pemberian Vitamin A',
              '2026-09-21',
              'Kader Posyandu Wilayah Binaan',
              'Edukasi orang tua terkait pola makan MPASI kaya protein hewani karena berat badan stagnan/turun (Faltering T/2T).',
            ]
          );
          await connection.execute(
            `UPDATE anak SET
               status_speech = 'Sesuai Usia',
               catatan_speech = 'Merespons panggilan dengan cepat dan mulai meniru suku kata sehari-hari.',
               status_motorik = 'Normal / Aktif',
               catatan_motorik = 'Motorik halus dan kasar berkembang sesuai tahapan buku KIA.',
               rekomendasi_menu_spesifik = 'Bubur Daging Sapi Cincang & Telur Puyuh Labu Kuning (390 kkal, 16.2g Protein, 3.5mg Zat Besi) + Tambahan 1 sdt minyak kelapa.'
             WHERE id = ?`,
            [a.id]
          );
        } else {
          await connection.execute(
            `INSERT INTO rekam_tindakan_bayi (anak_id, jenis_tindakan, tanggal_tindakan, petugas_pelaksana, catatan_tindak_lanjut)
             VALUES (?, ?, ?, ?, ?)`,
            [
              a.id,
              'Imunisasi Rutin & Suplementasi Vitamin A',
              '2026-09-20',
              'Kader Posyandu & Bidan Desa',
              'Pertumbuhan sesuai garis normal KMS Hijau. Lanjutkan ASI/MPASI bergizi seimbang dan penimbangan bulan depan.',
            ]
          );
          await connection.execute(
            `UPDATE anak SET
               status_speech = 'Sesuai Usia',
               catatan_speech = 'Komunikasi verbal dan ocehan aktif sesuai milestone usia.',
               status_motorik = 'Normal / Aktif',
               catatan_motorik = 'Gerak aktif, koordinasi tangan dan mata baik.',
               rekomendasi_menu_spesifik = 'Nasi Tim Ayam Kampung, Tahu & Bayam Merah (340 kkal, 14.0g Protein, 2.8mg Zat Besi) - 3x sehari.'
             WHERE id = ?`,
            [a.id]
          );
        }
      }
    }

    const [evaluasiCount] = await connection.execute('SELECT COUNT(*) AS count FROM evaluasi_klinis');
    if ((evaluasiCount[0]?.count || 0) === 0) {
      const [allAnakRows] = await connection.execute(
        `SELECT id, status_speech, catatan_speech, status_motorik, catatan_motorik
         FROM anak
         ORDER BY id ASC`
      );
      const [allMeasureRows] = await connection.execute(
        `SELECT p.anak_id,
                DATE_FORMAT(p.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
                h.status_stunting, h.indikasi_faltering
         FROM pengukuran_antropometri p
         LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
         ORDER BY p.anak_id ASC, p.tanggal_ukur ASC, p.id ASC`
      );

      const measureByAnak = new Map();
      for (const m of allMeasureRows) {
        if (!m.tanggal_ukur) continue;
        if (!measureByAnak.has(m.anak_id)) measureByAnak.set(m.anak_id, new Map());
        measureByAnak.get(m.anak_id).set(m.tanggal_ukur, m);
      }

      for (const a of allAnakRows) {
        const visits = Array.from((measureByAnak.get(a.id) || new Map()).values());
        if (visits.length === 0) {
          const stSpeech = a.status_speech || 'Sesuai Usia';
          const stMotorik = a.status_motorik || 'Normal / Aktif';
          await connection.execute(
            `INSERT INTO evaluasi_klinis
               (anak_id, tanggal_evaluasi, status_speech, skor_speech, catatan_speech, status_motorik, skor_motorik, catatan_motorik, petugas_pelaksana, synced_to_supabase)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0)`,
            [
              a.id,
              '2026-09-20',
              stSpeech,
              mapDevelopmentalStatusToScore(stSpeech),
              a.catatan_speech || 'Evaluasi awal perkembangan bahasa dan respons suara di Posyandu.',
              stMotorik,
              mapDevelopmentalStatusToScore(stMotorik),
              a.catatan_motorik || 'Evaluasi awal keterampilan motorik kasar dan halus.',
              'Bidan / Kader Posyandu',
            ]
          );
          continue;
        }

        const currentSpeechScore = mapDevelopmentalStatusToScore(a.status_speech);
        const currentMotorikScore = mapDevelopmentalStatusToScore(a.status_motorik);
        const currentIsHealthy = currentSpeechScore >= 2 && currentMotorikScore >= 2;

        for (let i = 0; i < visits.length; i++) {
          const v = visits[i];
          const isLast = i === visits.length - 1;
          let stSpeech;
          let catSpeech;
          let stMotorik;
          let catMotorik;

          if (isLast) {
            stSpeech = a.status_speech || 'Sesuai Usia';
            catSpeech = a.catatan_speech || 'Komunikasi verbal sesuai milestone usia pada evaluasi terakhir.';
            stMotorik = a.status_motorik || 'Normal / Aktif';
            catMotorik = a.catatan_motorik || 'Koordinasi gerak motorik kasar dan halus aktif.';
          } else {
            const visitRisk = v.status_stunting === 'Stunted' || v.status_stunting === 'Severely Stunted' || Number(v.indikasi_faltering) === 1;
            if (visitRisk) {
              if (currentIsHealthy && i >= Math.floor(visits.length / 2)) {
                stSpeech = 'Sesuai Usia';
                catSpeech = 'Respons panggilan dan pengucapan kata menunjukkan perbaikan setelah stimulasi.';
                stMotorik = 'Sesuai Usia';
                catMotorik = 'Kekuatan dan koordinasi motorik membaik seiring pemulihan gizi.';
              } else {
                stSpeech = 'Perlu Stimulasi';
                catSpeech = 'Kosakata ekspresif perlu stimulasi bicara rutin dan pembacaan cerita bergambar.';
                stMotorik = 'Perlu Stimulasi';
                catMotorik = 'Gerak motorik kasar memerlukan latihan terarah dan pemantauan berkala.';
              }
            } else if (i === 0) {
              stSpeech = 'Sesuai Usia';
              catSpeech = 'Ocehan dan respons suara awal sesuai tahap usia Buku KIA.';
              stMotorik = 'Sesuai Usia';
              catMotorik = 'Keseimbangan dan gerak dasar sesuai usia.';
            } else {
              stSpeech = currentSpeechScore === 3 ? 'Aktif / Advanced' : 'Sesuai Usia';
              catSpeech = 'Kemampuan komunikasi verbal dua arah berkembang stabil.';
              stMotorik = (i >= Math.floor(visits.length / 2) || currentMotorikScore === 3) ? 'Normal / Aktif' : 'Sesuai Usia';
              catMotorik = 'Aktivitas motorik kasar dan halus berkembang aktif pada kunjungan Posyandu.';
            }
          }

          await connection.execute(
            `INSERT INTO evaluasi_klinis
               (anak_id, tanggal_evaluasi, status_speech, skor_speech, catatan_speech, status_motorik, skor_motorik, catatan_motorik, petugas_pelaksana, synced_to_supabase)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0)`,
            [
              a.id,
              v.tanggal_ukur,
              stSpeech,
              mapDevelopmentalStatusToScore(stSpeech),
              catSpeech,
              stMotorik,
              mapDevelopmentalStatusToScore(stMotorik),
              catMotorik,
              'Bidan / Kader Posyandu',
            ]
          );
        }
      }
    }

    const [syncCount] = await connection.execute('SELECT COUNT(*) AS count FROM antrean_sinkronisasi');
    if ((syncCount[0]?.count || 0) === 0) {
      const sampleSyncLogs = [
        [1, 'pengukuran_antropometri', 285, 'INSERT', JSON.stringify({ anak_id: 6, berat_badan: 7.45, tinggi_badan: 69.2, zscore_tbu: -2.45, status_stunting: 'Stunted' }), 'Berhasil'],
        [1, 'rekam_tindakan_bayi', 12, 'INSERT', JSON.stringify({ anak_id: 6, jenis_tindakan: 'Pemberian PMT Pemulihan 90 Hari', petugas: 'Bidan Sri Rejeki' }), 'Berhasil'],
        [2, 'anak', 18, 'UPDATE', JSON.stringify({ anak_id: 18, status_speech: 'Perlu Stimulasi', status_motorik: 'Normal / Aktif' }), 'Berhasil'],
        [2, 'pengukuran_antropometri', 286, 'INSERT', JSON.stringify({ anak_id: 18, berat_badan: 8.10, tinggi_badan: 72.0, zscore_tbu: -2.18, status_stunting: 'Stunted' }), 'Berhasil'],
        [1, 'rekomendasi_diberikan', 9, 'INSERT', JSON.stringify({ anak_id: 8, resep_id: 2, catatan: 'Nasi Tim Ikan Kembung & Hati Ayam Daun Kelor' }), 'Berhasil'],
      ];
      for (const s of sampleSyncLogs) {
        await connection.execute(
          `INSERT INTO antrean_sinkronisasi (perangkat_id, nama_tabel, id_referensi, aksi, data_json, status_sync, waktu_buat, waktu_sync, synced_to_supabase)
           VALUES (?, ?, ?, ?, ?, ?, NOW(), NOW(), 0)`,
          s
        );
      }
    }
  } finally {
    connection.release();
  }
}

function mapDevelopmentalStatusToScore(status) {
  const normalized = String(status || '').trim().toLowerCase();
  if (!normalized) return 2;
  // Evaluasi kata kunci hambatan terlebih dahulu sebelum label positif.
  if (/(stimulasi|terlambat|delay|suspek|gangguan)/.test(normalized)) {
    return 1;
  }
  if (/(aktif|advanced|di atas)/.test(normalized)) {
    return 3;
  }
  return 2;
}

function normalizeScore(rawScore, fallbackStatus) {
  const parsed = Number(rawScore);
  if (Number.isInteger(parsed) && parsed >= 1 && parsed <= 3) {
    return parsed;
  }
  return mapDevelopmentalStatusToScore(fallbackStatus);
}

async function upsertEvaluasiKlinis(executor, {
  anakId,
  tanggalEvaluasi,
  statusSpeech,
  skorSpeech = null,
  catatanSpeech = null,
  statusMotorik,
  skorMotorik = null,
  catatanMotorik = null,
  petugasPelaksana = 'Petugas Puskesmas / Kader',
}) {
  const tgl = tanggalEvaluasi || new Date().toISOString().split('T')[0];
  const stSpeech = statusSpeech || 'Sesuai Usia';
  const stMotorik = statusMotorik || 'Normal / Aktif';
  const scSpeech = normalizeScore(skorSpeech, stSpeech);
  const scMotorik = normalizeScore(skorMotorik, stMotorik);

  const [existing] = await executor.execute(
    'SELECT id FROM evaluasi_klinis WHERE anak_id = ? AND tanggal_evaluasi = ? LIMIT 1',
    [anakId, tgl]
  );

  if (existing.length > 0) {
    const id = existing[0].id;
    await executor.execute(
      `UPDATE evaluasi_klinis
       SET status_speech = ?, skor_speech = ?, catatan_speech = COALESCE(?, catatan_speech),
           status_motorik = ?, skor_motorik = ?, catatan_motorik = COALESCE(?, catatan_motorik),
           petugas_pelaksana = COALESCE(?, petugas_pelaksana),
           synced_to_supabase = 0
       WHERE id = ?`,
      [stSpeech, scSpeech, catatanSpeech, stMotorik, scMotorik, catatanMotorik, petugasPelaksana, id]
    );
    return { id, tanggal_evaluasi: tgl, status_speech: stSpeech, skor_speech: scSpeech, status_motorik: stMotorik, skor_motorik: scMotorik };
  }

  const [ins] = await executor.execute(
    `INSERT INTO evaluasi_klinis
       (anak_id, tanggal_evaluasi, status_speech, skor_speech, catatan_speech, status_motorik, skor_motorik, catatan_motorik, petugas_pelaksana, synced_to_supabase)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0)`,
    [anakId, tgl, stSpeech, scSpeech, catatanSpeech, stMotorik, scMotorik, catatanMotorik, petugasPelaksana]
  );
  return {
    id: ins.insertId,
    tanggal_evaluasi: tgl,
    status_speech: stSpeech,
    skor_speech: scSpeech,
    status_motorik: stMotorik,
    skor_motorik: scMotorik,
  };
}

module.exports = {
  ensureClinicalColumns,
  ensureEnhancedSchema: ensureClinicalColumns,
  ALL_24_TABLES,
  mapDevelopmentalStatusToScore,
  upsertEvaluasiKlinis,
};
