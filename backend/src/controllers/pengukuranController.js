const pool = require('../config/database');
const { prosesAnalisisGizi } = require('../services/whoEngine');
const { triggerBatchSync } = require('../services/supabaseSyncService');
const { invalidateAnalyticsCache } = require('../middleware/cacheMiddleware');

const createPengukuran = async (req, res, next) => {
  const connection = await pool.getConnection();
  try {
    await connection.beginTransaction();

    const { anak_id, tanggal_ukur, berat_badan, tinggi_badan, lingkar_kepala } = req.body;
    const kader_id = req.user ? req.user.id : null;

    if (!anak_id || !tanggal_ukur || berat_badan === undefined || tinggi_badan === undefined) {
      await connection.rollback();
      return res.status(400).json({
        sukses: false,
        pesan: 'Field anak_id, tanggal_ukur, berat_badan, dan tinggi_badan wajib diisi.',
      });
    }

    const bbFloat = parseFloat(berat_badan);
    const tbFloat = parseFloat(tinggi_badan);
    const lkFloat = lingkar_kepala !== undefined && lingkar_kepala !== null && lingkar_kepala !== ''
      ? parseFloat(lingkar_kepala)
      : null;

    if (isNaN(bbFloat) || bbFloat <= 0 || isNaN(tbFloat) || tbFloat <= 0) {
      await connection.rollback();
      return res.status(400).json({
        sukses: false,
        pesan: 'berat_badan dan tinggi_badan harus berupa angka positif yang valid.',
      });
    }

    const [anakRows] = await connection.execute(
      `SELECT id, nama_lengkap, jenis_kelamin, DATE_FORMAT(tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir
       FROM anak WHERE id = ?`,
      [anak_id]
    );

    if (anakRows.length === 0) {
      await connection.rollback();
      return res.status(404).json({
        sukses: false,
        pesan: `Data anak dengan id ${anak_id} tidak ditemukan.`,
      });
    }

    const anak = anakRows[0];

    const hasilAnalisis = await prosesAnalisisGizi({
      anakId: anak.id,
      tanggalLahir: anak.tanggal_lahir,
      jenisKelamin: anak.jenis_kelamin,
      tanggalUkur: tanggal_ukur,
      beratBadan: bbFloat,
      tinggiBadan: tbFloat,
    });

    const [pengukuranResult] = await connection.execute(
      `INSERT INTO pengukuran_antropometri
         (anak_id, kader_id, tanggal_ukur, berat_badan, tinggi_badan, lingkar_kepala, synced_to_supabase)
       VALUES (?, ?, ?, ?, ?, ?, 0)`,
      [anak_id, kader_id, tanggal_ukur, bbFloat, tbFloat, lkFloat]
    );

    const pengukuranId = pengukuranResult.insertId;

    const [analisisResult] = await connection.execute(
      `INSERT INTO hasil_analisis_gizi
         (pengukuran_id, zscore_bbu, zscore_tbu, zscore_bbtb, status_stunting, status_gizi, indikasi_faltering, synced_to_supabase)
       VALUES (?, ?, ?, ?, ?, ?, ?, 0)`,
      [
        pengukuranId,
        hasilAnalisis.zscore_bbu,
        hasilAnalisis.zscore_tbu,
        hasilAnalisis.zscore_bbtb,
        hasilAnalisis.status_stunting,
        hasilAnalisis.status_gizi,
        hasilAnalisis.indikasi_faltering ? 1 : 0,
      ]
    );

    const peringatanDiniList = [];

    if (
      hasilAnalisis.status_stunting === 'Stunted' ||
      hasilAnalisis.status_stunting === 'Severely Stunted'
    ) {
      const pesanStunting =
        hasilAnalisis.status_stunting === 'Severely Stunted'
          ? `PERINGATAN KRITIS: ${anak.nama_lengkap} terdeteksi Severely Stunted (Z-Score TB/U: ${hasilAnalisis.zscore_tbu}). Segera rujuk ke Puskesmas untuk intervensi gizi intensif.`
          : `PERINGATAN: ${anak.nama_lengkap} terdeteksi Stunted (Z-Score TB/U: ${hasilAnalisis.zscore_tbu}). Berikan konseling MPASI kaya protein hewani dan pantau setiap bulan.`;

      const [warnStunting] = await connection.execute(
        `INSERT INTO peringatan_dini
           (anak_id, tanggal_peringatan, jenis_peringatan, pesan_peringatan, status_tindak_lanjut, synced_to_supabase)
         VALUES (?, ?, ?, ?, 'Belum Ditangani', 0)`,
        [anak_id, tanggal_ukur, `Risiko ${hasilAnalisis.status_stunting}`, pesanStunting]
      );

      peringatanDiniList.push({
        id: warnStunting.insertId,
        jenis_peringatan: `Risiko ${hasilAnalisis.status_stunting}`,
        pesan_peringatan: pesanStunting,
      });
    }

    if (hasilAnalisis.indikasi_faltering) {
      const pesanFaltering = `PERINGATAN DINI (Growth Faltering): Berat badan ${anak.nama_lengkap} (${bbFloat} kg) mengalami stagnasi atau penurunan dibanding penimbangan sebelumnya. Evaluasi pola asuh dan asupan MPASI segera.`;

      const [warnFaltering] = await connection.execute(
        `INSERT INTO peringatan_dini
           (anak_id, tanggal_peringatan, jenis_peringatan, pesan_peringatan, status_tindak_lanjut, synced_to_supabase)
         VALUES (?, ?, 'Growth Faltering (T)', ?, 'Belum Ditangani', 0)`,
        [anak_id, tanggal_ukur, pesanFaltering]
      );

      peringatanDiniList.push({
        id: warnFaltering.insertId,
        jenis_peringatan: 'Growth Faltering (T)',
        pesan_peringatan: pesanFaltering,
      });
    }

    let rekomendasiMpasi = [];
    if (hasilAnalisis.usia_bulan >= 6) {
      let kelompokUsia = '12-24';
      if (hasilAnalisis.usia_bulan >= 6 && hasilAnalisis.usia_bulan <= 8) {
        kelompokUsia = '6-8';
      } else if (hasilAnalisis.usia_bulan >= 9 && hasilAnalisis.usia_bulan <= 11) {
        kelompokUsia = '9-11';
      }

      const [resepRows] = await connection.execute(
        `SELECT id, nama_resep, kelompok_usia_bulan, total_kalori, total_protein, total_zat_besi, total_seng, cara_pembuatan
         FROM resep_mpasi
         WHERE kelompok_usia_bulan = ?
         ORDER BY total_protein DESC`,
        [kelompokUsia]
      );
      rekomendasiMpasi = resepRows;
    }

    await connection.commit();
    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.status(201).json({
      sukses: true,
      pesan: 'Data pengukuran antropometri dan analisis gizi berhasil disimpan.',
      data: {
        pengukuran: {
          id: pengukuranId,
          anak_id: anak.id,
          nama_anak: anak.nama_lengkap,
          kader_id,
          tanggal_ukur,
          usia_bulan: hasilAnalisis.usia_bulan,
          berat_badan: bbFloat,
          tinggi_badan: tbFloat,
          lingkar_kepala: lkFloat,
        },
        analisis_gizi: {
          id: analisisResult.insertId,
          zscore_bbu: hasilAnalisis.zscore_bbu,
          zscore_tbu: hasilAnalisis.zscore_tbu,
          zscore_bbtb: hasilAnalisis.zscore_bbtb,
          status_stunting: hasilAnalisis.status_stunting,
          status_gizi: hasilAnalisis.status_gizi,
          indikasi_faltering: hasilAnalisis.indikasi_faltering,
        },
        peringatan_dini: peringatanDiniList,
        rekomendasi_mpasi: rekomendasiMpasi,
      },
    });
  } catch (error) {
    await connection.rollback();
    next(error);
  } finally {
    connection.release();
  }
};

