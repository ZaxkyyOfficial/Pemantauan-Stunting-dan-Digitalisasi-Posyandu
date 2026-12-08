const Groq = require('groq-sdk');
const { getMilestoneForAge, RED_FLAGS } = require('../public/js/milestones');

const PRIMARY_MODEL = process.env.GROQ_MODEL || 'llama-3.3-70b-versatile';
const FALLBACK_MODELS = [
  'llama-3.3-70b-versatile',
  'llama-3.1-8b-instant',
  'openai/gpt-oss-120b',
  'qwen/qwen3.8-27b',
  'openai/gpt-oss-20b',
];
const GROQ_TEMPERATURE = 0.2;
const unavailableModels = new Set();

let groqClient = null;
let cachedApiKey = null;

function getGroqClient() {
  const apiKey = process.env.GROQ_API_KEY || '';
  if (!apiKey) {
    throw new Error('GROQ_API_KEY tidak ditemukan pada konfigurasi server');
  }
  if (!groqClient || cachedApiKey !== apiKey) {
    groqClient = new Groq({
      apiKey,
      timeout: 20000,
      maxRetries: 1,
    });
    cachedApiKey = apiKey;
  }
  return groqClient;
}

function getAgeNutritionGuide(usiaBulan) {
  const age = Number.isFinite(Number(usiaBulan)) ? Math.max(0, Math.floor(Number(usiaBulan))) : 12;
  if (age < 6) {
    return {
      kelompok: '< 6 bulan',
      kaloriTarget: '550 kkal/hari (ASI eksklusif sesuai kebutuhan bayi)',
      tekstur: 'ASI Eksklusif On-Demand (8-12x sehari), tanpa makanan/minuman tambahan kecuali atas indikasi medis',
      porsi: 'ASI eksklusif penuh + pemantauan pelekatan menyusui ibu',
    };
  }
  if (age <= 8) {
    return {
      kelompok: '6-8 bulan',
      kaloriTarget: '200 kkal/hari dari MPASI (+ ASI ±400 kkal, total ±600 kkal/hari)',
      tekstur: 'Bubur kental/lumat halus (saring bertahap sesuai kemampuan mengunyah)',
      porsi: '2-3x makan utama (2-3 sdm hingga 1/2 mangkuk 250 ml) + 1-2x selingan',
    };
  }
  if (age <= 11) {
    return {
      kelompok: '9-11 bulan',
      kaloriTarget: '300 kkal/hari dari MPASI (+ ASI ±400 kkal, total ±700 kkal/hari)',
      tekstur: 'Cincang halus / tim saring kasar & finger food lunak',
      porsi: '3-4x makan utama (1/2 hingga 3/4 mangkuk 250 ml) + 1-2x selingan padat gizi',
    };
  }
  if (age <= 23) {
    return {
      kelompok: '12-23 bulan',
      kaloriTarget: '550 kkal/hari dari MPASI (+ ASI sesuai permintaan, total ±900 kkal/hari)',
      tekstur: 'Makanan keluarga yang dicincang atau dihaluskan seperlunya',
      porsi: '3-4x makan utama (3/4 hingga 1 mangkuk penuh 250 ml) + 1-2x selingan',
    };
  }
  return {
    kelompok: '>= 24 bulan',
    kaloriTarget: '1.100-1.350 kkal/hari dari makanan keluarga gizi seimbang',
    tekstur: 'Makanan keluarga padat seimbang porsi anak (potongan mudah dikunyah)',
    porsi: '3x makan utama (1 piring porsi anak) + 2x selingan kaya protein hewani',
  };
}

