package com.tumbuhsehat.posyandu.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.tumbuhsehat.posyandu.data.local.dao.*
import com.tumbuhsehat.posyandu.data.local.entity.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        AnakEntity::class,
        PengukuranEntity::class,
        StandarWhoEntity::class,
        HasilAnalisisEntity::class,
        AntreanSyncEntity::class,
        RekomendrasiDiberikanEntity::class,
        TindakanBayiEntity::class,
        EvaluasiKlinisEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun anakDao(): AnakDao
    abstract fun pengukuranDao(): PengukuranDao
    abstract fun standarWhoDao(): StandarWhoDao
    abstract fun hasilAnalisisDao(): HasilAnalisisDao
    abstract fun antreanSyncDao(): AntreanSyncDao
    abstract fun rekomendasiDiberikanDao(): RekomendrasiDiberikanDao
    fun rekomendrasiDiberikanDao(): RekomendrasiDiberikanDao = rekomendasiDiberikanDao()
    abstract fun tindakanBayiDao(): TindakanBayiDao
    abstract fun evaluasiKlinisDao(): EvaluasiKlinisDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "tumbuhsehat_db"
                )
                    .addCallback(DatabaseCallback())
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class DatabaseCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            INSTANCE?.let { database ->
                CoroutineScope(Dispatchers.IO).launch {
                    prepopulateWhoData(database.standarWhoDao())
                }
            }
        }

        private suspend fun prepopulateWhoData(dao: StandarWhoDao) {
            val whoData = mutableListOf<StandarWhoEntity>()

            val bbuL = arrayOf(
                floatArrayOf(0f, 0.3487f, 3.3464f, 0.14602f),
                floatArrayOf(1f, 0.2297f, 4.4709f, 0.13395f),
                floatArrayOf(2f, 0.1970f, 5.5675f, 0.12385f),
                floatArrayOf(3f, 0.1738f, 6.3762f, 0.11727f),
                floatArrayOf(4f, 0.1553f, 7.0023f, 0.11316f),
                floatArrayOf(5f, 0.1395f, 7.5105f, 0.10980f),
                floatArrayOf(6f, 0.1257f, 7.9340f, 0.10652f),
                floatArrayOf(7f, 0.1134f, 8.2970f, 0.10390f),
                floatArrayOf(8f, 0.1021f, 8.6151f, 0.10165f),
                floatArrayOf(9f, 0.0917f, 8.9014f, 0.09970f),
                floatArrayOf(10f, 0.0820f, 9.1649f, 0.09800f),
                floatArrayOf(11f, 0.0730f, 9.4122f, 0.09650f),
                floatArrayOf(12f, 0.0644f, 9.6479f, 0.09514f),
                floatArrayOf(13f, 0.0563f, 9.8749f, 0.09438f),
                floatArrayOf(14f, 0.0487f, 10.0953f, 0.09361f),
                floatArrayOf(15f, 0.0413f, 10.3108f, 0.09286f),
                floatArrayOf(16f, 0.0343f, 10.5228f, 0.09210f),
                floatArrayOf(17f, 0.0275f, 10.7319f, 0.09144f),
                floatArrayOf(18f, 0.0211f, 10.9385f, 0.09080f),
                floatArrayOf(19f, 0.0148f, 11.1430f, 0.09023f),
                floatArrayOf(20f, 0.0087f, 11.3462f, 0.08970f),
                floatArrayOf(21f, 0.0029f, 11.5486f, 0.08921f),
                floatArrayOf(22f, -0.0028f, 11.7504f, 0.08880f),
                floatArrayOf(23f, -0.0083f, 11.9514f, 0.08842f),
                floatArrayOf(24f, -0.0137f, 12.1515f, 0.08807f)
            )
            for (row in bbuL) {
                whoData.add(StandarWhoEntity(indikator = "BBU", jenisKelamin = "L", bulanUsia = row[0].toInt(), lValue = row[1], mValue = row[2], sValue = row[3]))
            }

            val tbuL = arrayOf(
                floatArrayOf(0f, 1f, 49.8842f, 0.03795f),
                floatArrayOf(1f, 1f, 54.7244f, 0.03557f),
                floatArrayOf(2f, 1f, 58.4249f, 0.03424f),
                floatArrayOf(3f, 1f, 61.4292f, 0.03328f),
                floatArrayOf(4f, 1f, 63.8860f, 0.03257f),
                floatArrayOf(5f, 1f, 65.9026f, 0.03204f),
                floatArrayOf(6f, 1f, 67.6236f, 0.03165f),
                floatArrayOf(7f, 1f, 69.1645f, 0.03139f),
                floatArrayOf(8f, 1f, 70.5994f, 0.03124f),
                floatArrayOf(9f, 1f, 71.9687f, 0.03117f),
                floatArrayOf(10f, 1f, 73.2812f, 0.03118f),
                floatArrayOf(11f, 1f, 74.5388f, 0.03126f),
                floatArrayOf(12f, 1f, 75.7488f, 0.03141f),
                floatArrayOf(13f, 1f, 76.9186f, 0.03160f),
                floatArrayOf(14f, 1f, 78.0497f, 0.03184f),
                floatArrayOf(15f, 1f, 79.1458f, 0.03211f),
                floatArrayOf(16f, 1f, 80.2113f, 0.03241f),
                floatArrayOf(17f, 1f, 81.2487f, 0.03274f),
                floatArrayOf(18f, 1f, 82.2587f, 0.03309f),
                floatArrayOf(19f, 1f, 83.2418f, 0.03345f),
                floatArrayOf(20f, 1f, 84.1996f, 0.03382f),
                floatArrayOf(21f, 1f, 85.1348f, 0.03419f),
                floatArrayOf(22f, 1f, 86.0477f, 0.03456f),
                floatArrayOf(23f, 1f, 86.9410f, 0.03494f),
                floatArrayOf(24f, 1f, 87.8161f, 0.03531f)
            )
            for (row in tbuL) {
                whoData.add(StandarWhoEntity(indikator = "TBU", jenisKelamin = "L", bulanUsia = row[0].toInt(), lValue = row[1], mValue = row[2], sValue = row[3]))
            }

            val bbuP = arrayOf(
                floatArrayOf(0f, 0.3809f, 3.2322f, 0.14171f),
                floatArrayOf(1f, 0.1714f, 4.1873f, 0.13724f),
                floatArrayOf(2f, 0.0962f, 5.1282f, 0.12920f),
                floatArrayOf(3f, 0.0402f, 5.8458f, 0.12290f),
                floatArrayOf(4f, -0.0050f, 6.4237f, 0.11846f),
                floatArrayOf(5f, -0.0430f, 6.8985f, 0.11484f),
                floatArrayOf(6f, -0.0756f, 7.2970f, 0.11174f),
                floatArrayOf(7f, -0.1039f, 7.6422f, 0.10906f),
                floatArrayOf(8f, -0.1288f, 7.9487f, 0.10672f),
                floatArrayOf(9f, -0.1507f, 8.2254f, 0.10466f),
                floatArrayOf(10f, -0.1700f, 8.4800f, 0.10284f),
                floatArrayOf(11f, -0.1872f, 8.7192f, 0.10120f),
                floatArrayOf(12f, -0.2024f, 8.9481f, 0.09970f),
                floatArrayOf(13f, -0.2158f, 9.1699f, 0.09860f),
                floatArrayOf(14f, -0.2278f, 9.3870f, 0.09753f),
                floatArrayOf(15f, -0.2384f, 9.6008f, 0.09652f),
                floatArrayOf(16f, -0.2478f, 9.8124f, 0.09555f),
                floatArrayOf(17f, -0.2562f, 10.0226f, 0.09462f),
                floatArrayOf(18f, -0.2637f, 10.2315f, 0.09374f),
                floatArrayOf(19f, -0.2703f, 10.4393f, 0.09291f),
                floatArrayOf(20f, -0.2762f, 10.6464f, 0.09212f),
                floatArrayOf(21f, -0.2815f, 10.8534f, 0.09139f),
                floatArrayOf(22f, -0.2862f, 11.0608f, 0.09069f),
                floatArrayOf(23f, -0.2903f, 11.2688f, 0.09005f),
                floatArrayOf(24f, -0.2941f, 11.4775f, 0.08944f)
            )
            for (row in bbuP) {
                whoData.add(StandarWhoEntity(indikator = "BBU", jenisKelamin = "P", bulanUsia = row[0].toInt(), lValue = row[1], mValue = row[2], sValue = row[3]))
            }

            val tbuP = arrayOf(
                floatArrayOf(0f, 1f, 49.1477f, 0.03790f),
                floatArrayOf(1f, 1f, 53.6872f, 0.03614f),
                floatArrayOf(2f, 1f, 57.0673f, 0.03568f),
                floatArrayOf(3f, 1f, 59.8029f, 0.03520f),
                floatArrayOf(4f, 1f, 62.0899f, 0.03486f),
                floatArrayOf(5f, 1f, 64.0301f, 0.03463f),
                floatArrayOf(6f, 1f, 65.7311f, 0.03448f),
                floatArrayOf(7f, 1f, 67.2873f, 0.03441f),
                floatArrayOf(8f, 1f, 68.7498f, 0.03440f),
                floatArrayOf(9f, 1f, 70.1435f, 0.03444f),
                floatArrayOf(10f, 1f, 71.4818f, 0.03452f),
                floatArrayOf(11f, 1f, 72.7710f, 0.03464f),
                floatArrayOf(12f, 1f, 74.0153f, 0.03479f),
                floatArrayOf(13f, 1f, 75.2170f, 0.03496f),
                floatArrayOf(14f, 1f, 76.3817f, 0.03514f),
                floatArrayOf(15f, 1f, 77.5099f, 0.03534f),
                floatArrayOf(16f, 1f, 78.6055f, 0.03555f),
                floatArrayOf(17f, 1f, 79.6713f, 0.03576f),
                floatArrayOf(18f, 1f, 80.7079f, 0.03598f),
                floatArrayOf(19f, 1f, 81.7182f, 0.03621f),
                floatArrayOf(20f, 1f, 82.7036f, 0.03644f),
                floatArrayOf(21f, 1f, 83.6654f, 0.03668f),
                floatArrayOf(22f, 1f, 84.6040f, 0.03693f),
                floatArrayOf(23f, 1f, 85.5202f, 0.03717f),
                floatArrayOf(24f, 1f, 86.4153f, 0.03743f)
            )
            for (row in tbuP) {
                whoData.add(StandarWhoEntity(indikator = "TBU", jenisKelamin = "P", bulanUsia = row[0].toInt(), lValue = row[1], mValue = row[2], sValue = row[3]))
            }

            dao.insertAll(whoData)
        }
    }
}
