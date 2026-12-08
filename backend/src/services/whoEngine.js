const NodeCache = require('node-cache');
const pool = require('../config/database');

const whoLmsCache = new NodeCache({
  stdTTL: 3600,
  checkperiod: 600,
  useClones: false,
});

/**
 * Formula Matematis Klinis WHO Box-Cox LMS (WHO Child Growth Standards 2006 & PMK RI No. 2 Tahun 2020):
 *   Jika L != 0 : Z_ind = ((y / M)^L - 1) / (L * S)
 *   Jika L == 0 : Z_ind = ln(y / M) / S
 *
 * Koreksi Ekstrem WHO (Restricted SD Cut-off |Z| > 3):
 *   SD3pos = M * (1 + L * S * 3)^(1 / L)
 *   SD23pos = SD3pos - M * (1 + L * S * 2)^(1 / L)
 *   Jika Z_ind > 3  : Z = 3 + ((y - SD3pos) / SD23pos)
 *   Jika Z_ind < -3 : Z = -3 + ((y - SD3neg) / SD23neg)
 */
const hitungZScore = (y, L, M, S) => {
  const valY = parseFloat(y);
  const valL = parseFloat(L);
  const valM = parseFloat(M);
  const valS = parseFloat(S);

  if (
    !Number.isFinite(valY) ||
    !Number.isFinite(valL) ||
    !Number.isFinite(valM) ||
    !Number.isFinite(valS) ||
    valY <= 0 ||
    valM <= 0 ||
    valS <= 0
  ) {
    return null;
  }

  let zInd;
  if (Math.abs(valL) < 1e-7) {
    zInd = Math.log(valY / valM) / valS;
  } else {
    zInd = (Math.pow(valY / valM, valL) - 1) / (valL * valS);
  }

  if (!Number.isFinite(zInd)) {
    return null;
  }

  let zFinal = zInd;

  if (zInd > 3 && Math.abs(valL) >= 1e-7) {
    const sd2Pos = valM * Math.pow(1 + valL * valS * 2, 1 / valL);
    const sd3Pos = valM * Math.pow(1 + valL * valS * 3, 1 / valL);
    const sd23Pos = sd3Pos - sd2Pos;
    if (sd23Pos > 0) {
      zFinal = 3 + (valY - sd3Pos) / sd23Pos;
    }
  } else if (zInd < -3 && Math.abs(valL) >= 1e-7) {
    const sd2Neg = valM * Math.pow(1 + valL * valS * -2, 1 / valL);
    const sd3Neg = valM * Math.pow(1 + valL * valS * -3, 1 / valL);
    const sd23Neg = sd2Neg - sd3Neg;
    if (sd23Neg > 0) {
      zFinal = -3 + (valY - sd3Neg) / sd23Neg;
    }
  }

  return Math.round(zFinal * 100) / 100;
};

const klasifikasiStunting = (zscoreTbu) => {
  if (zscoreTbu === null || zscoreTbu === undefined || !Number.isFinite(Number(zscoreTbu))) {
    return null;
  }
  const z = Number(zscoreTbu);
  if (z < -3) return 'Severely Stunted';
  if (z < -2) return 'Stunted';
  return 'Normal';
};

const klasifikasiGizi = (zscoreBbu) => {
  if (zscoreBbu === null || zscoreBbu === undefined || !Number.isFinite(Number(zscoreBbu))) {
    return 'Data Tidak Tersedia';
  }
  const z = Number(zscoreBbu);
  if (z < -3) return 'Gizi Buruk';
  if (z < -2) return 'Gizi Kurang';
  if (z <= 1) return 'Gizi Baik';
  return 'Risiko Gizi Lebih';
};

const klasifikasiWasting = (zscoreBbtb) => {
  if (zscoreBbtb === null || zscoreBbtb === undefined || !Number.isFinite(Number(zscoreBbtb))) {
    return 'Data Tidak Tersedia';
  }
  const z = Number(zscoreBbtb);
  if (z < -3) return 'Gizi Buruk (Severely Wasted)';
  if (z < -2) return 'Gizi Kurang (Wasted)';
  if (z <= 1) return 'Gizi Baik (Normal)';
  if (z <= 2) return 'Berisiko Gizi Lebih';
  if (z <= 3) return 'Gizi Lebih (Overweight)';
  return 'Obesitas';
};

const hitungUsiaBulan = (tanggalLahir, tanggalUkur) => {
  const lahir = new Date(tanggalLahir);
  const ukur = new Date(tanggalUkur);

  if (isNaN(lahir.getTime()) || isNaN(ukur.getTime())) {
    return 0;
  }

  const diffMs = ukur.getTime() - lahir.getTime();
  if (diffMs <= 0) return 0;

  const diffDays = diffMs / (1000 * 60 * 60 * 24);
  const bulan = Math.floor(diffDays / 30.4375);

  return Math.min(Math.max(0, bulan), 60);
};