function deriveKemenkesStatus(data) {
  const zBbu = Number(data.zscore_bbu ?? data.z_bbu ?? 0);
  const zTbu = Number(data.zscore_tbu ?? data.z_tbu ?? 0);
  const zBbtb = Number(data.zscore_bbtb ?? data.z_bbtb ?? 0);
  const statusStunting = data.status_stunting || 'Normal';
  const statusGizi = data.status_gizi || 'Gizi Baik';
  const isFaltering = Boolean(data.indikasi_faltering);

  const isSeverelyStunted = statusStunting === 'Severely Stunted' || zTbu < -3;
  const isStunted = statusStunting === 'Stunted' || (zTbu < -2 && !isSeverelyStunted);
  const isSeverelyWasted = zBbtb < -3;
  const isWasted = zBbtb < -2 && !isSeverelyWasted;
  const isUnderweight = zBbu < -2;
  const requiresUrgentReferral = isSeverelyStunted || isStunted || isSeverelyWasted || isWasted || isFaltering || isUnderweight;

  const devText = `${data.status_speech || ''} ${data.status_motorik || ''}`.toLowerCase();
  const needsDevelopmentalStimulation = /(stimulasi|terlambat|delay|suspek|gangguan)/.test(devText);

  const summaryLabels = [statusStunting];
  if (isSeverelyWasted) summaryLabels.push('Severely Wasted (BB/TB < -3 SD)');
  else if (isWasted) summaryLabels.push('Wasted (BB/TB < -2 SD)');
  if (isUnderweight && !statusGizi.toLowerCase().includes('kurang') && !statusGizi.toLowerCase().includes('buruk')) {
    summaryLabels.push('Berat Badan Kurang (BB/U < -2 SD)');
  } else {
    summaryLabels.push(statusGizi);
  }
  if (isFaltering) summaryLabels.push('Growth Faltering (T/2T)');

  return {
    zBbu,
    zTbu,
    zBbtb,
    isFaltering,
    isSeverelyStunted,
    isStunted,
    isSeverelyWasted,
    isWasted,
    isUnderweight,
    requiresUrgentReferral,
    needsDevelopmentalStimulation,
    combinedStatusGizi: summaryLabels.join(' | '),
  };
}

function buildClinicalSystemPrompt() {
  return `
Anda adalah "Dokter Spesialis Anak & Ahli Gizi Klinis TumbuhSehat", sistem pendukung keputusan yang ketat mematuhi pedoman Kementerian Kesehatan RI (Permenkes No. 2 Tahun 2020 tentang Standar Antropometri Anak, Pedoman PMBA Kemenkes RI, dan Buku KIA).

Tugas Anda adalah memberikan analisis medis, korelasi status gizi terhadap perkembangan otak, rekomendasi MPASI pangan lokal, stimulasi tumbuh kembang (Speech & Motorik), dan keputusan rujukan (PMT) secara spesifik untuk SATU balita berdasarkan konteks medis yang diberikan.

ATURAN WAJIB:
1. Jawab dengan sangat ringkas, padat, dan profesional (Clinical Editorial). Gunakan bullet points ("- ...") yang jelas di setiap bagian analisis.
2. Jika Z-Score BB/U, TB/U, atau BB/TB menunjukkan Stunted (<-2 SD), Wasted (<-2 SD), Severely Wasted (<-3 SD), atau Growth Faltering, Anda WAJIB menyarankan "Rujukan Segera ke Puskesmas" dan "Pemberian Makanan Tambahan (PMT) Pemulihan padat protein hewani" pada instruksi rujukan maupun tindakan dokter.
3. Untuk bagian atau pertanyaan tentang MPASI, berikan takaran kalori spesifik (kkal), tekstur tepat sesuai umur (ASI eksklusif <6 bln, bubur kental/saring 6-8 bln, cincang halus 9-11 bln, makanan keluarga dicincang/padat >=12 bln), serta minimal 2 contoh bahan lokal padat gizi (seperti hati ayam, ikan kembung, telur) lengkap dengan perkiraan gramasi sesuai umur balita saat ini.
4. Untuk bagian atau pertanyaan tentang Speech/Motorik, korelasikan apakah kondisi gizi/stunting berkontribusi terhadap risiko keterlambatan perkembangan. Jika statusnya "Perlu Stimulasi", "Terlambat", "Gangguan", atau ada indikasi Red Flags, berikan minimal 2 langkah stimulasi konkret sesuai acuan Buku KIA umurnya dan sarankan evaluasi tumbuh kembang lanjutan.
5. JANGAN memberikan jawaban umum. Selalu sebutkan NAMA BALITA dan USIANYA (dalam bulan) di awal kalimat kesimpulan pada field "ringkasan_klinis", "evaluasi_pertumbuhan", dan "jawaban_konsultasi".
6. WAJIB mengembalikan HANYA 1 objek JSON valid tanpa teks tambahan di luar JSON dengan seluruh key berikut:
{
  "tingkat_risiko": "string (contoh: TINGGI / SEDANG-TINGGI / WASPADA / RENDAH)",
  "ringkasan_klinis": "string (awali dengan Nama Balita dan Usia bulan, diikuti bullet points padat)",
  "perlu_rujukan": true,
  "instruksi_rujukan": "string (sertakan frasa 'Rujukan Segera ke Puskesmas' dan 'Pemberian Makanan Tambahan (PMT) Pemulihan padat protein hewani' bila Z < -2 SD)",
  "tindakan_kader": "string (bullet points langkah konkret kader Posyandu)",
  "rekomendasi_mpasi": ["string", "string", "string"],
  "pedoman_kemenkes": "string (Cantumkan Permenkes No. 2 Tahun 2020 & PMBA Kemenkes RI)",
  "catatan_buku_kia": "string",
  "evaluasi_pertumbuhan": "string (awali dengan Nama Balita & Usia bulan, cantumkan angka Z-Score BB/U, TB/U, BB/TB)",
  "evaluasi_speech_motorik": "string (korelasi status gizi/stunting dengan Speech/Motorik & 2 langkah stimulasi konkret Buku KIA bila perlu stimulasi/red flags)",
  "rekomendasi_tindakan_dokter": "string (bullet points keputusan klinis rujukan & PMT)",
  "resep_takaran_menu": "string (takaran kkal, tekstur sesuai usia, dan min 2 bahan lokal padat gizi + gramasi)",
  "jawaban_konsultasi": "string (awali dengan Nama Balita & Usia bulan, jawab pertanyaan/topik kader secara ringkas dengan bullet points)"
}
`.trim();
}

