const pool = require('../config/database');
const { prosesAnalisisGizi } = require('../services/whoEngine');
const { triggerBatchSync } = require('../services/supabaseSyncService');
const { invalidateAnalyticsCache } = require('../middleware/cacheMiddleware');
const { encryptData, decryptData } = require('../middleware/crypto');
const { mapDevelopmentalStatusToScore, upsertEvaluasiKlinis } = require('../config/migrateSchema');
const {
  registerSyncBatchProcessor,
  enqueueBatchSyncJob,
  recordCompletedSyncJob,
  getJobStatus,
  getQueueTelemetry,
} = require('../services/queueService');

async function executeBatchSyncTransaction({ kode_perangkat = 'ANDROID-DEFAULT-01', items = [], penggunaId = null, posyanduId = 1 }) {
  const connection = await pool.getConnection();
  try {
    await connection.beginTransaction();

    let perangkatId = null;
    const [devRows] = await connection.execute(
      'SELECT id FROM perangkat_kader WHERE kode_perangkat = ? LIMIT 1',
      [kode_perangkat]
    );

    if (devRows.length > 0) {
      perangkatId = devRows[0].id;
      await connection.execute(
        'UPDATE perangkat_kader SET terakhir_sinkronisasi = NOW(), pengguna_id = COALESCE(?, pengguna_id), synced_to_supabase = 0 WHERE id = ?',
        [penggunaId, perangkatId]
      );
    } else {
      const [insDev] = await connection.execute(
        'INSERT INTO perangkat_kader (pengguna_id, kode_perangkat, terakhir_sinkronisasi, synced_to_supabase) VALUES (?, ?, NOW(), 0)',
        [penggunaId, kode_perangkat]
      );
      perangkatId = insDev.insertId;
    }

    const hasilSinkronisasi = [];
    const localToServerAnakMap = {};
    const localToServerKeluargaMap = {};

    for (const item of items) {
      const localQueueId = item.local_queue_id ?? item.id ?? null;
      const namaTabel = (item.nama_tabel || '').toLowerCase();
      const idReferensi = item.id_referensi || 0;
      const aksi = (item.aksi || 'INSERT').toUpperCase();
      const rawPayload = item.data_json !== undefined ? item.data_json : item.data;
      const data = typeof rawPayload === 'string' ? JSON.parse(rawPayload) : (rawPayload || {});

      try {
        let serverRecordId = null;

        if (namaTabel === 'keluarga') {
          const decryptedNoKk = data.no_kk ? decryptData(data.no_kk) : `KK-${Date.now()}`;
          const encryptedNoKk = encryptData(decryptedNoKk);
          const [existingKel] = await connection.execute(
            'SELECT id FROM keluarga WHERE no_kk IN (?, ?) LIMIT 1',
            [decryptedNoKk, encryptedNoKk]
          );

          if (existingKel.length > 0) {
            serverRecordId = existingKel[0].id;
            await connection.execute(
              `UPDATE keluarga
               SET nama_ayah = COALESCE(?, nama_ayah),
                   nama_ibu = COALESCE(?, nama_ibu),
                   no_telepon = COALESCE(?, no_telepon),
                   alamat_domisili = COALESCE(?, alamat_domisili),
                   synced_to_supabase = 0
               WHERE id = ?`,
              [data.nama_ayah || null, data.nama_ibu || null, data.no_telepon || null, data.alamat_domisili || null, serverRecordId]
            );
          } else {
            const [insKel] = await connection.execute(
              `INSERT INTO keluarga (no_kk, nama_ayah, nama_ibu, no_telepon, alamat_domisili, wilayah_id, synced_to_supabase)
               VALUES (?, ?, ?, ?, ?, ?, 0)`,
              [
                encryptedNoKk,
                data.nama_ayah || null,
                data.nama_ibu || 'Ibu Balita',
                data.no_telepon || null,
                data.alamat_domisili || null,
                data.wilayah_id || 1,
              ]
            );
            serverRecordId = insKel.insertId;
          }

          if (idReferensi) {
            localToServerKeluargaMap[idReferensi] = serverRecordId;
          }
        } else if (namaTabel === 'anak') {
          const decryptedNik = data.nik ? decryptData(data.nik) : null;
          const encryptedNik = decryptedNik ? encryptData(decryptedNik) : null;
          const decryptedNoKk = data.no_kk ? decryptData(data.no_kk) : null;
          const encryptedNoKk = decryptedNoKk ? encryptData(decryptedNoKk) : null;

          let resolvedKeluargaId = data.keluarga_id
            ? (localToServerKeluargaMap[data.keluarga_id] || data.keluarga_id)
            : null;

          if (!resolvedKeluargaId && decryptedNoKk) {
            const [kelByKk] = await connection.execute(
              'SELECT id FROM keluarga WHERE no_kk IN (?, ?) LIMIT 1',
              [decryptedNoKk, encryptedNoKk]
            );
            if (kelByKk.length > 0) {
              resolvedKeluargaId = kelByKk[0].id;
            } else if (data.nama_ibu) {
              const [insKel] = await connection.execute(
                `INSERT INTO keluarga (no_kk, nama_ayah, nama_ibu, no_telepon, alamat_domisili, wilayah_id, synced_to_supabase)
                 VALUES (?, ?, ?, ?, ?, 1, 0)`,
                [encryptedNoKk, data.nama_ayah || null, data.nama_ibu, data.no_telepon || null, data.alamat_domisili || null]
              );
              resolvedKeluargaId = insKel.insertId;
            }
          }

          let existingSync = [];
          if (data.server_id || data.anak_id) {
            const targetId = data.server_id || data.anak_id;
            const [byServerId] = await connection.execute('SELECT id FROM anak WHERE id = ? LIMIT 1', [targetId]);
            existingSync = byServerId;
          }
          if (existingSync.length === 0 && decryptedNik) {
            const [byNik] = await connection.execute(
              'SELECT id FROM anak WHERE nik IN (?, ?) LIMIT 1',
              [decryptedNik, encryptedNik]
            );
            existingSync = byNik;
          }
          if (existingSync.length === 0 && data.nama_lengkap && data.tanggal_lahir) {
            const [byNamaTgl] = await connection.execute(
              'SELECT id FROM anak WHERE nama_lengkap = ? AND tanggal_lahir = ? LIMIT 1',
              [data.nama_lengkap, data.tanggal_lahir]
            );
            existingSync = byNamaTgl;
          }

          if (existingSync.length > 0) {
            serverRecordId = existingSync[0].id;
            if (aksi === 'UPDATE') {
              await connection.execute(
                `UPDATE anak
                 SET status_speech = COALESCE(?, status_speech),
                     catatan_speech = COALESCE(?, catatan_speech),
                     status_motorik = COALESCE(?, status_motorik),
                     catatan_motorik = COALESCE(?, catatan_motorik),
                     rekomendasi_menu_spesifik = COALESCE(?, rekomendasi_menu_spesifik),
                     synced_to_supabase = 0
                 WHERE id = ?`,
                [
                  data.status_speech || null,
                  data.catatan_speech || null,
                  data.status_motorik || null,
                  data.catatan_motorik || null,
                  data.rekomendasi_menu_spesifik || null,
                  serverRecordId,
                ]
              );
            }
          } else {
            const [insAnak] = await connection.execute(
              `INSERT INTO anak
                 (keluarga_id, posyandu_id, nik, nama_lengkap, jenis_kelamin, tanggal_lahir, berat_lahir, panjang_lahir,
                  status_speech, catatan_speech, status_motorik, catatan_motorik, rekomendasi_menu_spesifik, synced_to_supabase)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)`,
              [
                resolvedKeluargaId,
                data.posyandu_id || posyanduId || 1,
                encryptedNik,
                data.nama_lengkap,
                (data.jenis_kelamin || 'L').toUpperCase(),
                data.tanggal_lahir,
                data.berat_lahir || null,
                data.panjang_lahir || null,
                data.status_speech || 'Sesuai Usia',
                data.catatan_speech || null,
                data.status_motorik || 'Normal / Aktif',
                data.catatan_motorik || null,
                data.rekomendasi_menu_spesifik || null,
              ]
            );
            serverRecordId = insAnak.insertId;
          }

          if (idReferensi) {
            localToServerAnakMap[idReferensi] = serverRecordId;
          }
        } else if (namaTabel === 'pengukuran_antropometri') {
          const targetAnakId = localToServerAnakMap[data.anak_id] || data.server_anak_id || data.anak_id;

          const [anakRows] = await connection.execute(
            `SELECT id, nama_lengkap, jenis_kelamin, DATE_FORMAT(tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir
             FROM anak WHERE id = ? LIMIT 1`,
            [targetAnakId]
          );

          if (anakRows.length === 0) {
            throw new Error(`Referensi anak_id (${targetAnakId}) tidak ditemukan di server.`);
          }

          const anak = anakRows[0];

          const [dupMeasure] = await connection.execute(
            `SELECT id FROM pengukuran_antropometri
             WHERE anak_id = ? AND tanggal_ukur = ?
             LIMIT 1`,
            [anak.id, data.tanggal_ukur]
          );

          if (dupMeasure.length > 0) {
            serverRecordId = dupMeasure[0].id;
            await connection.execute(
              `UPDATE pengukuran_antropometri
               SET berat_badan = ?, tinggi_badan = ?, lingkar_kepala = ?, kader_id = COALESCE(?, kader_id), synced_to_supabase = 0
               WHERE id = ?`,
              [
                parseFloat(data.berat_badan),
                parseFloat(data.tinggi_badan),
                data.lingkar_kepala ? parseFloat(data.lingkar_kepala) : null,
                penggunaId || data.kader_id || null,
                serverRecordId,
              ]
            );
          } else {
            const [insMeasure] = await connection.execute(
              `INSERT INTO pengukuran_antropometri
                 (anak_id, kader_id, tanggal_ukur, berat_badan, tinggi_badan, lingkar_kepala, synced_to_supabase)
               VALUES (?, ?, ?, ?, ?, ?, 0)`,
              [
                anak.id,
                penggunaId || data.kader_id || null,
                data.tanggal_ukur,
                parseFloat(data.berat_badan),
                parseFloat(data.tinggi_badan),
                data.lingkar_kepala ? parseFloat(data.lingkar_kepala) : null,
              ]
            );
            serverRecordId = insMeasure.insertId;
          }

          const hasilAnalisis = await prosesAnalisisGizi({
            anakId: anak.id,
            tanggalLahir: anak.tanggal_lahir,
            jenisKelamin: anak.jenis_kelamin,
            tanggalUkur: data.tanggal_ukur,
            beratBadan: parseFloat(data.berat_badan),
            tinggiBadan: parseFloat(data.tinggi_badan),
          });

          const [existingAnalisis] = await connection.execute(
            'SELECT id FROM hasil_analisis_gizi WHERE pengukuran_id = ? LIMIT 1',
            [serverRecordId]
          );

          if (existingAnalisis.length > 0) {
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
                serverRecordId,
              ]
            );
          } else {
            await connection.execute(
              `INSERT INTO hasil_analisis_gizi
                 (pengukuran_id, zscore_bbu, zscore_tbu, zscore_bbtb, status_stunting, status_gizi, indikasi_faltering, synced_to_supabase)
               VALUES (?, ?, ?, ?, ?, ?, ?, 0)`,
              [
                serverRecordId,
                hasilAnalisis.zscore_bbu,
                hasilAnalisis.zscore_tbu,
                hasilAnalisis.zscore_bbtb,
                hasilAnalisis.status_stunting,
                hasilAnalisis.status_gizi,
                hasilAnalisis.indikasi_faltering ? 1 : 0,
              ]
            );
          }
        } else if (namaTabel === 'rekam_tindakan_bayi') {
          const targetAnakId = localToServerAnakMap[data.anak_id] || data.server_anak_id || data.anak_id;
          const tglTindakan = data.tanggal_tindakan || new Date().toISOString().split('T')[0];
          const decryptedCatatan = data.catatan_tindak_lanjut ? decryptData(data.catatan_tindak_lanjut) : null;
          const encryptedCatatan = decryptedCatatan ? encryptData(decryptedCatatan) : null;

          const [dupTindakan] = await connection.execute(
            `SELECT id FROM rekam_tindakan_bayi
             WHERE anak_id = ? AND jenis_tindakan = ? AND tanggal_tindakan = ?
             LIMIT 1`,
            [targetAnakId, data.jenis_tindakan || 'Tindakan Posyandu', tglTindakan]
          );

          if (dupTindakan.length > 0) {
            serverRecordId = dupTindakan[0].id;
          } else {
            const [insTindakan] = await connection.execute(
              `INSERT INTO rekam_tindakan_bayi
                 (anak_id, jenis_tindakan, tanggal_tindakan, petugas_pelaksana, catatan_tindak_lanjut, synced_to_supabase)
               VALUES (?, ?, ?, ?, ?, 0)`,
              [
                targetAnakId,
                data.jenis_tindakan || 'Tindakan Posyandu',
                tglTindakan,
                data.petugas_pelaksana || 'Kader Posyandu',
                encryptedCatatan,
              ]
            );
            serverRecordId = insTindakan.insertId;
          }
        } else if (namaTabel === 'rekomendasi_diberikan') {
          const targetAnakId = localToServerAnakMap[data.anak_id] || data.server_anak_id || data.anak_id;
          const tglRekom = data.tanggal_rekomendasi || new Date().toISOString().split('T')[0];
          const [insRek] = await connection.execute(
            `INSERT INTO rekomendasi_diberikan (anak_id, resep_id, tanggal_rekomendasi, catatan_kader, synced_to_supabase)
             VALUES (?, ?, ?, ?, 0)`,
            [targetAnakId, data.resep_id || null, tglRekom, data.catatan || data.catatan_kader || null]
          );
          serverRecordId = insRek.insertId;
        } else if (namaTabel === 'evaluasi_klinis') {
          const rawAnakRef = data.balita_id || data.anak_id;
          const targetAnakId = localToServerAnakMap[rawAnakRef] || data.server_anak_id || rawAnakRef;
          const [anakRows] = await connection.execute(
            'SELECT id FROM anak WHERE id = ? LIMIT 1',
            [targetAnakId]
          );
          if (anakRows.length === 0) {
            throw new Error(`Referensi anak_id (${targetAnakId}) tidak ditemukan di server.`);
          }

          const savedEval = await upsertEvaluasiKlinis(connection, {
            anakId: anakRows[0].id,
            tanggalEvaluasi: data.tanggal_evaluasi || data.tanggal,
            statusSpeech: data.status_speech || 'Sesuai Usia',
            skorSpeech: data.skor_speech ?? mapDevelopmentalStatusToScore(data.status_speech),
            catatanSpeech: data.catatan_speech ?? null,
            statusMotorik: data.status_motorik || 'Normal / Aktif',
            skorMotorik: data.skor_motorik ?? mapDevelopmentalStatusToScore(data.status_motorik),
            catatanMotorik: data.catatan_motorik ?? null,
            petugasPelaksana: data.petugas_pelaksana || 'Kader Posyandu',
          });
          serverRecordId = savedEval.id;

          await connection.execute(
            `UPDATE anak
             SET status_speech = COALESCE(?, status_speech),
                 catatan_speech = COALESCE(?, catatan_speech),
                 status_motorik = COALESCE(?, status_motorik),
                 catatan_motorik = COALESCE(?, catatan_motorik),
                 synced_to_supabase = 0
             WHERE id = ?`,
            [
              data.status_speech || null,
              data.catatan_speech !== undefined ? data.catatan_speech : null,
              data.status_motorik || null,
              data.catatan_motorik !== undefined ? data.catatan_motorik : null,
              anakRows[0].id,
            ]
          );
        } else {
          throw new Error(`Tabel '${namaTabel}' belum didukung pada sinkronisasi ini.`);
        }

        await connection.execute(
          `INSERT INTO antrean_sinkronisasi
             (perangkat_id, nama_tabel, id_referensi, aksi, data_json, status_sync, waktu_buat, waktu_sync, synced_to_supabase)
           VALUES (?, ?, ?, ?, ?, 'Berhasil', NOW(), NOW(), 0)`,
          [perangkatId, namaTabel, serverRecordId || idReferensi, aksi, JSON.stringify(data)]
        );

        hasilSinkronisasi.push({
          local_queue_id: localQueueId,
          nama_tabel: namaTabel,
          local_id: idReferensi,
          server_id: serverRecordId,
          status_sync: 'Berhasil',
        });
      } catch (itemErr) {
        await connection.execute(
          `INSERT INTO antrean_sinkronisasi
             (perangkat_id, nama_tabel, id_referensi, aksi, data_json, status_sync, waktu_buat, waktu_sync, synced_to_supabase)
           VALUES (?, ?, ?, ?, ?, 'Gagal', NOW(), NOW(), 0)`,
          [perangkatId, namaTabel || 'unknown', idReferensi, aksi, JSON.stringify({ data, error: itemErr.message })]
        );

        hasilSinkronisasi.push({
          local_queue_id: localQueueId,
          nama_tabel: namaTabel,
          local_id: idReferensi,
          server_id: null,
          status_sync: 'Gagal',
          pesan_error: itemErr.message,
        });
      }
    }

    await connection.commit();
    await invalidateAnalyticsCache();
    triggerBatchSync();

    const berhasilCount = hasilSinkronisasi.filter((h) => h.status_sync === 'Berhasil').length;
    const gagalCount = hasilSinkronisasi.length - berhasilCount;

    return {
      perangkatId,
      kode_perangkat,
      berhasilCount,
      gagalCount,
      hasilSinkronisasi,
    };
  } catch (error) {
    await connection.rollback();
    throw error;
  } finally {
    connection.release();
  }
}

