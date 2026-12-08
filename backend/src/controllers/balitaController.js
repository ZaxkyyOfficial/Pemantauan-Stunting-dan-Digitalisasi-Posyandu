const pool = require('../config/database');
const { triggerBatchSync } = require('../services/supabaseSyncService');
const { invalidateAnalyticsCache } = require('../middleware/cacheMiddleware');
const { encryptData, decryptData } = require('../middleware/crypto');

const getAllKeluarga = async (req, res, next) => {
  try {
    const { search = '', wilayah_id = '', page = 1, limit = 20 } = req.query;
    const offset = (Math.max(1, parseInt(page, 10)) - 1) * Math.max(1, parseInt(limit, 10));
    const pageLimit = Math.max(1, parseInt(limit, 10));

    let whereClause = 'WHERE 1=1';
    const params = [];

    if (search) {
      whereClause += ' AND (k.no_kk LIKE ? OR k.nama_ayah LIKE ? OR k.nama_ibu LIKE ?)';
      const likeSearch = `%${search}%`;
      params.push(likeSearch, likeSearch, likeSearch);
    }

    if (wilayah_id) {
      whereClause += ' AND k.wilayah_id = ?';
      params.push(wilayah_id);
    }

    const [countRows] = await pool.execute(
      `SELECT COUNT(*) AS total FROM keluarga k ${whereClause}`,
      params
    );
    const totalData = countRows[0].total;

    const [rows] = await pool.execute(
      `SELECT k.id, k.no_kk, k.nama_ayah, k.nama_ibu, k.no_telepon,
              k.alamat_domisili, k.wilayah_id,
              w.nama_desa, w.kecamatan, w.kabupaten,
              (SELECT COUNT(*) FROM anak a WHERE a.keluarga_id = k.id) AS jumlah_anak
       FROM keluarga k
       LEFT JOIN wilayah w ON k.wilayah_id = w.id
       ${whereClause}
       ORDER BY k.id DESC
       LIMIT ${pageLimit} OFFSET ${offset}`,
      params
    );

    const decryptedRows = rows.map((r) => ({
      ...r,
      no_kk: r.no_kk ? decryptData(r.no_kk) : r.no_kk,
    }));

    return res.status(200).json({
      sukses: true,
      pesan: 'Data keluarga berhasil diambil.',
      meta: {
        total_data: totalData,
        halaman_sekarang: parseInt(page, 10),
        batas_per_halaman: pageLimit,
        total_halaman: Math.ceil(totalData / pageLimit),
      },
      data: decryptedRows,
    });
  } catch (error) {
    next(error);
  }
};

const getKeluargaById = async (req, res, next) => {
  try {
    const { id } = req.params;

    const [keluargaRows] = await pool.execute(
      `SELECT k.id, k.no_kk, k.nama_ayah, k.nama_ibu, k.no_telepon,
              k.alamat_domisili, k.wilayah_id,
              w.nama_desa, w.kecamatan, w.kabupaten
       FROM keluarga k
       LEFT JOIN wilayah w ON k.wilayah_id = w.id
       WHERE k.id = ?`,
      [id]
    );

    if (keluargaRows.length === 0) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Data keluarga tidak ditemukan.',
      });
    }

    const [anakRows] = await pool.execute(
      `SELECT a.id, a.nik, a.nama_lengkap, a.jenis_kelamin,
              DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
              a.berat_lahir, a.panjang_lahir, a.posyandu_id,
              p.nama_posyandu
       FROM anak a
       LEFT JOIN posyandu p ON a.posyandu_id = p.id
       WHERE a.keluarga_id = ?
       ORDER BY a.tanggal_lahir ASC`,
      [id]
    );

    const keluarga = {
      ...keluargaRows[0],
      no_kk: keluargaRows[0].no_kk ? decryptData(keluargaRows[0].no_kk) : keluargaRows[0].no_kk,
      daftar_anak: anakRows.map((a) => ({
        ...a,
        nik: a.nik ? decryptData(a.nik) : a.nik,
      })),
    };

    return res.status(200).json({
      sukses: true,
      pesan: 'Detail keluarga berhasil diambil.',
      data: keluarga,
    });
  } catch (error) {
    next(error);
  }
};