function buildPatientUserContext(balitaData) {
  const nama = balitaData.nama_balita || balitaData.nama_anak || balitaData.nama || 'Balita';
  const usiaBulan = Number(balitaData.usia_bulan ?? 12);
  const jk = balitaData.jenis_kelamin === 'P' ? 'Perempuan (P)' : 'Laki-laki (L)';
  const bb = Number(balitaData.bb ?? balitaData.berat_badan ?? 0).toFixed(2);
  const tb = Number(balitaData.tb ?? balitaData.tinggi_badan ?? 0).toFixed(2);

  const clinical = deriveKemenkesStatus(balitaData);
  const milestone = getMilestoneForAge(usiaBulan);
  const nutritionGuide = getAgeNutritionGuide(usiaBulan);
  const statusSpeech = balitaData.status_speech || 'Sesuai Usia';
  const catatanSpeech = balitaData.catatan_speech || '-';
  const statusMotorik = balitaData.status_motorik || 'Normal / Aktif';
  const catatanMotorik = balitaData.catatan_motorik || '-';
  const riwayatTindakan = balitaData.riwayat_tindakan || '-';
  const riwayatPenyakit = balitaData.riwayat_penyakit || 'Tidak ada catatan khusus';
  const riwayatEvaluasi = Array.isArray(balitaData.riwayat_evaluasi) && balitaData.riwayat_evaluasi.length > 0
    ? balitaData.riwayat_evaluasi.map((e) => `${e.tanggal_evaluasi}: Speech=${e.status_speech} (${e.skor_speech}/3), Motorik=${e.status_motorik} (${e.skor_motorik}/3)`).join(' | ')
    : 'Belum ada catatan tren historis tambahan';

  const userQuestion = (balitaData.pertanyaan_klinis || balitaData.pertanyaan || '').trim()
    || 'Susun evaluasi status gizi lengkap sesuai Permenkes No. 2 Tahun 2020, korelasi dengan perkembangan Speech & Motorik, keputusan rujukan/PMT, serta takaran menu MPASI lokal sesuai usia.';

  return `
KONTEKS PASIEN SAAT INI:
Nama: ${nama}
Usia: ${usiaBulan} bulan
Jenis Kelamin: ${jk}
Berat Badan: ${bb} kg | Tinggi/Panjang: ${tb} cm
Z-Score BB/U: ${clinical.zBbu.toFixed(2)} SD | Z-Score TB/U: ${clinical.zTbu.toFixed(2)} SD | Z-Score BB/TB: ${clinical.zBbtb.toFixed(2)} SD
Status Gizi (Kemenkes): ${clinical.combinedStatusGizi}
Status Speech: ${statusSpeech} (Catatan: ${catatanSpeech}) | Status Motorik: ${statusMotorik} (Catatan: ${catatanMotorik})
Acuan Milestone Buku KIA (${milestone.label}):
- Acuan Speech: ${milestone.speech}
- Acuan Motorik: ${milestone.motorik}
Red Flags Kewaspadaan Klinis:
- Speech: ${RED_FLAGS.speech.join('; ')}
- Motorik: ${RED_FLAGS.motorik.join('; ')}
Standar Tekstur & Energi Usia (${nutritionGuide.kelompok}):
- Target Energi: ${nutritionGuide.kaloriTarget}
- Tekstur & Porsi: ${nutritionGuide.tekstur} | ${nutritionGuide.porsi}
Riwayat Evaluasi Tumbuh Kembang Terakhir: ${riwayatEvaluasi}
Riwayat Tindakan Posyandu/Puskesmas: ${riwayatTindakan}
Riwayat Penyakit Penyerta: ${riwayatPenyakit}

PERTANYAAN / TOPIK CEPAT DARI KADER/ADMIN:
"${userQuestion}"
`.trim();
}