const getAllPengukuran = async (req, res, next) => {
  try {
    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader' || req.user.nama_peran === 'Kader Posyandu');
    const posyanduId = isKader && req.user.posyandu_id ? req.user.posyandu_id : (req.query.posyandu_id || null);

    let whereSql = '';
    const params = [];
    if (posyanduId) {
      whereSql = 'WHERE a.posyandu_id = ?';
      params.push(posyanduId);
    }

    const [rows] = await pool.execute(
      `SELECT p.id, p.anak_id, a.nama_lengkap AS nama_anak, a.jenis_kelamin, a.posyandu_id,
              DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
              p.kader_id, u.nama_lengkap AS nama_kader,
              DATE_FORMAT(p.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
              p.berat_badan, p.tinggi_badan, p.lingkar_kepala,
              h.zscore_bbu, h.zscore_tbu, h.zscore_bbtb,
              h.status_stunting, h.status_gizi, h.indikasi_faltering
       FROM pengukuran_antropometri p
       JOIN anak a ON p.anak_id = a.id
       LEFT JOIN pengguna u ON p.kader_id = u.id
       LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
       ${whereSql}
       ORDER BY p.tanggal_ukur DESC, p.id DESC`,
      params
    );

    return res.status(200).json({
      sukses: true,
      total: rows.length,
      data: rows,
    });
  } catch (error) {
    next(error);
  }
};

