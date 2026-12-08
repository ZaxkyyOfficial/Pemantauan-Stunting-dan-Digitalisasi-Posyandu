package com.tumbuhsehat.posyandu

import com.tumbuhsehat.posyandu.domain.LocalWhoCalculator
import org.junit.Assert.*
import org.junit.Test

class LocalWhoCalculatorTest {

    private val calculator = LocalWhoCalculator(
        standarWhoDao = object : com.tumbuhsehat.posyandu.data.local.dao.StandarWhoDao {
            override suspend fun insert(standar: com.tumbuhsehat.posyandu.data.local.entity.StandarWhoEntity) {}
            override suspend fun insertAll(standarList: List<com.tumbuhsehat.posyandu.data.local.entity.StandarWhoEntity>) {}
            override suspend fun getLmsParams(indikator: String, jenisKelamin: String, bulanUsia: Int): com.tumbuhsehat.posyandu.data.local.entity.StandarWhoEntity? {
                return com.tumbuhsehat.posyandu.data.local.entity.StandarWhoEntity(
                    id = 1,
                    indikator = indikator,
                    jenisKelamin = jenisKelamin,
                    bulanUsia = bulanUsia,
                    lValue = 0.0644f,
                    mValue = 9.6479f,
                    sValue = 0.09514f
                )
            }
            override suspend fun getCurves(indikator: String, jenisKelamin: String): List<com.tumbuhsehat.posyandu.data.local.entity.StandarWhoEntity> = emptyList()
            override suspend fun getCount(): Int = 100
            override suspend fun deleteAll() {}
        },
        pengukuranDao = object : com.tumbuhsehat.posyandu.data.local.dao.PengukuranDao {
            override suspend fun insert(pengukuran: com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity): Long = 1
            override suspend fun insertAll(pengukuranList: List<com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity>) {}
            override suspend fun update(pengukuran: com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity) {}
            override suspend fun delete(pengukuran: com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity) {}
            override suspend fun getPengukuranById(id: Int): com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity? = null
            override fun getPengukuranByAnakId(anakId: Int): androidx.lifecycle.LiveData<List<com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity>> = throw UnsupportedOperationException()
            override suspend fun getPengukuranAscByAnakId(anakId: Int): List<com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity> = emptyList()
            override fun getPengukuranAscByAnakIdLive(anakId: Int): androidx.lifecycle.LiveData<List<com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity>> = throw UnsupportedOperationException()
            override suspend fun getLast3Pengukuran(anakId: Int): List<com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity> {
                return listOf(
                    com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity(id = 2, anakId = anakId, tanggalUkur = "2026-09-22", beratBadan = 7.50f, tinggiBadan = 72.00f),
                    com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity(id = 1, anakId = anakId, tanggalUkur = "2026-08-22", beratBadan = 7.80f, tinggiBadan = 71.00f)
                )
            }
            override suspend fun getLatestPengukuran(anakId: Int): com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity? = null
            override fun getPengukuranHariIni(today: String, posyanduId: Int): androidx.lifecycle.LiveData<List<com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity>> = throw UnsupportedOperationException()
            override fun getJumlahPengukuranHariIni(today: String, posyanduId: Int): androidx.lifecycle.LiveData<Int> = throw UnsupportedOperationException()
            override fun getCountDitimbangBulanIniByPosyandu(monthPrefix: String, posyanduId: Int): androidx.lifecycle.LiveData<Int> = throw UnsupportedOperationException()
            override suspend fun getCountDitimbangBulanIniByPosyanduSync(monthPrefix: String, posyanduId: Int): Int = 0
            override suspend fun getUnsyncedPengukuran(): List<com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity> = emptyList()
            override suspend fun getPengukuranByServerId(serverId: Int): com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity? = null
            override suspend fun getPengukuranByAnakAndTanggal(anakId: Int, tanggalUkur: String): com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity? = null
            override suspend fun markAsSynced(localId: Int, serverId: Int) {}
            override fun getTotalPengukuran(posyanduId: Int): androidx.lifecycle.LiveData<Int> = throw UnsupportedOperationException()
            override fun getRecentPengukuran(posyanduId: Int, limit: Int): androidx.lifecycle.LiveData<List<com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity>> = throw UnsupportedOperationException()
            override suspend fun getRecentPengukuranSync(posyanduId: Int, limit: Int): List<com.tumbuhsehat.posyandu.data.local.entity.PengukuranEntity> = emptyList()
        }
    )

