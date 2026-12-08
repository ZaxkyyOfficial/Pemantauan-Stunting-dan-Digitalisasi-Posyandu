package com.tumbuhsehat.posyandu.domain

object DevelopmentalScoreMapper {

    /**
     * Memetakan label status perkembangan Speech/Motorik menjadi skor numerik 1..3.
     * Kata kunci hambatan diperiksa terlebih dahulu agar label gabungan seperti
     * "Terlambat / Delay" selalu menghasilkan skor 1.
     */
    fun statusToScore(status: String?): Int {
        val normalized = status?.trim()?.lowercase().orEmpty()
        if (normalized.isEmpty()) return 2
        if (normalized.contains("stimulasi") ||
            normalized.contains("terlambat") ||
            normalized.contains("delay") ||
            normalized.contains("suspek") ||
            normalized.contains("gangguan")
        ) {
            return 1
        }
        if (normalized.contains("aktif") ||
            normalized.contains("advanced") ||
            normalized.contains("di atas")
        ) {
            return 3
        }
        return 2
    }

    fun scoreToShortLabel(score: Int): String = when (score) {
        1 -> "Stimulasi"
        2 -> "Sesuai"
        3 -> "Aktif/Adv"
        else -> "Sesuai"
    }

    fun scoreToFullLabel(score: Int): String = when (score) {
        1 -> "Perlu Stimulasi"
        2 -> "Sesuai Usia"
        3 -> "Aktif / Advanced"
        else -> "Sesuai Usia"
    }
}
