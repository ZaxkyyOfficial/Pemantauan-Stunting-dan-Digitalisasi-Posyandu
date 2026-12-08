package com.tumbuhsehat.posyandu

import com.tumbuhsehat.posyandu.domain.DevelopmentalScoreMapper
import org.junit.Assert.assertEquals
import org.junit.Test

class DevelopmentalScoreMapperTest {

    @Test
    fun mapsRiskAndDelayStatusesToScoreOne() {
        assertEquals(1, DevelopmentalScoreMapper.statusToScore("Perlu Stimulasi"))
        assertEquals(1, DevelopmentalScoreMapper.statusToScore("Terlambat / Suspek Speech Delay"))
        assertEquals(1, DevelopmentalScoreMapper.statusToScore("Gangguan Motorik"))
        assertEquals(1, DevelopmentalScoreMapper.statusToScore("Delay/Perlu Stimulasi"))
    }

    @Test
    fun mapsAgeAppropriateAndDefaultStatusesToScoreTwo() {
        assertEquals(2, DevelopmentalScoreMapper.statusToScore("Sesuai Usia"))
        assertEquals(2, DevelopmentalScoreMapper.statusToScore("Normal"))
        assertEquals(2, DevelopmentalScoreMapper.statusToScore(null))
        assertEquals(2, DevelopmentalScoreMapper.statusToScore(""))
    }

    @Test
    fun mapsActiveAndAdvancedStatusesToScoreThree() {
        assertEquals(3, DevelopmentalScoreMapper.statusToScore("Aktif / Advanced"))
        assertEquals(3, DevelopmentalScoreMapper.statusToScore("Normal / Aktif"))
        assertEquals(3, DevelopmentalScoreMapper.statusToScore("Di Atas Rata-rata"))
    }

    @Test
    fun riskKeywordsTakePrecedenceOverPositiveKeywords() {
        assertEquals(1, DevelopmentalScoreMapper.statusToScore("Perlu Stimulasi Aktif"))
    }
}