    @Test
    fun testHitungZScoreStandardLms() {
        val z = calculator.hitungZScore(8.5f, 0.0644f, 9.6479f, 0.09514f)
        assertNotNull(z)
        assertTrue("Z-score harus bernilai negatif mendekati -1.32 SD", z!! in -1.40f..-1.20f)
    }

    @Test
    fun testHitungZScoreLogarithmicWhenLNearZero() {
        val z = calculator.hitungZScore(10.0f, 0.0f, 10.0f, 0.1f)
        assertNotNull(z)
        assertEquals(0.0f, z!!, 0.01f)
    }

    @Test
    fun testHitungZScoreInvalidParams() {
        val zZero = calculator.hitungZScore(0f, 1f, 10f, 0.1f)
        assertNull("Nilai ukur 0 harus menghasilkan null", zZero)

        val zNegM = calculator.hitungZScore(10f, 1f, -5f, 0.1f)
        assertNull("Nilai median negatif harus menghasilkan null", zNegM)
    }

    @Test
    fun testKlasifikasiStunting() {
        assertEquals("Severely Stunted", calculator.klasifikasiStunting(-3.25f))
        assertEquals("Stunted", calculator.klasifikasiStunting(-2.50f))
        assertEquals("Normal", calculator.klasifikasiStunting(-1.50f))
        assertEquals("Normal", calculator.klasifikasiStunting(0.50f))
        assertEquals("Data Tidak Tersedia", calculator.klasifikasiStunting(null))
    }

    @Test
    fun testKlasifikasiGizi() {
        assertEquals("Gizi Buruk", calculator.klasifikasiGizi(-3.10f))
        assertEquals("Gizi Kurang", calculator.klasifikasiGizi(-2.20f))
        assertEquals("Gizi Baik", calculator.klasifikasiGizi(0.0f))
        assertEquals("Gizi Lebih", calculator.klasifikasiGizi(2.50f))
    }

    @Test
    fun testHitungUsiaBulan() {
        val usia = calculator.hitungUsiaBulan("2025-01-15", "2026-03-15")
        assertEquals(14, usia)
    }

    @Test
    fun testHitungZScoreRestrictedSdCutOff() {
        val zHigh = calculator.hitungZScore(15.0f, 0.0644f, 9.6479f, 0.09514f)
        assertNotNull(zHigh)
        assertTrue("Z-score ekstrem tinggi harus > 3.0", zHigh!! > 3.0f)

        val zLow = calculator.hitungZScore(6.0f, 0.0644f, 9.6479f, 0.09514f)
        assertNotNull(zLow)
        assertTrue("Z-score ekstrem rendah harus < -3.0", zLow!! < -3.0f)
    }

    @Test
    fun testBbtbValidRangeGuard() = kotlinx.coroutines.runBlocking {
        val hasilInvalid = calculator.prosesAnalisis(
            anakId = 1,
            tanggalLahir = "2025-01-15",
            jenisKelamin = "L",
            tanggalUkur = "2026-03-15",
            beratBadan = 9.0f,
            tinggiBadan = 40.0f
        )
        assertNull("BB/TB untuk tinggi di bawah 45 cm harus null", hasilInvalid.zscoreBbtb)

        val hasilValid = calculator.prosesAnalisis(
            anakId = 1,
            tanggalLahir = "2025-01-15",
            jenisKelamin = "L",
            tanggalUkur = "2026-03-15",
            beratBadan = 9.0f,
            tinggiBadan = 75.0f
        )
        assertNotNull("BB/TB untuk tinggi 75 cm harus terhitung", hasilValid.zscoreBbtb)
    }
}
