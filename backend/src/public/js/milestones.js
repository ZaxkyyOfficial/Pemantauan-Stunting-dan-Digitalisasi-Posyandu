(function (root, factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) {
    module.exports = api;
  }
  if (root) {
    root.TumbuhSehatMilestones = api;
  }
}(typeof globalThis !== 'undefined' ? globalThis : this, function () {
  const DEVELOPMENT_MILESTONES = [
    {
      id: '12m',
      targetBulan: 12,
      minBulan: 0,
      maxBulan: 14,
      label: '12 Bulan (1 Tahun)',
      speech: '1-3 kata bermakna, menunjuk untuk meminta, paham perintah 1 langkah.',
      motorik: 'Berdiri sendiri, jalan merambat, menjepit benda kecil (pincer grasp), memasukkan benda ke wadah.',
    },
    {
      id: '18m',
      targetBulan: 18,
      minBulan: 15,
      maxBulan: 20,
      label: '18 Bulan (1.5 Tahun)',
      speech: '5-50 kata bermakna, menunjuk anggota tubuh, menggeleng/mengangguk.',
      motorik: 'Jalan lancar, lari kecil, naik tangga berpegangan, tumpuk 2-3 balok, coret spontan, minum dari gelas.',
    },
    {
      id: '24m',
      targetBulan: 24,
      minBulan: 21,
      maxBulan: 29,
      label: '24 Bulan (2 Tahun)',
      speech: 'Minimal 50 kosakata, kalimat 2 kata, perintah 2 langkah.',
      motorik: 'Lari stabil, tendang bola, lompat di tempat, tumpuk 4-6 balok, pakai sendok.',
    },
    {
      id: '36m',
      targetBulan: 36,
      minBulan: 30,
      maxBulan: 41,
      label: '36 Bulan (3 Tahun)',
      speech: 'Kalimat 3-4 kata, sebut nama lengkap & umur.',
      motorik: 'Lompat ke depan, naik-turun tangga bergantian kaki, ayuh sepeda roda 3, gambar garis/lingkaran, lepas pakaian.',
    },
    {
      id: '48_60m',
      targetBulan: 48,
      minBulan: 42,
      maxBulan: 72,
      label: '48-60 Bulan (4-5 Tahun)',
      speech: 'Cerita kalimat 5-8 kata, pakai kata hubung, kenal huruf/angka.',
      motorik: 'Berdiri 1 kaki, engklek, tangkap bola, menggunting, gambar orang, tulis huruf kapital.',
    },
  ];

  const RED_FLAGS = {
    speech: [
      'Tidak menunjuk (12 bln)',
      'Nol kata bermakna (18 bln)',
      'Gagal kalimat 2 kata (24 bln)',
      'Regresi / hilang kemampuan',
    ],
    motorik: [
      'Tidak bisa duduk tegak (9 bln)',
      'Tidak bisa jalan mandiri (18 bln)',
      'Tubuh terlalu kaku / lunglai',
      'Asimetris sisi tubuh',
    ],
  };

  function getMilestoneForAge(usiaBulan) {
    const parsed = Number(usiaBulan);
    const age = Number.isFinite(parsed) && parsed >= 0 ? Math.floor(parsed) : 0;
    for (let i = 0; i < DEVELOPMENT_MILESTONES.length; i++) {
      const m = DEVELOPMENT_MILESTONES[i];
      if (age <= m.maxBulan) {
        return m;
      }
    }
    return DEVELOPMENT_MILESTONES[DEVELOPMENT_MILESTONES.length - 1];
  }

  return {
    DEVELOPMENT_MILESTONES,
    RED_FLAGS,
    getMilestoneForAge,
  };
}));