const createKeluarga = async (req, res, next) => {
  try {
    const {
      no_kk: rawNoKk,
      nama_ayah = null,
      nama_ibu,
      no_telepon = null,
      alamat_domisili = null,
      wilayah_id = null,
    } = req.body;

    const no_kk = rawNoKk ? decryptData(rawNoKk) : null;

    if (!no_kk || !nama_ibu) {
      return res.status(400).json({
        sukses: false,
        pesan: 'Nomor Kartu Keluarga (no_kk) dan nama_ibu wajib diisi.',
      });
    }

    const encryptedNoKk = encryptData(no_kk);

    const [existing] = await pool.execute(
      'SELECT id FROM keluarga WHERE no_kk IN (?, ?)',
      [no_kk, encryptedNoKk]
    );
    if (existing.length > 0) {
      return res.status(409).json({
        sukses: false,
        pesan: 'Nomor Kartu Keluarga (no_kk) sudah terdaftar di sistem.',
      });
    }

    const [result] = await pool.execute(
      `INSERT INTO keluarga (no_kk, nama_ayah, nama_ibu, no_telepon, alamat_domisili, wilayah_id, synced_to_supabase)
       VALUES (?, ?, ?, ?, ?, ?, 0)`,
      [encryptedNoKk, nama_ayah, nama_ibu, no_telepon, alamat_domisili, wilayah_id]
    );

    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.status(201).json({
      sukses: true,
      pesan: 'Data keluarga berhasil ditambahkan.',
      data: {
        id: result.insertId,
        no_kk,
        nama_ayah,
        nama_ibu,
        no_telepon,
        alamat_domisili,
        wilayah_id,
      },
    });
  } catch (error) {
    next(error);
  }
};

const updateKeluarga = async (req, res, next) => {
  try {
    const { id } = req.params;
    const { no_kk: rawNoKk, nama_ayah, nama_ibu, no_telepon, alamat_domisili, wilayah_id } = req.body;
    const no_kk = rawNoKk ? decryptData(rawNoKk) : undefined;
    const encryptedNoKk = no_kk ? encryptData(no_kk) : undefined;

    const [existing] = await pool.execute('SELECT * FROM keluarga WHERE id = ?', [id]);
    if (existing.length === 0) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Data keluarga tidak ditemukan.',
      });
    }

    const current = existing[0];
    const currentDecryptedKk = current.no_kk ? decryptData(current.no_kk) : current.no_kk;

    if (no_kk && no_kk !== currentDecryptedKk) {
      const [dup] = await pool.execute(
        'SELECT id FROM keluarga WHERE no_kk IN (?, ?) AND id != ?',
        [no_kk, encryptedNoKk, id]
      );
      if (dup.length > 0) {
        return res.status(409).json({
          sukses: false,
          pesan: 'Nomor KK baru sudah digunakan oleh keluarga lain.',
        });
      }
    }

    await pool.execute(
      `UPDATE keluarga
       SET no_kk = ?, nama_ayah = ?, nama_ibu = ?, no_telepon = ?, alamat_domisili = ?, wilayah_id = ?, synced_to_supabase = 0
       WHERE id = ?`,
      [
        encryptedNoKk ?? current.no_kk,
        nama_ayah !== undefined ? nama_ayah : current.nama_ayah,
        nama_ibu ?? current.nama_ibu,
        no_telepon !== undefined ? no_telepon : current.no_telepon,
        alamat_domisili !== undefined ? alamat_domisili : current.alamat_domisili,
        wilayah_id !== undefined ? wilayah_id : current.wilayah_id,
        id,
      ]
    );

    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.status(200).json({
      sukses: true,
      pesan: 'Data keluarga berhasil diperbarui.',
    });
  } catch (error) {
    next(error);
  }
};