const getRiwayatByAnak = async (req, res, next) => {
  try {
    const anak_id = req.params.anakId || req.params.anak_id;

    const [anakRows] = await pool.execute(
      `SELECT a.id, a.nik, a.nama_lengkap, a.jenis_kelamin, a.posyandu_id,
              DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
              a.berat_lahir, a.panjang_lahir,
              p.nama_posyandu, k.nama_ibu, k.nama_ayah
       FROM anak a
       LEFT JOIN posyandu p ON a.posyandu_id = p.id
       LEFT JOIN keluarga k ON a.keluarga_id = k.id
       WHERE a.id = ?`,
      [anak_id]
    );

    if (anakRows.length === 0) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Data anak tidak ditemukan.',
      });
    }

    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader' || req.user.nama_peran === 'Kader Posyandu');
    if (isKader && req.user.posyandu_id && anakRows[0].posyandu_id && anakRows[0].posyandu_id !== req.user.posyandu_id) {
      return res.status(403).json({
        sukses: false,
        pesan: 'Akses ditolak untuk data balita di luar Posyandu Anda.',
      });
    }

    const [riwayatRows] = await pool.execute(
      `SELECT p.id AS pengukuran_id,
              DATE_FORMAT(p.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
              p.berat_badan, p.tinggi_badan, p.lingkar_kepala,
              u.nama_lengkap AS nama_kader,
              h.id AS analisis_id,
              h.zscore_bbu, h.zscore_tbu, h.zscore_bbtb,
              h.status_stunting, h.status_gizi, h.indikasi_faltering
       FROM pengukuran_antropometri p
       LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
       LEFT JOIN pengguna u ON p.kader_id = u.id
       WHERE p.anak_id = ?
       ORDER BY p.tanggal_ukur ASC, p.id ASC`,
      [anak_id]
    );

    const [peringatanRows] = await pool.execute(
      `SELECT id, DATE_FORMAT(tanggal_peringatan, '%Y-%m-%d') AS tanggal_peringatan,
              jenis_peringatan, pesan_peringatan, status_tindak_lanjut
       FROM peringatan_dini
       WHERE anak_id = ?
       ORDER BY tanggal_peringatan DESC, id DESC`,
      [anak_id]
    );

    return res.status(200).json({
      sukses: true,
      pesan: 'Riwayat pengukuran dan analisis gizi berhasil diambil.',
      data: {
        anak: anakRows[0],
        total_kunjungan: riwayatRows.length,
        riwayat_pengukuran: riwayatRows,
        peringatan_dini: peringatanRows,
      },
    });
  } catch (error) {
    next(error);
  }
};

