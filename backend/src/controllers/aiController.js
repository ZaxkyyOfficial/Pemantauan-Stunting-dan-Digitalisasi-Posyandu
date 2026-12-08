const pool = require('../config/database');
const { generateStuntingRecommendation } = require('../services/groqAiService');

const konsultasiStunting = async (req, res, next) => {
  try {
    const body = req.body || {};

    let namaBalita = body.nama_balita || body.nama_anak || body.nama || 'Balita';
    let usiaBulan = body.usia_bulan !== undefined ? Number(body.usia_bulan) : 12;
    let jenisKelamin = body.jenis_kelamin || 'L';
    let bbVal = body.bb !== undefined ? body.bb : body.berat_badan;
    let tbVal = body.tb !== undefined ? body.tb : body.tinggi_badan;
    let zBbu = body.zscore_bbu ?? body.z_bbu ?? 0;
    let zTbu = body.zscore_tbu ?? body.z_tbu ?? 0;
    let zBbtb = body.zscore_bbtb ?? body.z_bbtb ?? 0;
    let statusStunting = body.status_stunting || 'Normal';
    let statusGizi = body.status_gizi || 'Gizi Baik';
    let indikasiFaltering = Boolean(body.indikasi_faltering);
    let statusSpeech = body.status_speech || 'Sesuai Usia';
    let catatanSpeech = body.catatan_speech || '-';
    let statusMotorik = body.status_motorik || 'Normal / Aktif';
    let catatanMotorik = body.catatan_motorik || '-';
    let riwayatTindakan = body.riwayat_tindakan || '-';
    let riwayatEvaluasi = [];

    if (body.anak_id) {
      const targetAnakId = Number(body.anak_id);
      if (bbVal === undefined || tbVal === undefined) {
        const [rows] = await pool.execute(
          `SELECT a.nama_lengkap, a.jenis_kelamin, a.tanggal_lahir,
                  a.status_speech, a.catatan_speech, a.status_motorik, a.catatan_motorik,
                  p.berat_badan, p.tinggi_badan, p.tanggal_ukur,
                  h.zscore_bbu, h.zscore_tbu, h.zscore_bbtb,
                  h.status_stunting, h.status_gizi, h.indikasi_faltering
           FROM anak a
           LEFT JOIN pengukuran_antropometri p ON p.id = (
             SELECT p2.id FROM pengukuran_antropometri p2 WHERE p2.anak_id = a.id ORDER BY p2.tanggal_ukur DESC, p2.id DESC LIMIT 1
           )
           LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
           WHERE a.id = ? LIMIT 1`,
          [targetAnakId]
        );
        if (rows.length > 0) {
          const r = rows[0];
          namaBalita = r.nama_lengkap;
          jenisKelamin = r.jenis_kelamin;
          bbVal = r.berat_badan || 8.5;
          tbVal = r.tinggi_badan || 72.0;
          zBbu = r.zscore_bbu || 0;
          zTbu = r.zscore_tbu || 0;
          zBbtb = r.zscore_bbtb || 0;
          statusStunting = r.status_stunting || 'Normal';
          statusGizi = r.status_gizi || 'Gizi Baik';
          indikasiFaltering = Boolean(r.indikasi_faltering);
          statusSpeech = r.status_speech || statusSpeech;
          catatanSpeech = r.catatan_speech || catatanSpeech;
          statusMotorik = r.status_motorik || statusMotorik;
          catatanMotorik = r.catatan_motorik || catatanMotorik;
          const tglLahir = new Date(r.tanggal_lahir);
          const tglRef = r.tanggal_ukur ? new Date(r.tanggal_ukur) : new Date();
          usiaBulan = Math.max(0, Math.floor((tglRef.getTime() - tglLahir.getTime()) / (1000 * 60 * 60 * 24 * 30.4375)));
        }
      }

      try {
        const [evalRows] = await pool.execute(
          `SELECT DATE_FORMAT(tanggal_evaluasi, '%Y-%m-%d') AS tanggal_evaluasi,
                  status_speech, skor_speech, status_motorik, skor_motorik
           FROM evaluasi_klinis
           WHERE anak_id = ?
           ORDER BY tanggal_evaluasi DESC, id DESC
           LIMIT 3`,
          [targetAnakId]
        );
        riwayatEvaluasi = evalRows;
      } catch (_) {
      }
    }

    if (bbVal === undefined || tbVal === undefined) {
      return res.status(400).json({
        sukses: false,
        pesan: 'Data antropometri dasar (bb/berat_badan dan tb/tinggi_badan) wajib disertakan untuk konsultasi AI.',
      });
    }

    const result = await generateStuntingRecommendation({
      nama_balita: namaBalita,
      usia_bulan: Number(usiaBulan),
      jenis_kelamin: jenisKelamin,
      bb: Number(bbVal),
      tb: Number(tbVal),
      zscore_bbu: Number(zBbu),
      zscore_tbu: Number(zTbu),
      zscore_bbtb: Number(zBbtb),
      status_stunting: statusStunting,
      status_gizi: statusGizi,
      indikasi_faltering: indikasiFaltering,
      riwayat_penyakit: body.riwayat_penyakit || 'Tidak ada catatan penyakit kronis',
      status_speech: statusSpeech,
      catatan_speech: catatanSpeech,
      status_motorik: statusMotorik,
      catatan_motorik: catatanMotorik,
      riwayat_tindakan: riwayatTindakan,
      riwayat_evaluasi: riwayatEvaluasi,
      pertanyaan_klinis: body.pertanyaan_klinis || body.pertanyaan || '',
    });

    return res.status(200).json({
      sukses: true,
      pesan: 'Analisis klinis AI berstandar Kemenkes RI berhasil dibuat',
      source: result.source,
      model: result.model,
      data: result.recommendation,
    });
  } catch (error) {
    next(error);
  }
};

module.exports = {
  konsultasiStunting,
};