const deleteKeluarga = async (req, res, next) => {
  try {
    const { id } = req.params;

    const [existing] = await pool.execute('SELECT id FROM keluarga WHERE id = ?', [id]);
    if (existing.length === 0) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Data keluarga tidak ditemukan.',
      });
    }

    await pool.execute('DELETE FROM keluarga WHERE id = ?', [id]);
    await invalidateAnalyticsCache();

    return res.status(200).json({
      sukses: true,
      pesan: 'Data keluarga berhasil dihapus.',
    });
  } catch (error) {
    next(error);
  }
};

const getAllAnak = async (req, res, next) => {
  try {
    const {
      search = '',
      posyandu_id = '',
      jenis_kelamin = '',
      keluarga_id = '',
      page = 1,
      limit = 20,
    } = req.query;

    const offset = (Math.max(1, parseInt(page, 10)) - 1) * Math.max(1, parseInt(limit, 10));
    const pageLimit = Math.max(1, parseInt(limit, 10));

    let whereClause = 'WHERE 1=1';
    const params = [];

    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    const posyanduId = isKader && req.user.posyandu_id ? req.user.posyandu_id : posyandu_id;

    if (posyanduId) {
      whereClause += ' AND a.posyandu_id = ?';
      params.push(posyanduId);
    }

    if (search) {
      whereClause += ' AND (a.nama_lengkap LIKE ? OR a.nik LIKE ? OR k.nama_ibu LIKE ?)';
      const likeSearch = `%${search}%`;
      params.push(likeSearch, likeSearch, likeSearch);
    }

    if (jenis_kelamin && ['L', 'P'].includes(jenis_kelamin.toUpperCase())) {
      whereClause += ' AND a.jenis_kelamin = ?';
      params.push(jenis_kelamin.toUpperCase());
    }

    if (keluarga_id) {
      whereClause += ' AND a.keluarga_id = ?';
      params.push(keluarga_id);
    }

    const [countRows] = await pool.execute(
      `SELECT COUNT(*) AS total
       FROM anak a
       LEFT JOIN keluarga k ON a.keluarga_id = k.id
       ${whereClause}`,
      params
    );
    const totalData = countRows[0].total;

    const [rows] = await pool.execute(
      `SELECT a.id, a.nik, a.nama_lengkap, a.jenis_kelamin,
              DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
              TIMESTAMPDIFF(MONTH, a.tanggal_lahir, CURDATE()) AS usia_bulan_sekarang,
              a.berat_lahir, a.panjang_lahir, a.foto_profil,
              a.status_speech, a.catatan_speech, a.status_motorik, a.catatan_motorik,
              a.rekomendasi_menu_spesifik,
              a.keluarga_id, k.no_kk, k.nama_ibu, k.nama_ayah, k.alamat_domisili,
              a.posyandu_id, p.nama_posyandu,
              (
                SELECT h.status_stunting
                FROM pengukuran_antropometri pa
                JOIN hasil_analisis_gizi h ON h.pengukuran_id = pa.id
                WHERE pa.anak_id = a.id
                ORDER BY pa.tanggal_ukur DESC, pa.id DESC
                LIMIT 1
              ) AS status_stunting_terakhir,
              (
                SELECT h.status_gizi
                FROM pengukuran_antropometri pa
                JOIN hasil_analisis_gizi h ON h.pengukuran_id = pa.id
                WHERE pa.anak_id = a.id
                ORDER BY pa.tanggal_ukur DESC, pa.id DESC
                LIMIT 1
              ) AS status_gizi_terakhir
       FROM anak a
       LEFT JOIN keluarga k ON a.keluarga_id = k.id
       LEFT JOIN posyandu p ON a.posyandu_id = p.id
       ${whereClause}
       ORDER BY a.id DESC
       LIMIT ${pageLimit} OFFSET ${offset}`,
      params
    );

    const decryptedRows = rows.map((r) => ({
      ...r,
      nik: r.nik ? decryptData(r.nik) : r.nik,
      no_kk: r.no_kk ? decryptData(r.no_kk) : r.no_kk,
    }));

    return res.status(200).json({
      sukses: true,
      pesan: 'Data balita berhasil diambil.',
      meta: {
        total_data: totalData,
        halaman_sekarang: parseInt(page, 10),
        batas_per_halaman: pageLimit,
        total_halaman: Math.ceil(totalData / pageLimit),
      },
      data: decryptedRows,
    });
  } catch (error) {
    next(error);
  }
};