const ambilParameterLMS = async (indikator, jenisKelamin, bulanUsia) => {
  const normalizedGender = String(jenisKelamin || 'L').toUpperCase() === 'P' ? 'P' : 'L';
  const clampedBulan = Math.min(Math.max(0, parseInt(bulanUsia, 10) || 0), 60);
  const cacheKey = `who_lms:${indikator}:${normalizedGender}:${clampedBulan}`;

  const cachedLms = whoLmsCache.get(cacheKey);
  if (cachedLms !== undefined) {
    return cachedLms;
  }

  const [exactRows] = await pool.execute(
    `SELECT l_value, m_value, s_value, bulan_usia
     FROM standar_who_zscore
     WHERE indikator = ? AND jenis_kelamin = ? AND bulan_usia = ?
     LIMIT 1`,
    [indikator, normalizedGender, clampedBulan]
  );

  if (exactRows.length > 0) {
    whoLmsCache.set(cacheKey, exactRows[0]);
    return exactRows[0];
  }

  const [nearestRows] = await pool.execute(
    `SELECT l_value, m_value, s_value, bulan_usia
     FROM standar_who_zscore
     WHERE indikator = ? AND jenis_kelamin = ?
     ORDER BY ABS(bulan_usia - ?) ASC
     LIMIT 1`,
    [indikator, normalizedGender, clampedBulan]
  );

  const result = nearestRows.length > 0 ? nearestRows[0] : null;
  if (result) {
    whoLmsCache.set(cacheKey, result);
  }
  return result;
};

/**
 * Deteksi Dini Growth Faltering (Pola T / 2T Standar KMS Kemenkes):
 * Mendeteksi stagnasi atau penurunan berat badan dibandingkan riwayat pengukuran sebelumnya.
 *   - Pola T  : Berat badan bulan ini <= berat badan penimbangan sebelumnya (BB tidak naik / turun).
 *   - Pola 2T : Berat badan tidak naik atau turun selama 2 periode penimbangan berturut-turut.
 */
const cekGrowthFaltering = async (anakId, beratBadanSekarang) => {
  const [riwayat] = await pool.execute(
    `SELECT berat_badan, tanggal_ukur
     FROM pengukuran_antropometri
     WHERE anak_id = ?
     ORDER BY tanggal_ukur DESC, id DESC
     LIMIT 2`,
    [anakId]
  );

  if (riwayat.length === 0) {
    return false;
  }

  const bbSekarang = parseFloat(beratBadanSekarang);
  const bbTerakhir = parseFloat(riwayat[0].berat_badan);

  if (bbSekarang <= bbTerakhir) {
    return true;
  }

  if (riwayat.length >= 2) {
    const bbDuaBulanLalu = parseFloat(riwayat[1].berat_badan);
    if (bbTerakhir <= bbDuaBulanLalu && bbSekarang - bbTerakhir < 0.1) {
      return true;
    }
  }

  return false;
};

const prosesAnalisisGizi = async ({
  anakId,
  tanggalLahir,
  jenisKelamin,
  tanggalUkur,
  beratBadan,
  tinggiBadan,
}) => {
  const normalizedGender = String(jenisKelamin || 'L').toUpperCase() === 'P' ? 'P' : 'L';
  const usiaBulan = hitungUsiaBulan(tanggalLahir, tanggalUkur);

  const [lmsBBU, lmsTBU, lmsBBTB] = await Promise.all([
    ambilParameterLMS('BBU', normalizedGender, usiaBulan),
    ambilParameterLMS('TBU', normalizedGender, usiaBulan),
    ambilParameterLMS('BBTB', normalizedGender, usiaBulan),
  ]);

  const zscoreBbu = lmsBBU
    ? hitungZScore(beratBadan, lmsBBU.l_value, lmsBBU.m_value, lmsBBU.s_value)
    : null;

  const zscoreTbu = lmsTBU
    ? hitungZScore(tinggiBadan, lmsTBU.l_value, lmsTBU.m_value, lmsTBU.s_value)
    : null;

  let zscoreBbtb = null;
  const tbFloat = parseFloat(tinggiBadan);
  if (tbFloat >= 45.0 && tbFloat <= 120.0) {
    if (lmsBBTB) {
      zscoreBbtb = hitungZScore(beratBadan, lmsBBTB.l_value, lmsBBTB.m_value, lmsBBTB.s_value);
    } else if (lmsBBU && lmsTBU && parseFloat(lmsTBU.m_value) > 0) {
      const expectedWeightForHeight = parseFloat(lmsBBU.m_value) * Math.pow(tbFloat / parseFloat(lmsTBU.m_value), 2.0);
      zscoreBbtb = hitungZScore(beratBadan, lmsBBU.l_value, expectedWeightForHeight, lmsBBU.s_value);
    }
  }

  const statusStunting = klasifikasiStunting(zscoreTbu) || 'Normal';
  const statusGizi = zscoreBbtb !== null
    ? klasifikasiWasting(zscoreBbtb)
    : klasifikasiGizi(zscoreBbu);

  const indikasiFaltering = await cekGrowthFaltering(anakId, beratBadan);

  return {
    usia_bulan: usiaBulan,
    zscore_bbu: zscoreBbu,
    zscore_tbu: zscoreTbu,
    zscore_bbtb: zscoreBbtb,
    status_stunting: statusStunting,
    status_gizi: statusGizi,
    indikasi_faltering: indikasiFaltering,
  };
};

module.exports = {
  hitungZScore,
  klasifikasiStunting,
  klasifikasiGizi,
  klasifikasiWasting,
  hitungUsiaBulan,
  ambilParameterLMS,
  cekGrowthFaltering,
  prosesAnalisisGizi,
};
