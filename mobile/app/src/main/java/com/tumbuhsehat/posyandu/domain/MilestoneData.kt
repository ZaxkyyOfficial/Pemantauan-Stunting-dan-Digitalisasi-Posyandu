package com.tumbuhsehat.posyandu.domain

data class MilestoneReference(
    val id: String,
    val targetBulan: Int,
    val minBulan: Int,
    val maxBulan: Int,
    val label: String,
    val speech: String,
    val motorik: String
)

object MilestoneData {

    val MILESTONES: List<MilestoneReference> = listOf(
        MilestoneReference(
            id = "12m",
            targetBulan = 12,
            minBulan = 0,
            maxBulan = 14,
            label = "12 Bulan (1 Tahun)",
            speech = "1-3 kata bermakna, menunjuk untuk meminta, paham perintah 1 langkah.",
            motorik = "Berdiri sendiri, jalan merambat, menjepit benda kecil (pincer grasp), memasukkan benda ke wadah."
        ),
        MilestoneReference(
            id = "18m",
            targetBulan = 18,
            minBulan = 15,
            maxBulan = 20,
            label = "18 Bulan (1.5 Tahun)",
            speech = "5-50 kata bermakna, menunjuk anggota tubuh, menggeleng/mengangguk.",
            motorik = "Jalan lancar, lari kecil, naik tangga berpegangan, tumpuk 2-3 balok, coret spontan, minum dari gelas."
        ),
        MilestoneReference(
            id = "24m",
            targetBulan = 24,
            minBulan = 21,
            maxBulan = 29,
            label = "24 Bulan (2 Tahun)",
            speech = "Minimal 50 kosakata, kalimat 2 kata, perintah 2 langkah.",
            motorik = "Lari stabil, tendang bola, lompat di tempat, tumpuk 4-6 balok, pakai sendok."
        ),
        MilestoneReference(
            id = "36m",
            targetBulan = 36,
            minBulan = 30,
            maxBulan = 41,
            label = "36 Bulan (3 Tahun)",
            speech = "Kalimat 3-4 kata, sebut nama lengkap & umur.",
            motorik = "Lompat ke depan, naik-turun tangga bergantian kaki, ayuh sepeda roda 3, gambar garis/lingkaran, lepas pakaian."
        ),
        MilestoneReference(
            id = "48_60m",
            targetBulan = 48,
            minBulan = 42,
            maxBulan = 72,
            label = "48-60 Bulan (4-5 Tahun)",
            speech = "Cerita kalimat 5-8 kata, pakai kata hubung, kenal huruf/angka.",
            motorik = "Berdiri 1 kaki, engklek, tangkap bola, menggunting, gambar orang, tulis huruf kapital."
        )
    )

    val RED_FLAGS_SPEECH: List<String> = listOf(
        "Tidak menunjuk (12 bln)",
        "Nol kata bermakna (18 bln)",
        "Gagal kalimat 2 kata (24 bln)",
        "Regresi / hilang kemampuan"
    )

    val RED_FLAGS_MOTORIK: List<String> = listOf(
        "Tidak bisa duduk tegak (9 bln)",
        "Tidak bisa jalan mandiri (18 bln)",
        "Tubuh terlalu kaku / lunglai",
        "Asimetris sisi tubuh"
    )

    fun getMilestoneForAge(usiaBulan: Int): MilestoneReference {
        val safeAge = usiaBulan.coerceAtLeast(0)
        return MILESTONES.firstOrNull { safeAge <= it.maxBulan } ?: MILESTONES.last()
    }
}