const getAnakById = async (req, res, next) => {
  try {
    const { id } = req.params;

    const [anakRows] = await pool.execute(
      `SELECT a.id, a.nik, a.nama_lengkap, a.jenis_kelamin,
              DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
              TIMESTAMPDIFF(MONTH, a.tanggal_lahir, CURDATE()) AS usia_bulan_sekarang,
              a.berat_lahir, a.panjang_lahir, a.foto_profil,
              a.status_speech, a.catatan_speech, a.status_motorik, a.catatan_motorik,
              a.rekomendasi_menu_spesifik,
              a.keluarga_id, k.no_kk, k.nama_ayah, k.nama_ibu, k.no_telepon, k.alamat_domisili,
              a.posyandu_id, p.nama_posyandu
       FROM anak a
       LEFT JOIN keluarga k ON a.keluarga_id = k.id
       LEFT JOIN posyandu p ON a.posyandu_id = p.id
       WHERE a.id = ?`,
      [id]
    );

    if (anakRows.length === 0) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Data balita tidak ditemukan.',
      });
    }

    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    if (isKader && req.user.posyandu_id && anakRows[0].posyandu_id !== req.user.posyandu_id) {
      return res.status(403).json({
        sukses: false,
        pesan: 'Akses ditolak: Data balita berada di luar wilayah Posyandu Anda.',
      });
    }

    const [riwayatPengukuran] = await pool.execute(
      `SELECT pa.id, DATE_FORMAT(pa.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
              pa.berat_badan, pa.tinggi_badan, pa.lingkar_kepala,
              h.zscore_bbu, h.zscore_tbu, h.zscore_bbtb,
              h.status_stunting, h.status_gizi, h.indikasi_faltering
       FROM pengukuran_antropometri pa
       LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = pa.id
       WHERE pa.anak_id = ?
       ORDER BY pa.tanggal_ukur DESC, pa.id DESC`,
      [id]
    );

    const [riwayatTindakan] = await pool.execute(
      `SELECT id, anak_id, jenis_tindakan,
              DATE_FORMAT(tanggal_tindakan, '%Y-%m-%d') AS tanggal_tindakan,
              petugas_pelaksana, catatan_tindak_lanjut
       FROM rekam_tindakan_bayi
       WHERE anak_id = ?
       ORDER BY tanggal_tindakan DESC, id DESC`,
      [id]
    );

    const [peringatanDini] = await pool.execute(
      `SELECT id, DATE_FORMAT(tanggal_peringatan, '%Y-%m-%d') AS tanggal_peringatan,
              jenis_peringatan, pesan_peringatan, status_tindak_lanjut
       FROM peringatan_dini
       WHERE anak_id = ?
       ORDER BY tanggal_peringatan DESC, id DESC`,
      [id]
    );

    const child = anakRows[0];

    return res.status(200).json({
      sukses: true,
      pesan: 'Detail balita berhasil diambil.',
      data: {
        ...child,
        nik: child.nik ? decryptData(child.nik) : child.nik,
        no_kk: child.no_kk ? decryptData(child.no_kk) : child.no_kk,
        riwayat_pengukuran: riwayatPengukuran,
        rekam_tindakan_bayi: riwayatTindakan.map((t) => ({
          ...t,
          catatan_tindak_lanjut: t.catatan_tindak_lanjut ? decryptData(t.catatan_tindak_lanjut) : t.catatan_tindak_lanjut,
        })),
        peringatan_dini: peringatanDini,
      },
    });
  } catch (error) {
    next(error);
  }
};