const getPengukuranById = async (req, res, next) => {
  try {
    const { id } = req.params;

    const [rows] = await pool.execute(
      `SELECT p.id, p.anak_id, a.nama_lengkap AS nama_anak, a.jenis_kelamin,
              DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
              p.kader_id, u.nama_lengkap AS nama_kader,
              DATE_FORMAT(p.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
              p.berat_badan, p.tinggi_badan, p.lingkar_kepala,
              h.zscore_bbu, h.zscore_tbu, h.zscore_bbtb,
              h.status_stunting, h.status_gizi, h.indikasi_faltering
       FROM pengukuran_antropometri p
       JOIN anak a ON p.anak_id = a.id
       LEFT JOIN pengguna u ON p.kader_id = u.id
       LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
       WHERE p.id = ?`,
      [id]
    );

    if (rows.length === 0) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Data pengukuran tidak ditemukan.',
      });
    }

    return res.status(200).json({
      sukses: true,
      data: rows[0],
    });
  } catch (error) {
    next(error);
  }
};

const updatePengukuran = async (req, res, next) => {
  const connection = await pool.getConnection();
  try {
    await connection.beginTransaction();

    const { id } = req.params;
    const { tanggal_ukur, berat_badan, tinggi_badan, lingkar_kepala } = req.body;

    const [existingRows] = await connection.execute(
      `SELECT p.id, p.anak_id,
              DATE_FORMAT(p.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
              p.berat_badan, p.tinggi_badan, p.lingkar_kepala,
              a.jenis_kelamin,
              DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir
       FROM pengukuran_antropometri p
       JOIN anak a ON p.anak_id = a.id
       WHERE p.id = ?`,
      [id]
    );

    if (existingRows.length === 0) {
      await connection.rollback();
      return res.status(404).json({
        sukses: false,
        pesan: 'Data pengukuran tidak ditemukan.',
      });
    }

    const current = existingRows[0];
    const newTanggal = tanggal_ukur || current.tanggal_ukur;
    const newBB = berat_badan !== undefined ? parseFloat(berat_badan) : parseFloat(current.berat_badan);
    const newTB = tinggi_badan !== undefined ? parseFloat(tinggi_badan) : parseFloat(current.tinggi_badan);
    const newLK = lingkar_kepala !== undefined ? parseFloat(lingkar_kepala) : current.lingkar_kepala;

    await connection.execute(
      `UPDATE pengukuran_antropometri
       SET tanggal_ukur = ?, berat_badan = ?, tinggi_badan = ?, lingkar_kepala = ?, synced_to_supabase = 0
       WHERE id = ?`,
      [newTanggal, newBB, newTB, newLK, id]
    );

    const hasilAnalisis = await prosesAnalisisGizi({
      anakId: current.anak_id,
      tanggalLahir: current.tanggal_lahir,
      jenisKelamin: current.jenis_kelamin,
      tanggalUkur: newTanggal,
      beratBadan: newBB,
      tinggiBadan: newTB,
    });

    await connection.execute(
      `UPDATE hasil_analisis_gizi
       SET zscore_bbu = ?, zscore_tbu = ?, zscore_bbtb = ?,
           status_stunting = ?, status_gizi = ?, indikasi_faltering = ?, synced_to_supabase = 0
       WHERE pengukuran_id = ?`,
      [
        hasilAnalisis.zscore_bbu,
        hasilAnalisis.zscore_tbu,
        hasilAnalisis.zscore_bbtb,
        hasilAnalisis.status_stunting,
        hasilAnalisis.status_gizi,
        hasilAnalisis.indikasi_faltering ? 1 : 0,
        id,
      ]
    );

    await connection.commit();
    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.status(200).json({
      sukses: true,
      pesan: 'Data pengukuran dan hasil analisis gizi berhasil diperbarui.',
      data: {
        pengukuran_id: Number(id),
        tanggal_ukur: newTanggal,
        berat_badan: newBB,
        tinggi_badan: newTB,
        lingkar_kepala: newLK,
        analisis_gizi: hasilAnalisis,
      },
    });
  } catch (error) {
    await connection.rollback();
    next(error);
  } finally {
    connection.release();
  }
};