registerSyncBatchProcessor(executeBatchSyncTransaction);

const pushSync = async (req, res, next) => {
  try {
    const { kode_perangkat = 'ANDROID-DEFAULT-01', items = [], async_queue = false } = req.body;
    const penggunaId = req.user ? req.user.id : null;
    const posyanduId = req.user && req.user.posyandu_id ? req.user.posyandu_id : 1;

    if (!Array.isArray(items) || items.length === 0) {
      return res.status(400).json({
        sukses: false,
        pesan: 'Array items sinkronisasi tidak boleh kosong.',
      });
    }

    if (async_queue || req.query.async === '1') {
      const queuedJob = await enqueueBatchSyncJob({
        kode_perangkat,
        items,
        penggunaId,
        posyanduId,
      });
      return res.status(202).json({
        sukses: true,
        pesan: 'Batch sinkronisasi telah dimasukkan ke dalam antrean Bull Queue.',
        data: queuedJob,
      });
    }

    const result = await executeBatchSyncTransaction({
      kode_perangkat,
      items,
      penggunaId,
      posyanduId,
    });

    const jobRecord = recordCompletedSyncJob({
      kode_perangkat,
      jumlah_item: items.length,
      berhasil: result.berhasilCount,
      gagal: result.gagalCount,
    });

    return res.status(200).json({
      sukses: true,
      pesan: `Sinkronisasi push selesai: ${result.berhasilCount} berhasil, ${result.gagalCount} gagal.`,
      data: {
        perangkat_id: result.perangkatId,
        kode_perangkat: result.kode_perangkat,
        waktu_server: new Date().toISOString(),
        queue_job: {
          job_id: jobRecord.job_id,
          engine: jobRecord.engine,
          status: jobRecord.status,
        },
        hasil: result.hasilSinkronisasi,
      },
    });
  } catch (error) {
    next(error);
  }
};

