const bcrypt = require('bcryptjs');
const { pool, testConnection } = require('../config/database');
const { ensureEnhancedSchema } = require('../config/migrateSchema');

async function seedCleanProduction() {
  await testConnection();
  await ensureEnhancedSchema();
  const connection = await pool.getConnection();

  try {
    await connection.beginTransaction();

    await connection.execute('SET FOREIGN_KEY_CHECKS = 0');
    await connection.execute('TRUNCATE TABLE rekam_tindakan_bayi');
    await connection.execute('TRUNCATE TABLE rekomendasi_diberikan');
    await connection.execute('TRUNCATE TABLE catatan_imunisasi');
    await connection.execute('TRUNCATE TABLE catatan_vitamin');
    await connection.execute('TRUNCATE TABLE riwayat_penyakit');
    await connection.execute('TRUNCATE TABLE peringatan_dini');
    await connection.execute('TRUNCATE TABLE hasil_analisis_gizi');
    await connection.execute('TRUNCATE TABLE pengukuran_antropometri');
    await connection.execute('TRUNCATE TABLE kehadiran');
    await connection.execute('TRUNCATE TABLE antrean_sinkronisasi');
    await connection.execute('TRUNCATE TABLE anak');
    await connection.execute('TRUNCATE TABLE keluarga');
    await connection.execute('SET FOREIGN_KEY_CHECKS = 1');

    await connection.execute(`INSERT IGNORE INTO peran (id, nama_peran) VALUES (1, 'Admin Puskesmas')`);
    await connection.execute(`INSERT IGNORE INTO peran (id, nama_peran) VALUES (2, 'Petugas Gizi')`);
    await connection.execute(`INSERT IGNORE INTO peran (id, nama_peran) VALUES (3, 'Kader Posyandu')`);

    const desaList = [
      { id: 1, nama: 'Dringu' },
      { id: 2, nama: 'Kalisalam' },
      { id: 3, nama: 'Kedungdalem' },
      { id: 4, nama: 'Pabean' },
    ];

    for (const d of desaList) {
      await connection.execute(
        `INSERT INTO wilayah (id, nama_desa, kecamatan, kabupaten)
         VALUES (?, ?, 'Dringu', 'Probolinggo')
         ON DUPLICATE KEY UPDATE nama_desa = VALUES(nama_desa), kecamatan = 'Dringu', kabupaten = 'Probolinggo'`,
        [d.id, d.nama]
      );
    }

    await connection.execute(
      `INSERT INTO puskesmas (id, nama_puskesmas, wilayah_id, alamat)
       VALUES (1, 'Puskesmas Dringu', 1, 'Jl. Raya Dringu No. 12, Dringu, Probolinggo')
       ON DUPLICATE KEY UPDATE nama_puskesmas = VALUES(nama_puskesmas), alamat = VALUES(alamat)`
    );

    const posyanduList = [
      { id: 1, nama: 'Posyandu Mawar 1', desaId: 1, jadwal: 'Minggu ke-1', slug: 'mawar1' },
      { id: 2, nama: 'Posyandu Mawar 2', desaId: 1, jadwal: 'Minggu ke-2', slug: 'mawar2' },
      { id: 3, nama: 'Posyandu Melati 1', desaId: 2, jadwal: 'Minggu ke-1', slug: 'melati1' },
      { id: 4, nama: 'Posyandu Melati 2', desaId: 2, jadwal: 'Minggu ke-2', slug: 'melati2' },
      { id: 5, nama: 'Posyandu Anggrek 1', desaId: 3, jadwal: 'Minggu ke-1', slug: 'anggrek1' },
      { id: 6, nama: 'Posyandu Anggrek 2', desaId: 3, jadwal: 'Minggu ke-2', slug: 'anggrek2' },
      { id: 7, nama: 'Posyandu Kamboja 1', desaId: 4, jadwal: 'Minggu ke-3', slug: 'kamboja1' },
      { id: 8, nama: 'Posyandu Kamboja 2', desaId: 4, jadwal: 'Minggu ke-3', slug: 'kamboja2' },
      { id: 9, nama: 'Posyandu Kenanga 1', desaId: 1, jadwal: 'Minggu ke-4', slug: 'kenanga1' },
      { id: 10, nama: 'Posyandu Kenanga 2', desaId: 2, jadwal: 'Minggu ke-4', slug: 'kenanga2' },
    ];

    for (const p of posyanduList) {
      await connection.execute(
        `INSERT INTO posyandu (id, nama_posyandu, puskesmas_id, wilayah_id, jadwal_rutin)
         VALUES (?, ?, 1, ?, ?)
         ON DUPLICATE KEY UPDATE nama_posyandu = VALUES(nama_posyandu), wilayah_id = VALUES(wilayah_id), jadwal_rutin = VALUES(jadwal_rutin)`,
        [p.id, p.nama, p.desaId, p.jadwal]
      );
    }

    const saltAdmin = await bcrypt.genSalt(10);
    const passAdmin = await bcrypt.hash('AdminDringu2026!', saltAdmin);

    await connection.execute(
      `INSERT INTO pengguna (peran_id, puskesmas_id, posyandu_id, nama_lengkap, nik_nip, email, password_hash, status_aktif)
       VALUES (1, 1, NULL, 'dr. Siti Aminah, M.Kes', '198204152009022004', 'admin.dringu@tumbuhsehat.id', ?, TRUE)
       ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash), peran_id = 1, posyandu_id = NULL, status_aktif = TRUE`,
      [passAdmin]
    );

    const saltKader = await bcrypt.genSalt(10);
    const officialEmails = ['admin.dringu@tumbuhsehat.id'];

    for (const p of posyanduList) {
      const namaCapitalized = p.slug.charAt(0).toUpperCase() + p.slug.slice(1);
      const plainPassword = `Kader${namaCapitalized}2026!`;
      const hashedPassword = await bcrypt.hash(plainPassword, saltKader);
      const email = `kader.${p.slug}@tumbuhsehat.id`;
      const nikNip = `351301990000${p.id.toString().padStart(4, '0')}`;
      officialEmails.push(email);

      await connection.execute(
        `INSERT INTO pengguna (peran_id, puskesmas_id, posyandu_id, nama_lengkap, nik_nip, email, password_hash, status_aktif)
         VALUES (3, 1, ?, ?, ?, ?, ?, TRUE)
         ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash), peran_id = 3, posyandu_id = VALUES(posyandu_id), status_aktif = TRUE`,
        [p.id, `Kader ${p.nama}`, nikNip, email, hashedPassword]
      );

      const [u] = await connection.execute('SELECT id FROM pengguna WHERE email = ? LIMIT 1', [email]);
      const userId = u[0]?.id;

      if (userId) {
        await connection.execute(
          `INSERT INTO perangkat_kader (pengguna_id, kode_perangkat, terakhir_sinkronisasi)
           VALUES (?, ?, NOW())
           ON DUPLICATE KEY UPDATE terakhir_sinkronisasi = NOW()`,
          [userId, `TAB-DRINGU-${p.id.toString().padStart(2, '0')}`]
        );
      }
    }

    await connection.query(
      `DELETE FROM pengguna WHERE email NOT IN (?)`,
      [officialEmails]
    );

    const todayStr = new Date().toISOString().split('T')[0];
    for (const p of posyanduList) {
      await connection.execute(
        `INSERT INTO jadwal_kegiatan (posyandu_id, tanggal_kegiatan, jenis_kegiatan, keterangan)
         VALUES (?, ?, 'Penimbangan Rutin', ?)`,
        [p.id, todayStr, `Sesi Penimbangan Rutin ${p.nama}`]
      );
    }

    let balitaCount = 0;
    for (const p of posyanduList) {
      for (let i = 1; i <= 2; i++) {
        balitaCount++;
        const noKk = `3513010100${balitaCount.toString().padStart(4, '0')}`;
        const nikAnak = `351301010${(balitaCount * 11).toString().padStart(5, '0')}`;
        const gender = (balitaCount % 2 === 1) ? 'L' : 'P';

        const [kelRes] = await connection.execute(
          `INSERT INTO keluarga (no_kk, nama_ayah, nama_ibu, alamat_domisili, no_telepon, wilayah_id)
           VALUES (?, ?, ?, ?, ?, ?)`,
          [
            noKk,
            `Bpk. Siswanto ${balitaCount}`,
            `Ibu Siti Rahma ${balitaCount}`,
            `Wilayah ${p.nama}, Kecamatan Dringu`,
            `081234567${balitaCount.toString().padStart(3, '0')}`,
            p.desaId,
          ]
        );
        const keluargaId = kelRes.insertId;

        const ageMonths = 6 + ((balitaCount * 3) % 18);
        const birthDate = new Date();
        birthDate.setMonth(birthDate.getMonth() - ageMonths);
        const birthDateStr = birthDate.toISOString().split('T')[0];

        const beratLahir = gender === 'L' ? 3.2 : 3.1;
        const panjangLahir = gender === 'L' ? 49.5 : 48.8;
        const namaBalita = `${gender === 'L' ? 'Ananda' : 'Adinda'} ${p.slug.toUpperCase()} #${i}`;

        await connection.execute(
          `INSERT INTO anak (keluarga_id, posyandu_id, nik, nama_lengkap, jenis_kelamin, tanggal_lahir, berat_lahir, panjang_lahir)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?)`,
          [
            keluargaId,
            p.id,
            nikAnak,
            namaBalita,
            gender,
            birthDateStr,
            beratLahir,
            panjangLahir,
          ]
        );
      }
    }

    await connection.commit();
    process.exit(0);
  } catch (error) {
    await connection.rollback();
    console.error('Gagal menjalankan seeding:', error.message);
    process.exit(1);
  } finally {
    connection.release();
  }
}

seedCleanProduction();