const deletePengukuran = async (req, res, next) => {
  try {
    const { id } = req.params;

    const [existing] = await pool.execute('SELECT id FROM pengukuran_antropometri WHERE id = ?', [id]);
    if (existing.length === 0) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Data pengukuran tidak ditemukan.',
      });
    }

    await pool.execute('DELETE FROM pengukuran_antropometri WHERE id = ?', [id]);
    await invalidateAnalyticsCache();

    return res.status(200).json({
      sukses: true,
      pesan: 'Data pengukuran beserta hasil analisis gizi terkait berhasil dihapus.',
    });
  } catch (error) {
    next(error);
  }
};

const simulasiZScore = async (req, res, next) => {
  try {
    const { tanggal_lahir, jenis_kelamin, tanggal_ukur, berat_badan, tinggi_badan } = req.body;

    if (!tanggal_lahir || !jenis_kelamin || !berat_badan || !tinggi_badan) {
      return res.status(400).json({
        sukses: false,
        pesan: 'Field tanggal_lahir, jenis_kelamin, berat_badan, dan tinggi_badan wajib diisi.',
      });
    }

    const tglUkur = tanggal_ukur || new Date().toISOString().split('T')[0];

    const hasil = await prosesAnalisisGizi({
      anakId: 0,
      tanggalLahir: tanggal_lahir,
      jenisKelamin: jenis_kelamin,
      tanggalUkur: tglUkur,
      beratBadan: parseFloat(berat_badan),
      tinggiBadan: parseFloat(tinggi_badan),
    });

    return res.status(200).json({
      sukses: true,
      pesan: 'Simulasi perhitungan Z-Score WHO berhasil.',
      data: hasil,
    });
  } catch (error) {
    next(error);
  }
};

const getPeringatanDini = async (req, res, next) => {
  try {
    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader' || req.user.nama_peran === 'Kader Posyandu');
    const posyanduId = isKader && req.user.posyandu_id ? req.user.posyandu_id : (req.query.posyandu_id || null);

    let whereSql = '';
    const params = [];
    if (posyanduId) {
      whereSql = 'WHERE a.posyandu_id = ?';
      params.push(posyanduId);
    }

    const [rows] = await pool.execute(
      `SELECT pd.id, pd.anak_id, a.nama_lengkap AS nama_anak, a.posyandu_id, pos.nama_posyandu,
              DATE_FORMAT(pd.tanggal_peringatan, '%Y-%m-%d') AS tanggal_peringatan,
              pd.jenis_peringatan, pd.pesan_peringatan, pd.status_tindak_lanjut
       FROM peringatan_dini pd
       JOIN anak a ON pd.anak_id = a.id
       LEFT JOIN posyandu pos ON a.posyandu_id = pos.id
       ${whereSql}
       ORDER BY pd.tanggal_peringatan DESC, pd.id DESC`,
      params
    );

    return res.status(200).json({
      sukses: true,
      total: rows.length,
      data: rows,
    });
  } catch (error) {
    next(error);
  }
};

const updateTindakLanjut = async (req, res, next) => {
  try {
    const { id } = req.params;
    const { status_tindak_lanjut } = req.body;
    const validStatus = ['Belum Ditangani', 'Dalam Pantauan', 'Selesai'];

    if (!validStatus.includes(status_tindak_lanjut)) {
      return res.status(400).json({
        sukses: false,
        pesan: `Status tindak lanjut harus salah satu dari: ${validStatus.join(', ')}`,
      });
    }

    const [resUpdate] = await pool.execute(
      `UPDATE peringatan_dini SET status_tindak_lanjut = ?, synced_to_supabase = 0 WHERE id = ?`,
      [status_tindak_lanjut, id]
    );

    if (resUpdate.affectedRows === 0) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Data peringatan dini tidak ditemukan.',
      });
    }

    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.status(200).json({
      sukses: true,
      pesan: 'Status tindak lanjut peringatan dini berhasil diperbarui.',
    });
  } catch (error) {
    next(error);
  }
};

module.exports = {
  createPengukuran,
  getAllPengukuran,
  getRiwayatByAnak,
  getRiwayatPengukuran: getRiwayatByAnak,
  getPengukuranById,
  updatePengukuran,
  deletePengukuran,
  simulasiZScore,
  getPeringatanDini,
  updateTindakLanjut,
};