const pullSync = async (req, res, next) => {
  try {
    const { posyandu_id = '' } = req.query;

    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    const effectivePosyanduId = isKader && req.user.posyandu_id ? req.user.posyandu_id : posyandu_id;

    let anakWhere = 'WHERE 1=1';
    const anakParams = [];

    if (effectivePosyanduId) {
      anakWhere += ' AND a.posyandu_id = ?';
      anakParams.push(effectivePosyanduId);
    }

    const [anakRows] = await pool.execute(
      `SELECT a.id, a.keluarga_id, a.posyandu_id, a.nik, a.nama_lengkap, a.jenis_kelamin,
              DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
              a.berat_lahir, a.panjang_lahir, a.foto_profil,
              a.status_speech, a.catatan_speech, a.status_motorik, a.catatan_motorik,
              a.rekomendasi_menu_spesifik,
              k.no_kk, k.nama_ibu, k.nama_ayah, k.no_telepon, k.alamat_domisili
       FROM anak a
       LEFT JOIN keluarga k ON a.keluarga_id = k.id
       ${anakWhere}
       ORDER BY a.id ASC`,
      anakParams
    );

    const [pengukuranRows] = await pool.execute(
      `SELECT p.id, p.anak_id, p.kader_id,
              DATE_FORMAT(p.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
              p.berat_badan, p.tinggi_badan, p.lingkar_kepala,
              h.zscore_bbu, h.zscore_tbu, h.zscore_bbtb,
              h.status_stunting, h.status_gizi, h.indikasi_faltering
       FROM pengukuran_antropometri p
       JOIN anak a ON p.anak_id = a.id
       LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
       ${effectivePosyanduId ? 'WHERE a.posyandu_id = ?' : ''}
       ORDER BY p.tanggal_ukur DESC, p.id DESC`,
      effectivePosyanduId ? [effectivePosyanduId] : []
    );

    const [standarWhoRows] = await pool.execute(
      `SELECT id, indikator, jenis_kelamin, bulan_usia, l_value, m_value, s_value
       FROM standar_who_zscore
       ORDER BY indikator ASC, jenis_kelamin ASC, bulan_usia ASC`
    );

    const [resepRows] = await pool.execute(
      `SELECT id, nama_resep, kelompok_usia_bulan, total_kalori, total_protein,
              total_zat_besi, total_seng, cara_pembuatan, estimasi_biaya
       FROM resep_mpasi
       ORDER BY id ASC`
    );

    const [tindakanRows] = await pool.execute(
      `SELECT t.id, t.anak_id, t.jenis_tindakan,
              DATE_FORMAT(t.tanggal_tindakan, '%Y-%m-%d') AS tanggal_tindakan,
              t.petugas_pelaksana, t.catatan_tindak_lanjut
       FROM rekam_tindakan_bayi t
       JOIN anak a ON t.anak_id = a.id
       ${effectivePosyanduId ? 'WHERE a.posyandu_id = ?' : ''}
       ORDER BY t.tanggal_tindakan DESC, t.id DESC`,
      effectivePosyanduId ? [effectivePosyanduId] : []
    );

    const [evaluasiRows] = await pool.execute(
      `SELECT ek.id, ek.anak_id,
              DATE_FORMAT(ek.tanggal_evaluasi, '%Y-%m-%d') AS tanggal_evaluasi,
              ek.status_speech, ek.skor_speech, ek.catatan_speech,
              ek.status_motorik, ek.skor_motorik, ek.catatan_motorik,
              ek.petugas_pelaksana
       FROM evaluasi_klinis ek
       JOIN anak a ON ek.anak_id = a.id
       ${effectivePosyanduId ? 'WHERE a.posyandu_id = ?' : ''}
       ORDER BY ek.tanggal_evaluasi ASC, ek.id ASC`,
      effectivePosyanduId ? [effectivePosyanduId] : []
    );

    const decryptedAnak = anakRows.map((a) => ({
      ...a,
      nik: a.nik ? decryptData(a.nik) : a.nik,
      no_kk: a.no_kk ? decryptData(a.no_kk) : a.no_kk,
    }));

    const decryptedTindakan = tindakanRows.map((t) => ({
      ...t,
      catatan_tindak_lanjut: t.catatan_tindak_lanjut ? decryptData(t.catatan_tindak_lanjut) : t.catatan_tindak_lanjut,
    }));

    return res.status(200).json({
      sukses: true,
      pesan: 'Data master dan riwayat pengukuran berhasil ditarik untuk mode offline.',
      data: {
        server_timestamp: new Date().toISOString(),
        anak: decryptedAnak,
        pengukuran: pengukuranRows,
        tindakan: decryptedTindakan,
        evaluasi_klinis: evaluasiRows,
        standar_who: standarWhoRows,
        resep_mpasi: resepRows,
      },
    });
  } catch (error) {
    next(error);
  }
};

const getSyncQueueStatus = async (_req, res, next) => {
  try {
    const telemetry = await getQueueTelemetry();
    return res.status(200).json({
      sukses: true,
      data: telemetry,
    });
  } catch (error) {
    next(error);
  }
};

const getSyncJobDetail = async (req, res, next) => {
  try {
    const job = await getJobStatus(req.params.jobId);
    if (!job) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Job sinkronisasi tidak ditemukan.',
      });
    }
    return res.status(200).json({
      sukses: true,
      data: job,
    });
  } catch (error) {
    next(error);
  }
};

module.exports = {
  pushSync,
  pullSync,
  getSyncQueueStatus,
  getSyncJobDetail,
};
