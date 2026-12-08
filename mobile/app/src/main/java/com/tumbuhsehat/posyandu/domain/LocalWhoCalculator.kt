package com.tumbuhsehat.posyandu.domain

import com.tumbuhsehat.posyandu.data.local.dao.PengukuranDao
import com.tumbuhsehat.posyandu.data.local.dao.StandarWhoDao
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Formula Matematis Klinis WHO Box-Cox LMS (WHO Child Growth Standards 2006 & PMK RI No. 2 Tahun 2020):
 *   Jika L != 0 : Z_ind = ((y / M)^L - 1) / (L * S)
 *   Jika L == 0 : Z_ind = ln(y / M) / S
 *   Koreksi WHO untuk |Z_ind| > 3 SD menggunakan jarak linier antara 2 SD dan 3 SD (SD23pos / SD23neg).
 */
class LocalWhoCalculator(
    private val standarWhoDao: StandarWhoDao,
    private val pengukuranDao: PengukuranDao
) {

    data class HasilAnalisis(
        val usiaBulan: Int,
        val zscoreBbu: Float?,
        val zscoreTbu: Float?,
        val zscoreBbtb: Float?,
        val statusStunting: String,
        val statusGizi: String,
        val indikasiFaltering: Boolean,
        val detailFaltering: String,
        val deltaBeratBadan: Float?
    )

    fun hitungUsiaBulan(tanggalLahir: String, tanggalUkur: String): Int {
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        val lahir = LocalDate.parse(tanggalLahir.take(10), formatter)
        val ukur = LocalDate.parse(tanggalUkur.take(10), formatter)
        val period = Period.between(lahir, ukur)
        return maxOf(0, (period.years * 12) + period.months)
    }

    fun hitungZScore(y: Float, L: Float, M: Float, S: Float, maxCutOff: Float = 5.0f): Float? {
        if (y <= 0f || M <= 0f || S <= 0f) return null

        val z0: Double = if (abs(L) < 1e-6) {
            ln((y / M).toDouble()) / S.toDouble()
        } else {
            ((y / M).toDouble().pow(L.toDouble()) - 1.0) / (L.toDouble() * S.toDouble())
        }

        val finalZ: Double = if (z0 > 3.0) {
            val base3 = 1.0 + L.toDouble() * S.toDouble() * 3.0
            val base2 = 1.0 + L.toDouble() * S.toDouble() * 2.0
            if (abs(L) < 1e-6) {
                val sd3pos = M.toDouble() * exp(3.0 * S.toDouble())
                val sd2pos = M.toDouble() * exp(2.0 * S.toDouble())
                val sd23pos = sd3pos - sd2pos
                if (sd23pos > 0.0) 3.0 + ((y.toDouble() - sd3pos) / sd23pos) else z0
            } else if (base3 > 0.0 && base2 > 0.0) {
                val sd3pos = M.toDouble() * base3.pow(1.0 / L.toDouble())
                val sd2pos = M.toDouble() * base2.pow(1.0 / L.toDouble())
                val sd23pos = sd3pos - sd2pos
                if (sd23pos > 0.0) 3.0 + ((y.toDouble() - sd3pos) / sd23pos) else z0
            } else {
                z0
            }
        } else if (z0 < -3.0) {
            val baseNeg3 = 1.0 + L.toDouble() * S.toDouble() * (-3.0)
            val baseNeg2 = 1.0 + L.toDouble() * S.toDouble() * (-2.0)
            if (abs(L) < 1e-6) {
                val sd3neg = M.toDouble() * exp(-3.0 * S.toDouble())
                val sd2neg = M.toDouble() * exp(-2.0 * S.toDouble())
                val sd23neg = sd2neg - sd3neg
                if (sd23neg > 0.0) -3.0 + ((y.toDouble() - sd3neg) / sd23neg) else z0
            } else if (baseNeg3 > 0.0 && baseNeg2 > 0.0) {
                val sd3neg = M.toDouble() * baseNeg3.pow(1.0 / L.toDouble())
                val sd2neg = M.toDouble() * baseNeg2.pow(1.0 / L.toDouble())
                val sd23neg = sd2neg - sd3neg
                if (sd23neg > 0.0) -3.0 + ((y.toDouble() - sd3neg) / sd23neg) else z0
            } else {
                z0
            }
        } else {
            z0
        }

        if (finalZ.isNaN() || finalZ.isInfinite()) return null

        val clampedZ = finalZ.coerceIn(-maxCutOff.toDouble(), maxCutOff.toDouble())
        return ((clampedZ * 100.0).roundToInt() / 100f)
    }

    fun klasifikasiStunting(zscoreTbu: Float?): String {
        if (zscoreTbu == null) return "Data Tidak Tersedia"
        return when {
            zscoreTbu < -3f -> "Severely Stunted"
            zscoreTbu < -2f -> "Stunted"
            else -> "Normal"
        }
    }

    fun klasifikasiGizi(zscoreBbu: Float?): String {
        if (zscoreBbu == null) return "Data Tidak Tersedia"
        return when {
            zscoreBbu < -3f -> "Gizi Buruk"
            zscoreBbu < -2f -> "Gizi Kurang"
            zscoreBbu <= 2f -> "Gizi Baik"
            else -> "Gizi Lebih"
        }
    }

    /**
     * Logika Deteksi Growth Faltering Pola T/2T:
     * Mengevaluasi 3 pengukuran berurutan terakhir. Jika delta berat badan <= 0 kg pada kunjungan
     * terbaru (T) atau terjadi stagnasi/penurunan selama 2 bulan berturut-turut (2T), maka
     * indikasi_faltering bernilai true.
     */
    suspend fun deteksiGrowthFaltering(anakId: Int): Triple<Boolean, Float?, String> {
        val measurements = pengukuranDao.getLast3Pengukuran(anakId)

        if (measurements.size < 2) {
            return Triple(false, null, "Data pengukuran belum cukup untuk evaluasi.")
        }

        val beratTerbaru = measurements[0].beratBadan
        val beratSebelum = measurements[1].beratBadan
        val delta = ((beratTerbaru - beratSebelum) * 100f).roundToInt() / 100f
        val deltaFormatted = String.format(Locale.US, "%.2f", delta)

        if (delta <= 0f) {
            var isDoubleDecline = false
            if (measurements.size >= 3) {
                val deltaPrevious = measurements[1].beratBadan - measurements[2].beratBadan
                if (deltaPrevious <= 0f) {
                    isDoubleDecline = true
                }
            }

            val message = if (isDoubleDecline) {
                "KRITIS: BB turun/stagnan 2x berturut-turut (T/2T). Selisih: $deltaFormatted kg"
            } else {
                "BB tidak naik/turun (T). Selisih: $deltaFormatted kg"
            }

            return Triple(true, delta, message)
        }

        val plusFormatted = String.format(Locale.US, "+%.2f", delta)
        return Triple(false, delta, "Pertumbuhan normal. Kenaikan: $plusFormatted kg")
    }

    suspend fun prosesAnalisis(
        anakId: Int,
        tanggalLahir: String,
        jenisKelamin: String,
        tanggalUkur: String,
        beratBadan: Float,
        tinggiBadan: Float
    ): HasilAnalisis {
        val usiaBulan = hitungUsiaBulan(tanggalLahir, tanggalUkur)
        val clampedUsia = usiaBulan.coerceIn(0, 24)
        val normGender = if (jenisKelamin.trim().uppercase().startsWith("P")) "P" else "L"

        val lmsBbu = standarWhoDao.getLmsParams("BBU", normGender, clampedUsia)
        val lmsTbu = standarWhoDao.getLmsParams("TBU", normGender, clampedUsia)

        val zscoreBbu = lmsBbu?.let {
            hitungZScore(beratBadan, it.lValue, it.mValue, it.sValue)
        }
        val zscoreTbu = lmsTbu?.let {
            hitungZScore(tinggiBadan, it.lValue, it.mValue, it.sValue)
        }

        val zscoreBbtb = if (tinggiBadan in 45f..120f) {
            val lmsBbtb = standarWhoDao.getLmsParams("BBTB", normGender, clampedUsia)
            if (lmsBbtb != null) {
                hitungZScore(beratBadan, lmsBbtb.lValue, lmsBbtb.mValue, lmsBbtb.sValue)
            } else {
                val tbuCurves = standarWhoDao.getCurves("TBU", normGender)
                val nearestTbu = tbuCurves.minByOrNull { abs(it.mValue - tinggiBadan) }
                val bbuForHeight = nearestTbu?.let {
                    standarWhoDao.getLmsParams("BBU", normGender, it.bulanUsia)
                }
                bbuForHeight?.let {
                    hitungZScore(beratBadan, it.lValue, it.mValue, it.sValue)
                }
            }
        } else {
            null
        }

        val statusStunting = klasifikasiStunting(zscoreTbu)
        val statusGizi = klasifikasiGizi(zscoreBbu)
        val (isFaltering, delta, falteringMessage) = deteksiGrowthFaltering(anakId)

        return HasilAnalisis(
            usiaBulan = usiaBulan,
            zscoreBbu = zscoreBbu,
            zscoreTbu = zscoreTbu,
            zscoreBbtb = zscoreBbtb,
            statusStunting = statusStunting,
            statusGizi = statusGizi,
            indikasiFaltering = isFaltering,
            detailFaltering = falteringMessage,
            deltaBeratBadan = delta
        )
    }
}