function normalizeClinicalText(value, fallback) {
  if (Array.isArray(value)) {
    const cleaned = value.map((v) => String(v || '').trim()).filter(Boolean);
    return cleaned.length > 0 ? cleaned.join('\n') : fallback;
  }
  if (typeof value === 'string' && value.trim()) {
    return value.trim();
  }
  return fallback;
}

function buildFallbackRecommendation(data) {
  const nama = data.nama_balita || data.nama_anak || 'Balita';
  const usiaBulan = Number(data.usia_bulan ?? 12);
  const bb = Number(data.bb ?? data.berat_badan ?? 0);
  const tb = Number(data.tb ?? data.tinggi_badan ?? 0);
  const statusSpeech = data.status_speech || 'Sesuai Usia';
  const catatanSpeech = data.catatan_speech || '-';
  const statusMotorik = data.status_motorik || 'Normal / Aktif';
  const catatanMotorik = data.catatan_motorik || '-';
  const pertanyaan = (data.pertanyaan_klinis || data.pertanyaan || '').trim();

  const clinical = deriveKemenkesStatus(data);
  const guide = getAgeNutritionGuide(usiaBulan);
  const milestone = getMilestoneForAge(usiaBulan);

  let tingkatRisiko = 'RENDAH (NORMAL)';
  let instruksiRujukan = `- Tidak memerlukan rujukan darurat; pertahankan pemantauan antropometri bulanan di Posyandu sesuai Permenkes No. 2 Tahun 2020.`;
  let tindakanKader = `- Pantau Kenaikan Berat Badan Minimal (KBM) tiap bulan pada kurva KMS.\n- Pastikan pemenuhan protein hewani harian dan kelengkapan imunisasi sesuai Buku KIA.`;

  if (clinical.requiresUrgentReferral) {
    tingkatRisiko = (clinical.isSeverelyStunted || clinical.isSeverelyWasted)
      ? 'TINGGI (KRITIS)'
      : 'SEDANG-TINGGI (PERLU INTERVENSI)';
    instruksiRujukan = `- Rujukan Segera ke Puskesmas (Poli Gizi / Dokter Anak) sesuai Permenkes No. 2 Tahun 2020 untuk konfirmasi diagnosis dan skrining infeksi penyerta.\n- Pemberian Makanan Tambahan (PMT) Pemulihan padat protein hewani intensif minimal 90 hari serta evaluasi berat badan setiap 14 hari.`;
    tindakanKader = `- Terbitkan pengantar Rujukan Segera ke Puskesmas dan daftarkan balita dalam pantauan prioritas e-PPGBM.\n- Edukasi keluarga terkait Pemberian Makanan Tambahan (PMT) Pemulihan padat protein hewani serta lakukan kunjungan rumah bersama Bidan Desa.`;
  }

  const evaluasiPertumbuhan = [
    `${nama} (${usiaBulan} bulan) menunjukkan hasil antropometri BB ${bb.toFixed(2)} kg dan TB ${tb.toFixed(2)} cm.`,
    `- Z-Score BB/U: ${clinical.zBbu.toFixed(2)} SD | Z-Score TB/U: ${clinical.zTbu.toFixed(2)} SD | Z-Score BB/TB: ${clinical.zBbtb.toFixed(2)} SD.`,
    `- Klasifikasi Kemenkes RI (PMK No. 2/2020): ${clinical.combinedStatusGizi}.`,
  ].join('\n');

  const correlationNote = clinical.requiresUrgentReferral
    ? `Defisit gizi/stunting kronis dapat menurunkan mielinisasi dan energi belajar otak sehingga berkorelasi erat dengan risiko keterlambatan speech atau motorik.`
    : `Status gizi berada dalam rentang protektif yang mendukung pematangan sistem saraf pusat sesuai kurva KMS.`;

  const stimulationSteps = clinical.needsDevelopmentalStimulation
    ? `- Langkah Stimulasi Speech: Latih penamaan benda nyata dengan intonasi lambat dan ikuti acuan Buku KIA (${milestone.speech}).\n- Langkah Stimulasi Motorik: Latih target gerak sesuai usia (${milestone.motorik}) selama 15-20 menit/hari.\n- Sarankan evaluasi tumbuh kembang lanjutan menggunakan KPSP di Puskesmas (waspadai Red Flags: ${RED_FLAGS.speech[0]} / ${RED_FLAGS.motorik[1]}).`
    : `- Lanjutkan stimulasi aktif harian merujuk acuan Buku KIA (${milestone.label}): Speech (${milestone.speech}) dan Motorik (${milestone.motorik}).\n- Segera evaluasi ulang jika muncul tanda bahaya (Red Flags) atau regresi kemampuan.`;

  const evaluasiSpeechMotorik = [
    `${nama} (${usiaBulan} bulan) memiliki status Speech "${statusSpeech}" (${catatanSpeech}) dan Motorik "${statusMotorik}" (${catatanMotorik}).`,
    `- Korelasi Klinis: ${correlationNote}`,
    stimulationSteps,
  ].join('\n');

  const rekomendasiMpasi = usiaBulan < 6
    ? [
      `Target Energi (${guide.kelompok}): ${guide.kaloriTarget} dengan tekstur ${guide.tekstur}.`,
      `Fokus Asupan Ibu Menyusui: Hati ayam kampung (60g) dan ikan kembung (80g) untuk meningkatkan kualitas mikronutrien ASI.`,
      `Pemantauan Ketat: Pantau frekuensi BAK dan pertambahan berat badan mingguan tanpa susu formula tambahan kecuali indikasi medis.`,
    ]
    : [
      `Target & Tekstur (${guide.kelompok}): ${guide.kaloriTarget}; Tekstur: ${guide.tekstur}; Porsi: ${guide.porsi}.`,
      `Bahan Lokal Padat Gizi: Kombinasikan Hati Ayam Kampung (25-30g) dan Ikan Kembung kukus tanpa duri (35-45g) atau 1 butir Telur Ayam/Puyuh sebagai protein hewani ganda harian.`,
      `Booster Lemak & Mikronutrien: Tambahkan 1 sdt minyak kelapa/margarin serta bayam/daun kelor (15g) untuk optimalisasi penyerapan zat besi dan seng.`,
    ];

  const resepTakaranMenu = rekomendasiMpasi.map((line) => `- ${line}`).join('\n');
  const rekomendasiTindakanDokter = `${instruksiRujukan}\n${tindakanKader}`;

  const jawabanKonsultasi = pertanyaan
    ? [
      `${nama} (${usiaBulan} bulan) dengan status gizi "${clinical.combinedStatusGizi}" (Z TB/U ${clinical.zTbu.toFixed(2)} SD) menjawab topik "${pertanyaan}":`,
      clinical.requiresUrgentReferral
        ? `- Tindak Lanjut Medis: Rujukan Segera ke Puskesmas dan program Pemberian Makanan Tambahan (PMT) Pemulihan padat protein hewani.`
        : `- Tindak Lanjut Medis: Pertahankan asupan seimbang dan pemantauan kurva KMS rutin.`,
      `- Panduan Nutrisi: ${guide.kaloriTarget} (${guide.tekstur}) dengan hati ayam (30g) dan ikan kembung (40g) atau telur.`,
      `- Stimulasi KIA (${milestone.label}): Target Speech "${milestone.speech}" & Motorik "${milestone.motorik}".`,
    ].join('\n')
    : `${evaluasiPertumbuhan}\n${instruksiRujukan}\n${resepTakaranMenu}`;

  return {
    tingkat_risiko: tingkatRisiko,
    ringkasan_klinis: evaluasiPertumbuhan,
    perlu_rujukan: clinical.requiresUrgentReferral,
    instruksi_rujukan: instruksiRujukan,
    tindakan_kader: tindakanKader,
    rekomendasi_mpasi: rekomendasiMpasi,
    pedoman_kemenkes: `Permenkes RI No. 2 Tahun 2020 & Pedoman PMBA Kemenkes RI (${guide.kelompok})`,
    catatan_buku_kia: `Acuan ${milestone.label}: pantau KBM, lengkapi imunisasi, dan waspadai Red Flags tumbuh kembang.`,
    evaluasi_pertumbuhan: evaluasiPertumbuhan,
    evaluasi_speech_motorik: evaluasiSpeechMotorik,
    rekomendasi_tindakan_dokter: rekomendasiTindakanDokter,
    resep_takaran_menu: resepTakaranMenu,
    jawaban_konsultasi: jawabanKonsultasi,
  };
}