const createAnak = async (req, res, next) => {
  try {
    const {
      keluarga_id = null,
      posyandu_id = null,
      nik: rawNik = null,
      nama_lengkap,
      jenis_kelamin,
      tanggal_lahir,
      berat_lahir = null,
      panjang_lahir = null,
      status_speech = 'Sesuai Usia',
      catatan_speech = null,
      status_motorik = 'Normal / Aktif',
      catatan_motorik = null,
      rekomendasi_menu_spesifik = null,
    } = req.body;

    const nik = rawNik ? decryptData(rawNik) : null;
    const encryptedNik = nik ? encryptData(nik) : null;
    const fotoProfil = req.file ? `/public/uploads/foto-balita/${req.file.filename}` : null;

    if (!nama_lengkap || !jenis_kelamin || !tanggal_lahir) {
      return res.status(400).json({
        sukses: false,
        pesan: 'Field nama_lengkap, jenis_kelamin (L/P), dan tanggal_lahir wajib diisi.',
      });
    }

    const gender = jenis_kelamin.toUpperCase();
    if (!['L', 'P'].includes(gender)) {
      return res.status(400).json({
        sukses: false,
        pesan: 'jenis_kelamin harus bernilai L (Laki-laki) atau P (Perempuan).',
      });
    }

    if (nik) {
      const [existingNik] = await pool.execute(
        'SELECT id FROM anak WHERE nik IN (?, ?)',
        [nik, encryptedNik]
      );
      if (existingNik.length > 0) {
        return res.status(409).json({
          sukses: false,
          pesan: 'NIK balita sudah terdaftar di sistem.',
        });
      }
    }

    const effectivePosyanduId = (req.user && req.user.posyandu_id && !posyandu_id)
      ? req.user.posyandu_id
      : posyandu_id;

    const [result] = await pool.execute(
      `INSERT INTO anak
         (keluarga_id, posyandu_id, nik, nama_lengkap, jenis_kelamin, tanggal_lahir,
          berat_lahir, panjang_lahir, foto_profil,
          status_speech, catatan_speech, status_motorik, catatan_motorik, rekomendasi_menu_spesifik,
          synced_to_supabase)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)`,
      [
        keluarga_id,
        effectivePosyanduId,
        encryptedNik,
        nama_lengkap,
        gender,
        tanggal_lahir,
        berat_lahir,
        panjang_lahir,
        fotoProfil,
        status_speech,
        catatan_speech,
        status_motorik,
        catatan_motorik,
        rekomendasi_menu_spesifik,
      ]
    );

    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.status(201).json({
      sukses: true,
      pesan: 'Data balita berhasil didaftarkan.',
      data: {
        id: result.insertId,
        keluarga_id,
        posyandu_id: effectivePosyanduId,
        nik,
        nama_lengkap,
        jenis_kelamin: gender,
        tanggal_lahir,
        berat_lahir,
        panjang_lahir,
        foto_profil: fotoProfil,
        status_speech,
        catatan_speech,
        status_motorik,
        catatan_motorik,
        rekomendasi_menu_spesifik,
      },
    });
  } catch (error) {
    next(error);
  }
};