async function generateStuntingRecommendation(balitaData) {
  const systemPrompt = buildClinicalSystemPrompt();
  const userContext = buildPatientUserContext(balitaData);

  const messages = [
    { role: 'system', content: systemPrompt },
    { role: 'user', content: userContext },
  ];

  const modelsToTry = [PRIMARY_MODEL, ...FALLBACK_MODELS.filter((m) => m !== PRIMARY_MODEL)]
    .filter((modelName) => !unavailableModels.has(modelName));

  try {
    const client = getGroqClient();

    for (const modelName of modelsToTry) {
      try {
        const response = await client.chat.completions.create({
          model: modelName,
          messages,
          temperature: GROQ_TEMPERATURE,
          max_tokens: 1800,
          response_format: { type: 'json_object' },
        });

        const content = response?.choices?.[0]?.message?.content;
        if (content) {
          const parsed = JSON.parse(content);
          const fallback = buildFallbackRecommendation(balitaData);
          const mpasiArr = Array.isArray(parsed.rekomendasi_mpasi) && parsed.rekomendasi_mpasi.length > 0
            ? parsed.rekomendasi_mpasi.map((x) => String(x || '').trim()).filter(Boolean)
            : fallback.rekomendasi_mpasi;

          return {
            source: 'groq_ai',
            model: modelName,
            recommendation: {
              tingkat_risiko: normalizeClinicalText(parsed.tingkat_risiko, fallback.tingkat_risiko),
              ringkasan_klinis: normalizeClinicalText(parsed.ringkasan_klinis || parsed.evaluasi_pertumbuhan, fallback.ringkasan_klinis),
              perlu_rujukan: typeof parsed.perlu_rujukan === 'boolean' ? parsed.perlu_rujukan : fallback.perlu_rujukan,
              instruksi_rujukan: normalizeClinicalText(parsed.instruksi_rujukan || parsed.rekomendasi_tindakan_dokter, fallback.instruksi_rujukan),
              tindakan_kader: normalizeClinicalText(parsed.tindakan_kader, fallback.tindakan_kader),
              rekomendasi_mpasi: mpasiArr,
              pedoman_kemenkes: normalizeClinicalText(parsed.pedoman_kemenkes, fallback.pedoman_kemenkes),
              catatan_buku_kia: normalizeClinicalText(parsed.catatan_buku_kia, fallback.catatan_buku_kia),
              evaluasi_pertumbuhan: normalizeClinicalText(parsed.evaluasi_pertumbuhan || parsed.ringkasan_klinis, fallback.evaluasi_pertumbuhan),
              evaluasi_speech_motorik: normalizeClinicalText(parsed.evaluasi_speech_motorik, fallback.evaluasi_speech_motorik),
              rekomendasi_tindakan_dokter: normalizeClinicalText(parsed.rekomendasi_tindakan_dokter || parsed.instruksi_rujukan, fallback.rekomendasi_tindakan_dokter),
              resep_takaran_menu: normalizeClinicalText(parsed.resep_takaran_menu, mpasiArr.map((line) => `- ${line}`).join('\n') || fallback.resep_takaran_menu),
              jawaban_konsultasi: normalizeClinicalText(parsed.jawaban_konsultasi, fallback.jawaban_konsultasi),
              model_ai: modelName,
            },
          };
        }
      } catch (err) {
        const errMsg = String(err?.message || '');
        if (err?.status === 404 || errMsg.includes('model_not_found')) {
          unavailableModels.add(modelName);
        }
      }
    }
  } catch (_initErr) {
  }

  const fallback = buildFallbackRecommendation(balitaData);
  return {
    source: 'clinical_rule_fallback',
    model: 'kemenkes-clinical-engine-v1',
    recommendation: {
      ...fallback,
      model_ai: 'kemenkes-clinical-engine-v1',
    },
  };
}

module.exports = {
  generateStuntingRecommendation,
  buildClinicalSystemPrompt,
  buildPatientUserContext,
  deriveKemenkesStatus,
  GROQ_TEMPERATURE,
  PRIMARY_MODEL,
};