const updateAnak = async (req, res, next) => {
  try {
    const { id } = req.params;
    const {
      keluarga_id,
      posyandu_id,
      nik: rawNik,
      nama_lengkap,
      jenis_kelamin,
      tanggal_lahir,
      berat_lahir,
      panjang_lahir,
      status_speech,
      catatan_speech,
      status_motorik,
      catatan_motorik,
      rekomendasi_menu_spesifik,
    } = req.body;

    const nik = rawNik !== undefined ? (rawNik ? decryptData(rawNik) : null) : undefined;
    const encryptedNik = nik ? encryptData(nik) : nik;

    const [existing] = await pool.execute('SELECT * FROM anak WHERE id = ?', [id]);
    if (existing.length === 0) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Data balita tidak ditemukan.',
      });
    }

    const current = existing[0];
    const currentDecryptedNik = current.nik ? decryptData(current.nik) : current.nik;

    if (nik && nik !== currentDecryptedNik) {
      const [dup] = await pool.execute(
        'SELECT id FROM anak WHERE nik IN (?, ?) AND id != ?',
        [nik, encryptedNik, id]
      );
      if (dup.length > 0) {
        return res.status(409).json({
          sukses: false,
          pesan: 'NIK sudah digunakan oleh balita lain.',
        });
      }
    }

    const gender = jenis_kelamin ? jenis_kelamin.toUpperCase() : current.jenis_kelamin;

    await pool.execute(
      `UPDATE anak
       SET keluarga_id = ?, posyandu_id = ?, nik = ?, nama_lengkap = ?,
           jenis_kelamin = ?, tanggal_lahir = ?, berat_lahir = ?, panjang_lahir = ?,
           status_speech = COALESCE(?, status_speech),
           catatan_speech = COALESCE(?, catatan_speech),
           status_motorik = COALESCE(?, status_motorik),
           catatan_motorik = COALESCE(?, catatan_motorik),
           rekomendasi_menu_spesifik = COALESCE(?, rekomendasi_menu_spesifik),
           synced_to_supabase = 0
       WHERE id = ?`,
      [
        keluarga_id !== undefined ? keluarga_id : current.keluarga_id,
        posyandu_id !== undefined ? posyandu_id : current.posyandu_id,
        encryptedNik !== undefined ? encryptedNik : current.nik,
        nama_lengkap ?? current.nama_lengkap,
        gender,
        tanggal_lahir ?? current.tanggal_lahir,
        berat_lahir !== undefined ? berat_lahir : current.berat_lahir,
        panjang_lahir !== undefined ? panjang_lahir : current.panjang_lahir,
        status_speech || null,
        catatan_speech !== undefined ? catatan_speech : null,
        status_motorik || null,
        catatan_motorik !== undefined ? catatan_motorik : null,
        rekomendasi_menu_spesifik !== undefined ? rekomendasi_menu_spesifik : null,
        id,
      ]
    );

    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.status(200).json({
      sukses: true,
      pesan: 'Data balita berhasil diperbarui.',
    });
  } catch (error) {
    next(error);
  }
};

const uploadFotoProfilBalita = async (req, res, next) => {
  try {
    const { id } = req.params;
    if (!req.file) {
      return res.status(400).json({
        sukses: false,
        pesan: 'Berkas foto_balita tidak ditemukan dalam permintaan unggahan.',
      });
    }

    const fotoUrl = `/public/uploads/foto-balita/${req.file.filename}`;
    await pool.execute(
      'UPDATE anak SET foto_profil = ?, synced_to_supabase = 0 WHERE id = ?',
      [fotoUrl, id]
    );

    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.status(200).json({
      sukses: true,
      pesan: 'Foto profil balita berhasil diunggah.',
      data: {
        anak_id: Number(id),
        foto_profil: fotoUrl,
        nama_file: req.file.filename,
        ukuran_bytes: req.file.size,
      },
    });
  } catch (error) {
    next(error);
  }
};

const deleteAnak = async (req, res, next) => {
  try {
    const { id } = req.params;

    const [existing] = await pool.execute('SELECT id FROM anak WHERE id = ?', [id]);
    if (existing.length === 0) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Data balita tidak ditemukan.',
      });
    }

    await pool.execute('DELETE FROM anak WHERE id = ?', [id]);
    await invalidateAnalyticsCache();

    return res.status(200).json({
      sukses: true,
      pesan: 'Data balita berhasil dihapus.',
    });
  } catch (error) {
    next(error);
  }
};

module.exports = {
  getAllKeluarga,
  getKeluargaById,
  createKeluarga,
  updateKeluarga,
  deleteKeluarga,
  getAllAnak,
  getAnakById,
  createAnak,
  updateAnak,
  uploadFotoProfilBalita,
  deleteAnak,
};
