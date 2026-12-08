const bcrypt = require('bcryptjs');
const jwt = require('jsonwebtoken');
const pool = require('../config/database');
const { triggerBatchSync } = require('../services/supabaseSyncService');
const { invalidateAnalyticsCache } = require('../middleware/cacheMiddleware');
const { encryptData, decryptData } = require('../middleware/crypto');
const { mapDevelopmentalStatusToScore, upsertEvaluasiKlinis } = require('../config/migrateSchema');

const COOKIE_NAME = 'ts_token';

function parseCookies(cookieHeader = '') {
  return cookieHeader.split(';').reduce((acc, item) => {
    const [rawKey, ...rawVal] = item.trim().split('=');
    if (rawKey) {
      acc[rawKey] = decodeURIComponent(rawVal.join('='));
    }
    return acc;
  }, {});
}

const requireWebAuth = (req, res, next) => {
  const cookies = parseCookies(req.headers.cookie || '');
  const token = cookies[COOKIE_NAME] || req.query._token;

  if (!token) {
    return res.redirect('/login');
  }

  try {
    const decoded = jwt.verify(
      token,
      process.env.JWT_SECRET || 'tumbuhsehat_supersecret_key_change_me'
    );
    req.user = decoded;
    res.locals.user = decoded;
    next();
  } catch (err) {
    res.setHeader('Set-Cookie', `${COOKIE_NAME}=; HttpOnly; Path=/; Max-Age=0; SameSite=Lax`);
    return res.redirect('/login');
  }
};

const redirectIfAuthenticated = (req, res, next) => {
  const cookies = parseCookies(req.headers.cookie || '');
  const token = cookies[COOKIE_NAME];

  if (token) {
    try {
      jwt.verify(token, process.env.JWT_SECRET || 'tumbuhsehat_supersecret_key_change_me');
      return res.redirect('/dashboard');
    } catch (_) {
    }
  }
  next();
};

const getLoginPage = (req, res) => {
  res.render('login', {
    title: 'Login — TumbuhSehat Puskesmas',
    error: req.query.error || null,
    success: req.query.registered ? 'Registrasi berhasil! Silakan masuk dengan akun Anda.' : null,
  });
};

const postLoginWeb = async (req, res) => {
  try {
    const { email, password } = req.body;

    if (!email || !password) {
      return res.status(400).render('login', {
        title: 'Login — TumbuhSehat Puskesmas',
        error: 'Email dan kata sandi wajib diisi.',
        success: null,
      });
    }

    const [rows] = await pool.execute(
      `SELECT u.id, u.nama_lengkap, u.nik_nip, u.email, u.password_hash,
              u.peran_id, r.nama_peran, u.puskesmas_id, u.posyandu_id, u.status_aktif
       FROM pengguna u
       LEFT JOIN peran r ON u.peran_id = r.id
       WHERE u.email = ? OR u.nik_nip = ?
       LIMIT 1`,
      [email.trim(), email.trim()]
    );

    if (rows.length === 0) {
      return res.status(401).render('login', {
        title: 'Login — TumbuhSehat Puskesmas',
        error: 'Kredensial tidak valid. Periksa kembali email atau kata sandi Anda.',
        success: null,
      });
    }

    const user = rows[0];
    const isMatch = await bcrypt.compare(password, user.password_hash);

    if (!isMatch) {
      return res.status(401).render('login', {
        title: 'Login — TumbuhSehat Puskesmas',
        error: 'Kredensial tidak valid. Periksa kembali email atau kata sandi Anda.',
        success: null,
      });
    }

    const payload = {
      id: user.id,
      nama: user.nama_lengkap,
      nama_lengkap: user.nama_lengkap,
      email: user.email,
      peran_id: user.peran_id,
      peran: user.nama_peran || 'Petugas Gizi',
      nama_peran: user.nama_peran || 'Petugas Gizi',
      puskesmas_id: user.puskesmas_id,
      posyandu_id: user.posyandu_id,
    };

    const token = jwt.sign(
      payload,
      process.env.JWT_SECRET || 'tumbuhsehat_supersecret_key_change_me',
      { expiresIn: '24h' }
    );

    res.setHeader(
      'Set-Cookie',
      `${COOKIE_NAME}=${encodeURIComponent(token)}; HttpOnly; Path=/; Max-Age=86400; SameSite=Lax`
    );

    return res.redirect('/dashboard');
  } catch (error) {
    return res.status(500).render('login', {
      title: 'Login — TumbuhSehat Puskesmas',
      error: 'Terjadi kesalahan pada server. Silakan coba lagi.',
      success: null,
    });
  }
};

const getRegisterPage = async (req, res) => {
  try {
    const [peranList] = await pool.execute('SELECT id, nama_peran FROM peran ORDER BY id ASC');
    const [posyanduList] = await pool.execute('SELECT id, nama_posyandu FROM posyandu ORDER BY id ASC');

    res.render('register', {
      title: 'Registrasi Petugas — TumbuhSehat Puskesmas',
      error: null,
      peranList,
      posyanduList,
      formData: {},
    });
  } catch (error) {
    res.render('register', {
      title: 'Registrasi Petugas — TumbuhSehat Puskesmas',
      error: 'Gagal memuat data referensi.',
      peranList: [],
      posyanduList: [],
      formData: {},
    });
  }
};

const postRegisterWeb = async (req, res) => {
  try {
    const {
      nama_lengkap,
      nik_nip,
      email,
      peran_id,
      posyandu_id,
      password,
      confirm_password,
    } = req.body;

    const [peranList] = await pool.execute('SELECT id, nama_peran FROM peran ORDER BY id ASC');
    const [posyanduList] = await pool.execute('SELECT id, nama_posyandu FROM posyandu ORDER BY id ASC');

    if (!nama_lengkap || !nik_nip || !email || !peran_id || !password) {
      return res.status(400).render('register', {
        title: 'Registrasi Petugas — TumbuhSehat Puskesmas',
        error: 'Seluruh kolom wajib diisi.',
        peranList,
        posyanduList,
        formData: req.body,
      });
    }

    if (password.length < 6) {
      return res.status(400).render('register', {
        title: 'Registrasi Petugas — TumbuhSehat Puskesmas',
        error: 'Kata sandi minimal terdiri dari 6 karakter.',
        peranList,
        posyanduList,
        formData: req.body,
      });
    }

    if (password !== confirm_password) {
      return res.status(400).render('register', {
        title: 'Registrasi Petugas — TumbuhSehat Puskesmas',
        error: 'Konfirmasi kata sandi tidak cocok.',
        peranList,
        posyanduList,
        formData: req.body,
      });
    }

    const [existing] = await pool.execute(
      'SELECT id FROM pengguna WHERE email = ? OR nik_nip = ? LIMIT 1',
      [email.trim(), nik_nip.trim()]
    );

    if (existing.length > 0) {
      return res.status(409).render('register', {
        title: 'Registrasi Petugas — TumbuhSehat Puskesmas',
        error: 'Email atau NIK/NIP sudah terdaftar pada sistem.',
        peranList,
        posyanduList,
        formData: req.body,
      });
    }

    const salt = await bcrypt.genSalt(10);
    const passwordHash = await bcrypt.hash(password, salt);

    await pool.execute(
      `INSERT INTO pengguna (peran_id, puskesmas_id, posyandu_id, nama_lengkap, nik_nip, email, password_hash, status_aktif, synced_to_supabase)
       VALUES (?, 1, ?, ?, ?, ?, ?, TRUE, 0)`,
      [
        Number(peran_id),
        posyandu_id ? Number(posyandu_id) : null,
        nama_lengkap.trim(),
        nik_nip.trim(),
        email.trim().toLowerCase(),
        passwordHash,
      ]
    );

    triggerBatchSync();
    return res.redirect('/login?registered=1');
  } catch (error) {
    return res.status(500).render('register', {
      title: 'Registrasi Petugas — TumbuhSehat Puskesmas',
      error: 'Terjadi kesalahan saat menyimpan akun.',
      peranList: [],
      posyanduList: [],
      formData: req.body,
    });
  }
};

const logoutWeb = (req, res) => {
  res.setHeader('Set-Cookie', `${COOKIE_NAME}=; HttpOnly; Path=/; Max-Age=0; SameSite=Lax`);
  return res.redirect('/login');
};

function generatePersonalizedMenu(usiaBulan, statusStunting, statusGizi) {
  const isRisk = statusStunting === 'Stunted' || statusStunting === 'Severely Stunted' || statusGizi === 'Gizi Kurang' || statusGizi === 'Gizi Buruk';
  if (usiaBulan < 6) {
    return 'ASI Eksklusif On-Demand (8-12x sehari) + Pemantauan Menyusui Ibu';
  } else if (usiaBulan <= 8) {
    return isRisk
      ? 'Bubur Lumat Hati Ayam & Telur Puyuh Daun Kelor (350 kkal, 15.2g Protein, 3.8mg Fe) - 3x sehari'
      : 'Bubur Lumat Ikan Kembung & Wortel Kukus (280 kkal, 12.0g Protein, 2.4mg Fe) - 2-3x sehari';
  } else if (usiaBulan <= 11) {
    return isRisk
      ? 'Nasi Tim Cincang Daging Sapi, Telur & Bayam Merah + Minyak Kelapa (395 kkal, 17.0g Protein, 4.1mg Fe)'
      : 'Nasi Tim Ayam Kampung, Tahu & Labu Kuning (320 kkal, 13.5g Protein, 2.7mg Fe) - 3x sehari';
  }
  return isRisk
    ? 'Nasi Lembik Ikan Kembung, Hati Ayam & Tempe Kukus Daun Kelor (440 kkal, 19.5g Protein, 4.5mg Fe) + 2x Selingan'
    : 'Menu Keluarga Gizi Seimbang: Nasi, Ikan Laut/Telur, Tempe & Sayur Bening Bayam (380 kkal, 15.0g Protein)';
}

async function fetchSurveillanceStats(posyanduId = null) {
  const filterSql = posyanduId ? 'WHERE a.posyandu_id = ?' : '';
  const filterParams = posyanduId ? [Number(posyanduId)] : [];

  const [totalBalitaRes] = await pool.execute(
    `SELECT COUNT(*) AS count FROM anak a ${filterSql}`,
    filterParams
  );
  const totalBalita = Number(totalBalitaRes[0]?.count || 0);

  const [totalPosyanduRes] = await pool.execute('SELECT COUNT(*) AS count FROM posyandu');
  const totalPosyandu = Number(totalPosyanduRes[0]?.count || 0);

  let perangkatQuery = 'SELECT COUNT(*) AS count FROM perangkat_kader pk';
  const perangkatParams = [];
  if (posyanduId) {
    perangkatQuery += ' JOIN pengguna u ON pk.pengguna_id = u.id WHERE u.posyandu_id = ?';
    perangkatParams.push(Number(posyanduId));
  }
  const [perangkatRes] = await pool.execute(perangkatQuery, perangkatParams);
  const totalPerangkat = Number(perangkatRes[0]?.count || 0);

  const [latestRows] = await pool.execute(
    `SELECT a.id, a.nik, a.nama_lengkap, a.jenis_kelamin,
            DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
            a.status_speech, a.catatan_speech, a.status_motorik, a.catatan_motorik,
            a.rekomendasi_menu_spesifik,
            k.nama_ibu, pos.nama_posyandu, w.nama_desa,
            p.berat_badan, p.tinggi_badan,
            DATE_FORMAT(p.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
            h.zscore_bbu, h.zscore_tbu, h.zscore_bbtb,
            h.status_stunting, h.status_gizi, h.indikasi_faltering,
            (SELECT pd.pesan_peringatan FROM peringatan_dini pd WHERE pd.anak_id = a.id ORDER BY pd.id DESC LIMIT 1) AS pesan_peringatan,
            (SELECT rt.jenis_tindakan FROM rekam_tindakan_bayi rt WHERE rt.anak_id = a.id ORDER BY rt.tanggal_tindakan DESC, rt.id DESC LIMIT 1) AS tindakan_terakhir,
            (SELECT DATE_FORMAT(rt.tanggal_tindakan, '%Y-%m-%d') FROM rekam_tindakan_bayi rt WHERE rt.anak_id = a.id ORDER BY rt.tanggal_tindakan DESC, rt.id DESC LIMIT 1) AS tgl_tindakan_terakhir,
            (SELECT rt.catatan_tindak_lanjut FROM rekam_tindakan_bayi rt WHERE rt.anak_id = a.id ORDER BY rt.tanggal_tindakan DESC, rt.id DESC LIMIT 1) AS catatan_tindakan_terakhir
     FROM anak a
     LEFT JOIN keluarga k ON a.keluarga_id = k.id
     LEFT JOIN posyandu pos ON a.posyandu_id = pos.id
     LEFT JOIN wilayah w ON pos.wilayah_id = w.id
     LEFT JOIN pengukuran_antropometri p ON p.id = (
       SELECT p2.id FROM pengukuran_antropometri p2
       WHERE p2.anak_id = a.id
       ORDER BY p2.tanggal_ukur DESC, p2.id DESC LIMIT 1
     )
     LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
     ${filterSql}
     ORDER BY h.zscore_tbu ASC, a.id ASC`,
    filterParams
  );

  let stuntingCount = 0;
  let stuntedOnlyCount = 0;
  let severelyStuntedCount = 0;
  let falteringCount = 0;
  let normalCount = 0;

  const balitaBerisiko = [];

  for (const b of latestRows) {
    const isStunted = b.status_stunting === 'Stunted';
    const isSeverely = b.status_stunting === 'Severely Stunted';
    const isFalt = b.indikasi_faltering === 1;

    if (isStunted || isSeverely) {
      stuntingCount++;
      if (isSeverely) severelyStuntedCount++;
      else stuntedOnlyCount++;
    } else {
      normalCount++;
    }

    if (isFalt) {
      falteringCount++;
    }

    if (isStunted || isSeverely || isFalt) {
      const tglLahir = new Date(b.tanggal_lahir);
      const tglUkur = b.tanggal_ukur ? new Date(b.tanggal_ukur) : new Date('2026-09-25');
      const usiaBulan = Math.max(
        0,
        Math.floor((tglUkur.getTime() - tglLahir.getTime()) / (1000 * 60 * 60 * 24 * 30.4375))
      );

      balitaBerisiko.push({
        ...b,
        nik: b.nik ? decryptData(b.nik) : b.nik,
        usiaBulan,
        rekomendasi_menu: b.rekomendasi_menu_spesifik || generatePersonalizedMenu(usiaBulan, b.status_stunting, b.status_gizi),
      });
    }
  }

  const prevalensiStunting = totalBalita > 0
    ? Number(((stuntingCount / totalBalita) * 100).toFixed(2))
    : 0.0;

  let trendSql = `
    SELECT
      DATE_FORMAT(p.tanggal_ukur, '%Y-%m') AS ym,
      COALESCE(w.nama_desa, 'Desa Dringu') AS nama_desa,
      COUNT(DISTINCT p.anak_id) AS total_diukur,
      SUM(CASE WHEN h.status_stunting IN ('Stunted', 'Severely Stunted') THEN 1 ELSE 0 END) AS total_stunting
    FROM pengukuran_antropometri p
    JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
    JOIN anak a ON p.anak_id = a.id
    LEFT JOIN posyandu pos ON a.posyandu_id = pos.id
    LEFT JOIN wilayah w ON pos.wilayah_id = w.id
  `;
  const trendParams = [];
  if (posyanduId) {
    trendSql += ' WHERE a.posyandu_id = ?';
    trendParams.push(Number(posyanduId));
  }
  trendSql += ' GROUP BY ym, w.nama_desa ORDER BY ym ASC';

  const [trendRows] = await pool.execute(trendSql, trendParams);

  const monthKeys = ['2026-04', '2026-05', '2026-06', '2026-07', '2026-08', '2026-09'];
  const labels = ['Apr 2026', 'Mei 2026', 'Jun 2026', 'Jul 2026', 'Agu 2026', 'Sep 2026'];

  const desaMap = {};
  for (const r of trendRows) {
    if (!monthKeys.includes(r.ym)) continue;
    if (!desaMap[r.nama_desa]) {
      desaMap[r.nama_desa] = {};
    }
    const rate = r.total_diukur > 0
      ? Number(((r.total_stunting / r.total_diukur) * 100).toFixed(1))
      : 0;
    desaMap[r.nama_desa][r.ym] = rate;
  }

  const palette = ['#0C2E28', '#C85A32', '#4E8752', '#0369A1'];
  const chartDatasets = Object.keys(desaMap).map((desa, idx) => ({
    label: `Desa ${desa}`,
    data: monthKeys.map((m) => (desaMap[desa][m] !== undefined ? desaMap[desa][m] : 0)),
    borderColor: palette[idx % palette.length],
    backgroundColor: palette[idx % palette.length],
  }));

  if (chartDatasets.length === 0) {
    chartDatasets.push({
      label: 'Wilayah Puskesmas Dringu',
      data: labels.map(() => 0),
      borderColor: '#0C2E28',
      backgroundColor: '#0C2E28',
    });
  }

  let namaPosyandu = 'Semua Posyandu';
  let namaKecamatan = 'Kecamatan Dringu';
  if (posyanduId) {
    const [pRow] = await pool.execute(
      `SELECT pos.nama_posyandu, w.kecamatan
       FROM posyandu pos
       LEFT JOIN wilayah w ON pos.wilayah_id = w.id
       WHERE pos.id = ? LIMIT 1`,
      [Number(posyanduId)]
    );
    if (pRow.length > 0) {
      namaPosyandu = pRow[0].nama_posyandu;
      namaKecamatan = pRow[0].kecamatan ? `Kecamatan ${pRow[0].kecamatan}` : namaKecamatan;
    }
  }

  return {
    stats: {
      totalBalita,
      prevalensiStunting,
      totalFaltering: falteringCount,
      totalPerangkat,
      totalPosyandu,
    },
    nama_posyandu: namaPosyandu,
    breadcrumb: {
      puskesmas: 'Puskesmas Dringu',
      kecamatan: namaKecamatan,
      posyandu: namaPosyandu,
    },
    trend: {
      labels,
      datasets: chartDatasets,
    },
    distribusi: {
      labels: ['Normal', 'Stunted (Pendek)', 'Severely Stunted (Sangat Pendek)'],
      data: [normalCount, stuntedOnlyCount, severelyStuntedCount],
    },
    balitaBerisiko,
  };
}

const getDashboard = async (req, res) => {
  try {
    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    const selectedPosyanduId = isKader && req.user.posyandu_id
      ? req.user.posyandu_id
      : (req.query.posyandu_id || '');

    const [posyanduList] = await pool.execute('SELECT id, nama_posyandu FROM posyandu ORDER BY id ASC');
    const surveillance = await fetchSurveillanceStats(selectedPosyanduId || null);

    const [panganRows] = await pool.execute(
      `SELECT nama_bahan, kalori_per_100g AS kalori, protein_per_100g AS protein,
              zat_besi_per_100g AS zat_besi,
              CASE
                WHEN kategori = 'Protein Hewani' THEN 12000
                WHEN kategori = 'Protein Nabati' THEN 5000
                ELSE 4000
              END AS harga_estimasi
       FROM bahan_pangan_lokal
       ORDER BY protein_per_100g DESC
       LIMIT 5`
    );

    const [antreanLogs] = await pool.execute(
      `SELECT id, nama_tabel, id_referensi, aksi, status_sync
       FROM antrean_sinkronisasi
       ORDER BY id DESC
       LIMIT 5`
    );

    res.render('dashboard', {
      title: 'Dashboard Surveilans Stunting — TumbuhSehat',
      user: req.user,
      isKader,
      posyanduList,
      selectedPosyanduId,
      breadcrumb: surveillance.breadcrumb,
      stats: surveillance.stats,
      chartTrend: surveillance.trend,
      chartDistribusi: surveillance.distribusi,
      balitaBerisiko: surveillance.balitaBerisiko,
      panganList: panganRows,
      antreanLogs,
    });
  } catch (error) {
    res.status(500).send(`Gagal memuat dashboard: ${error.message}`);
  }
};

const getDashboardStatsApi = async (req, res, next) => {
  try {
    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    const posyanduId = isKader && req.user.posyandu_id
      ? req.user.posyandu_id
      : (req.query.posyandu_id || null);

    const data = await fetchSurveillanceStats(posyanduId);

    return res.status(200).json({
      sukses: true,
      ...data,
    });
  } catch (error) {
    next(error);
  }
};

const getAnakPage = async (req, res) => {
  try {
    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    const filterSql = isKader && req.user.posyandu_id ? 'WHERE a.posyandu_id = ?' : '';
    const filterParams = isKader && req.user.posyandu_id ? [req.user.posyandu_id] : [];

    const [rows] = await pool.execute(
      `SELECT a.id, a.nik, a.nama_lengkap, a.jenis_kelamin,
              DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
              a.berat_lahir, a.panjang_lahir,
              a.status_speech, a.catatan_speech, a.status_motorik, a.catatan_motorik,
              a.rekomendasi_menu_spesifik,
              k.nama_ibu, k.nama_ayah,
              pos.nama_posyandu,
              DATE_FORMAT(p.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
              p.berat_badan, p.tinggi_badan,
              h.zscore_bbu, h.zscore_tbu, h.zscore_bbtb,
              h.status_stunting, h.status_gizi, h.indikasi_faltering,
              (SELECT rt.jenis_tindakan FROM rekam_tindakan_bayi rt WHERE rt.anak_id = a.id ORDER BY rt.tanggal_tindakan DESC, rt.id DESC LIMIT 1) AS tindakan_terakhir,
              (SELECT DATE_FORMAT(rt.tanggal_tindakan, '%Y-%m-%d') FROM rekam_tindakan_bayi rt WHERE rt.anak_id = a.id ORDER BY rt.tanggal_tindakan DESC, rt.id DESC LIMIT 1) AS tgl_tindakan_terakhir
       FROM anak a
       LEFT JOIN keluarga k ON a.keluarga_id = k.id
       LEFT JOIN posyandu pos ON a.posyandu_id = pos.id
       LEFT JOIN pengukuran_antropometri p ON p.id = (
         SELECT p2.id FROM pengukuran_antropometri p2
         WHERE p2.anak_id = a.id
         ORDER BY p2.tanggal_ukur DESC, p2.id DESC LIMIT 1
       )
       LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
       ${filterSql}
       ORDER BY a.id DESC`,
      filterParams
    );

    const anakList = rows.map((a) => {
      const tglLahir = new Date(a.tanggal_lahir);
      const tglRef = a.tanggal_ukur ? new Date(a.tanggal_ukur) : new Date('2026-09-25');
      const usiaBulan = Math.max(
        0,
        Math.floor((tglRef.getTime() - tglLahir.getTime()) / (1000 * 60 * 60 * 24 * 30.4375))
      );
      return {
        ...a,
        nik: a.nik ? decryptData(a.nik) : a.nik,
        usiaBulan,
        rekomendasi_menu: a.rekomendasi_menu_spesifik || generatePersonalizedMenu(usiaBulan, a.status_stunting, a.status_gizi),
      };
    });

    res.render('anak', {
      title: 'Data Sasaran Balita — TumbuhSehat',
      user: req.user,
      anakList,
      successMessage: req.query.added ? 'Data sasaran balita baru berhasil ditambahkan.' : null,
    });
  } catch (error) {
    res.status(500).send(`Gagal memuat halaman data balita: ${error.message}`);
  }
};

const postTambahAnakWeb = async (req, res) => {
  const connection = await pool.getConnection();
  try {
    await connection.beginTransaction();

    const {
      nama_lengkap,
      nik: rawNik,
      jenis_kelamin,
      tanggal_lahir,
      berat_lahir,
      panjang_lahir,
      nama_ibu,
      nama_ayah,
      no_kk: rawNoKk,
      no_telepon,
      alamat_domisili,
    } = req.body;

    const nik = rawNik ? decryptData(rawNik.trim()) : null;
    const encryptedNik = nik ? encryptData(nik) : null;
    const noKkClean = rawNoKk && rawNoKk.trim() ? decryptData(rawNoKk.trim()) : `KK-${Date.now()}`;
    const encryptedNoKk = encryptData(noKkClean);
    const fotoProfil = req.file ? `/public/uploads/foto-balita/${req.file.filename}` : null;

    let keluargaId = null;
    const [existingKel] = await connection.execute(
      'SELECT id FROM keluarga WHERE no_kk IN (?, ?) LIMIT 1',
      [noKkClean, encryptedNoKk]
    );

    if (existingKel.length > 0) {
      keluargaId = existingKel[0].id;
    } else {
      const [insKel] = await connection.execute(
        `INSERT INTO keluarga (no_kk, nama_ayah, nama_ibu, no_telepon, alamat_domisili, wilayah_id, synced_to_supabase)
         VALUES (?, ?, ?, ?, ?, 1, 0)`,
        [
          encryptedNoKk,
          nama_ayah || null,
          nama_ibu || 'Ibu Balita',
          no_telepon || null,
          alamat_domisili || 'Kecamatan Dringu',
        ]
      );
      keluargaId = insKel.insertId;
    }

    const posyanduId = (req.user && req.user.posyandu_id) ? req.user.posyandu_id : 1;

    await connection.execute(
      `INSERT INTO anak
         (keluarga_id, posyandu_id, nik, nama_lengkap, jenis_kelamin, tanggal_lahir, berat_lahir, panjang_lahir, foto_profil, synced_to_supabase)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0)`,
      [
        keluargaId,
        posyanduId,
        encryptedNik,
        nama_lengkap.trim(),
        (jenis_kelamin || 'L').toUpperCase(),
        tanggal_lahir,
        berat_lahir ? parseFloat(berat_lahir) : null,
        panjang_lahir ? parseFloat(panjang_lahir) : null,
        fotoProfil,
      ]
    );

    await connection.commit();
    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.redirect('/anak-web?added=1');
  } catch (error) {
    await connection.rollback();
    return res.redirect('/anak-web');
  } finally {
    connection.release();
  }
};

const getMpasiPage = async (req, res) => {
  try {
    const [resepRows] = await pool.execute(
      `SELECT r.id, r.nama_resep, r.kelompok_usia_bulan, r.total_kalori,
              r.total_protein, r.total_zat_besi, r.total_seng,
              r.cara_pembuatan, r.estimasi_biaya,
              GROUP_CONCAT(CONCAT(b.nama_bahan, ' (', ROUND(kr.berat_gram), 'g)') SEPARATOR ', ') AS bahan_list
       FROM resep_mpasi r
       LEFT JOIN komposisi_resep kr ON kr.resep_id = r.id
       LEFT JOIN bahan_pangan_lokal b ON kr.bahan_id = b.id
       GROUP BY r.id
       ORDER BY r.id DESC`
    );

    const [bahanPanganList] = await pool.execute(
      `SELECT id, nama_bahan, kategori, kalori_per_100g, protein_per_100g, zat_besi_per_100g, harga_estimasi
       FROM bahan_pangan_lokal
       ORDER BY nama_bahan ASC`
    );

    res.render('mpasi', {
      title: 'Katalog Menu MPASI Pangan Lokal — TumbuhSehat',
      user: req.user,
      resepList: resepRows,
      bahanPanganList,
      successMessage: req.query.added ? 'Formula Resep MPASI Pangan Lokal baru berhasil disimpan ke database.' : null,
    });
  } catch (error) {
    res.status(500).send(`Gagal memuat halaman MPASI: ${error.message}`);
  }
};

const postTambahResepMpasi = async (req, res, next) => {
  const connection = await pool.getConnection();
  try {
    await connection.beginTransaction();

    const {
      nama_resep,
      kelompok_usia_bulan = '6-8',
      cara_pembuatan = '',
      total_kalori = 200,
      total_protein = 15.0,
      total_zat_besi = 3.5,
      total_seng = 2.0,
      estimasi_biaya = 6500,
      komposisi,
      bahan_nama,
      bahan_berat,
    } = req.body;

    if (!nama_resep || !String(nama_resep).trim()) {
      await connection.rollback();
      if (req.originalUrl.startsWith('/api/')) {
        return res.status(400).json({ sukses: false, pesan: 'Nama resep MPASI wajib diisi.' });
      }
      return res.redirect('/mpasi-web');
    }

    const [insResep] = await connection.execute(
      `INSERT INTO resep_mpasi
         (nama_resep, kelompok_usia_bulan, cara_pembuatan, total_kalori, total_protein, total_zat_besi, total_seng, estimasi_biaya, synced_to_supabase)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0)`,
      [
        String(nama_resep).trim(),
        String(kelompok_usia_bulan).trim(),
        String(cara_pembuatan).trim() || 'Olahan pangan lokal kaya protein hewani sesuai standar PMBA Kemenkes RI.',
        parseFloat(total_kalori) || 200,
        parseFloat(total_protein) || 15.0,
        parseFloat(total_zat_besi) || 3.5,
        parseFloat(total_seng) || 2.0,
        parseFloat(estimasi_biaya) || 6500,
      ]
    );
    const resepId = insResep.insertId;

    let items = [];
    if (Array.isArray(komposisi)) {
      items = komposisi;
    } else if (bahan_nama) {
      const names = Array.isArray(bahan_nama) ? bahan_nama : [bahan_nama];
      const weights = Array.isArray(bahan_berat) ? bahan_berat : [bahan_berat];
      items = names.map((nm, i) => ({
        nama_bahan: nm,
        berat_gram: parseFloat(weights[i]) || 30,
      }));
    }

    for (const item of items) {
      const namaBahanClean = item.nama_bahan ? String(item.nama_bahan).trim() : '';
      const beratGram = parseFloat(item.berat_gram || item.takaran_gram) || 30;
      let bahanId = item.bahan_id ? Number(item.bahan_id) : null;

      if (!bahanId && namaBahanClean) {
        const [existBahan] = await connection.execute(
          'SELECT id FROM bahan_pangan_lokal WHERE LOWER(nama_bahan) = LOWER(?) LIMIT 1',
          [namaBahanClean]
        );
        if (existBahan.length > 0) {
          bahanId = existBahan[0].id;
        } else {
          const [insBahan] = await connection.execute(
            `INSERT INTO bahan_pangan_lokal
               (nama_bahan, kategori, kalori, protein, zat_besi, kalori_per_100g, protein_per_100g, zat_besi_per_100g, seng_per_100g, harga_estimasi, synced_to_supabase)
             VALUES (?, 'Protein Hewani & Lokal', 130, 16.5, 3.2, 130.00, 16.50, 3.20, 1.80, 5000.00, 0)`,
            [namaBahanClean]
          );
          bahanId = insBahan.insertId;
        }
      }

      if (bahanId) {
        await connection.execute(
          `INSERT INTO komposisi_resep (resep_id, bahan_id, takaran_gram, berat_gram, synced_to_supabase)
           VALUES (?, ?, ?, ?, 0)`,
          [resepId, bahanId, beratGram, beratGram]
        );
      }
    }

    await connection.commit();
    await invalidateAnalyticsCache();
    triggerBatchSync();

    if (req.originalUrl.startsWith('/api/')) {
      return res.status(201).json({
        sukses: true,
        pesan: 'Resep MPASI Pangan Lokal berhasil ditambahkan ke database.',
        data: { id: resepId, nama_resep: String(nama_resep).trim() },
      });
    }
    return res.redirect('/mpasi-web?added=1');
  } catch (error) {
    await connection.rollback();
    if (req.originalUrl.startsWith('/api/')) {
      return next(error);
    }
    return res.redirect('/mpasi-web');
  } finally {
    connection.release();
  }
};

const getSyncPage = async (req, res) => {
  try {
    const [syncLogs] = await pool.execute(
      `SELECT id, perangkat_id, nama_tabel, id_referensi, aksi, data_json, status_sync,
              DATE_FORMAT(waktu_buat, '%Y-%m-%d %H:%i:%s') AS waktu_buat,
              DATE_FORMAT(waktu_sync, '%Y-%m-%d %H:%i:%s') AS waktu_sync
       FROM antrean_sinkronisasi
       ORDER BY id DESC
       LIMIT 50`
    );

    const [perangkatList] = await pool.execute(
      `SELECT pk.id, pk.kode_perangkat,
              DATE_FORMAT(pk.terakhir_sinkronisasi, '%Y-%m-%d %H:%i:%s') AS waktu_sync,
              pos.nama_posyandu
       FROM perangkat_kader pk
       LEFT JOIN pengguna u ON pk.pengguna_id = u.id
       LEFT JOIN posyandu pos ON u.posyandu_id = pos.id
       ORDER BY pk.terakhir_sinkronisasi DESC`
    );

    res.render('sync_log', {
      title: 'Validasi Sinkronisasi Offline-First — TumbuhSehat',
      user: req.user,
      syncLogs,
      perangkatList,
    });
  } catch (error) {
    res.status(500).send(`Gagal memuat halaman sinkronisasi: ${error.message}`);
  }
};

const getLaporanPage = async (req, res) => {
  try {
    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    const selectedPosyanduId = isKader && req.user.posyandu_id
      ? req.user.posyandu_id
      : (req.query.posyandu_id || '');
    const selectedPeriode = req.query.periode || '2026-09';
    const selectedKategori = req.query.kategori || 'semua';

    const [posyanduList] = await pool.execute('SELECT id, nama_posyandu FROM posyandu ORDER BY id ASC');

    let whereConditions = [];
    let params = [];

    if (selectedPosyanduId) {
      whereConditions.push('a.posyandu_id = ?');
      params.push(selectedPosyanduId);
    }

    if (selectedKategori === 'stunting') {
      whereConditions.push("h.status_stunting IN ('Stunted', 'Severely Stunted')");
    } else if (selectedKategori === 'faltering') {
      whereConditions.push('h.indikasi_faltering = 1');
    }

    const whereSql = whereConditions.length > 0 ? 'WHERE ' + whereConditions.join(' AND ') : '';

    const [rows] = await pool.execute(
      `SELECT a.id, a.nik, a.nama_lengkap, a.jenis_kelamin,
              DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
              pos.nama_posyandu,
              DATE_FORMAT(p.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
              p.berat_badan, p.tinggi_badan,
              h.zscore_bbu, h.zscore_tbu, h.zscore_bbtb,
              h.status_stunting, h.status_gizi, h.indikasi_faltering
       FROM anak a
       LEFT JOIN posyandu pos ON a.posyandu_id = pos.id
       LEFT JOIN pengukuran_antropometri p ON p.id = (
         SELECT p2.id FROM pengukuran_antropometri p2
         WHERE p2.anak_id = a.id AND p2.tanggal_ukur <= LAST_DAY(?)
         ORDER BY p2.tanggal_ukur DESC, p2.id DESC LIMIT 1
       )
       LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
       ${whereSql}
       ORDER BY pos.nama_posyandu ASC, a.nama_lengkap ASC`,
      [`${selectedPeriode}-01`, ...params]
    );

    const previewList = rows.slice(0, 10).map((b) => {
      const nikStr = (b.nik ? decryptData(b.nik) : null) || '3513000000000000';
      const nikMasked = nikStr.length >= 12
        ? `${nikStr.slice(0, 4)}••••••••${nikStr.slice(-4)}`
        : nikStr;

      const tglLahir = new Date(b.tanggal_lahir);
      const tglUkur = b.tanggal_ukur ? new Date(b.tanggal_ukur) : new Date(`${selectedPeriode}-25`);
      const usiaBulan = Math.max(
        0,
        Math.floor((tglUkur.getTime() - tglLahir.getTime()) / (1000 * 60 * 60 * 24 * 30.4375))
      );

      let intervensiGizi = 'Pemantauan Rutin';
      let intervensiBadge = 'badge-normal';

      if (b.status_stunting === 'Severely Stunted') {
        intervensiGizi = 'Rujukan Puskesmas & PMT 90 Hari';
        intervensiBadge = 'badge-severely';
      } else if (b.status_stunting === 'Stunted') {
        intervensiGizi = 'MPASI Protein Hewani Tinggi';
        intervensiBadge = 'badge-stunted';
      } else if (b.indikasi_faltering === 1) {
        intervensiGizi = 'Konseling Gizi (Faltering T/2T)';
        intervensiBadge = 'badge-faltering';
      }

      return {
        ...b,
        nikMasked,
        usiaBulan,
        intervensiGizi,
        intervensiBadge,
      };
    });

    res.render('laporan', {
      title: 'Pusat Ekspor Laporan e-PPGBM — TumbuhSehat',
      user: req.user,
      isKader,
      posyanduList,
      selectedPosyanduId,
      selectedPeriode,
      selectedKategori,
      totalMatch: rows.length,
      previewList,
    });
  } catch (error) {
    res.status(500).send(`Gagal memuat halaman laporan: ${error.message}`);
  }
};

function computeAgeMonths(tanggalLahir, tanggalRef) {
  const tglLahir = new Date(tanggalLahir);
  const tglRef = tanggalRef ? new Date(tanggalRef) : new Date();
  if (Number.isNaN(tglLahir.getTime()) || Number.isNaN(tglRef.getTime())) {
    return 0;
  }
  return Math.max(
    0,
    Math.round((tglRef.getTime() - tglLahir.getTime()) / (1000 * 60 * 60 * 24 * 30.4375))
  );
}

async function fetchEvaluasiKlinisHistory(anakId, tanggalLahir) {
  const [rows] = await pool.execute(
    `SELECT id, anak_id,
            DATE_FORMAT(tanggal_evaluasi, '%Y-%m-%d') AS tanggal_evaluasi,
            status_speech, skor_speech, catatan_speech,
            status_motorik, skor_motorik, catatan_motorik,
            petugas_pelaksana
     FROM evaluasi_klinis
     WHERE anak_id = ?
     ORDER BY tanggal_evaluasi ASC, id ASC`,
    [anakId]
  );

  return rows.map((row) => ({
    ...row,
    usia_bulan: computeAgeMonths(tanggalLahir, row.tanggal_evaluasi),
    skor_speech: Number(row.skor_speech || mapDevelopmentalStatusToScore(row.status_speech)),
    skor_motorik: Number(row.skor_motorik || mapDevelopmentalStatusToScore(row.status_motorik)),
  }));
}

const getHistoryMotorikSpeechApi = async (req, res, next) => {
  try {
    const anakId = Number(req.params.id);
    if (!anakId || anakId <= 0) {
      return res.status(400).json({ sukses: false, pesan: 'ID balita tidak valid' });
    }

    const [anakRows] = await pool.execute(
      `SELECT id, nama_lengkap, DATE_FORMAT(tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir, posyandu_id
       FROM anak
       WHERE id = ?
       LIMIT 1`,
      [anakId]
    );

    if (anakRows.length === 0) {
      return res.status(404).json({ sukses: false, pesan: 'Data balita tidak ditemukan' });
    }

    const anak = anakRows[0];
    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    if (isKader && req.user.posyandu_id && anak.posyandu_id !== req.user.posyandu_id) {
      return res.status(403).json({ sukses: false, pesan: 'Akses ditolak untuk balita di luar Posyandu Anda' });
    }

    const history = await fetchEvaluasiKlinisHistory(anakId, anak.tanggal_lahir);

    return res.status(200).json({
      sukses: true,
      anak_id: anakId,
      nama_lengkap: anak.nama_lengkap,
      total: history.length,
      skala_skor: {
        1: 'Perlu Stimulasi / Delay',
        2: 'Sesuai Usia',
        3: 'Aktif / Advanced',
      },
      data: history,
    });
  } catch (error) {
    next(error);
  }
};

const getDetailLengkapBalitaApi = async (req, res, next) => {
  try {
    const anakId = Number(req.params.id);
    if (!anakId) {
      return res.status(400).json({ sukses: false, pesan: 'ID balita tidak valid' });
    }

    const [anakRows] = await pool.execute(
      `SELECT a.id, a.nik, a.nama_lengkap, a.jenis_kelamin,
              DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
              a.berat_lahir, a.panjang_lahir,
              a.status_speech, a.catatan_speech, a.status_motorik, a.catatan_motorik,
              a.rekomendasi_menu_spesifik,
              k.no_kk, k.nama_ibu, k.nama_ayah, k.no_telepon, k.alamat_domisili,
              pos.id AS posyandu_id, pos.nama_posyandu, w.nama_desa
       FROM anak a
       LEFT JOIN keluarga k ON a.keluarga_id = k.id
       LEFT JOIN posyandu pos ON a.posyandu_id = pos.id
       LEFT JOIN wilayah w ON pos.wilayah_id = w.id
       WHERE a.id = ? LIMIT 1`,
      [anakId]
    );

    if (anakRows.length === 0) {
      return res.status(404).json({ sukses: false, pesan: 'Data balita tidak ditemukan' });
    }

    const anak = anakRows[0];

    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    if (isKader && req.user.posyandu_id && anak.posyandu_id !== req.user.posyandu_id) {
      return res.status(403).json({ sukses: false, pesan: 'Akses ditolak untuk balita di luar Posyandu Anda' });
    }

    const [pengukuranRows] = await pool.execute(
      `SELECT p.id, DATE_FORMAT(p.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
              p.berat_badan, p.tinggi_badan, p.lingkar_kepala,
              h.id AS analisis_id,
              h.zscore_bbu, h.zscore_tbu, h.zscore_bbtb,
              h.status_stunting, h.status_gizi, h.indikasi_faltering
       FROM pengukuran_antropometri p
       LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
       WHERE p.anak_id = ?
       ORDER BY p.tanggal_ukur ASC, p.id ASC`,
      [anakId]
    );

    const [tindakanRows] = await pool.execute(
      `SELECT id, anak_id, jenis_tindakan,
              DATE_FORMAT(tanggal_tindakan, '%Y-%m-%d') AS tanggal_tindakan,
              petugas_pelaksana, catatan_tindak_lanjut
       FROM rekam_tindakan_bayi
       WHERE anak_id = ?
       ORDER BY tanggal_tindakan DESC, id DESC`,
      [anakId]
    );

    const [rekomendasiRows] = await pool.execute(
      `SELECT rd.id, rd.analisis_id, rd.resep_id, rd.catatan_kader,
              DATE_FORMAT(rd.tanggal_rekomendasi, '%Y-%m-%d') AS tanggal_rekomendasi,
              r.nama_resep, r.kelompok_usia_bulan, r.total_kalori, r.total_protein, r.total_zat_besi
       FROM rekomendasi_diberikan rd
       LEFT JOIN resep_mpasi r ON rd.resep_id = r.id
       LEFT JOIN hasil_analisis_gizi h ON rd.analisis_id = h.id
       LEFT JOIN pengukuran_antropometri p ON h.pengukuran_id = p.id
       WHERE rd.anak_id = ? OR p.anak_id = ?
       ORDER BY rd.tanggal_rekomendasi DESC, rd.id DESC`,
      [anakId, anakId]
    );

    const [resepCatalog] = await pool.execute(
      `SELECT r.id, r.nama_resep, r.kelompok_usia_bulan, r.total_kalori,
              r.total_protein, r.total_zat_besi, r.cara_pembuatan, r.estimasi_biaya,
              GROUP_CONCAT(CONCAT(b.nama_bahan, ' (', ROUND(kr.berat_gram), 'g)') SEPARATOR ', ') AS bahan_list
       FROM resep_mpasi r
       LEFT JOIN komposisi_resep kr ON kr.resep_id = r.id
       LEFT JOIN bahan_pangan_lokal b ON kr.bahan_id = b.id
       GROUP BY r.id
       ORDER BY r.kelompok_usia_bulan ASC, r.id DESC`
    );

    const [whoCurves] = await pool.execute(
      `SELECT indikator, bulan_usia, l_value, m_value, s_value
       FROM standar_who_zscore
       WHERE jenis_kelamin = ? AND bulan_usia <= 36
       ORDER BY indikator ASC, bulan_usia ASC`,
      [anak.jenis_kelamin]
    );

    const evaluasiHistory = await fetchEvaluasiKlinisHistory(anakId, anak.tanggal_lahir);

    const tglLahir = new Date(anak.tanggal_lahir);
    const enrichedPengukuran = pengukuranRows.map((m) => {
      const tglM = m.tanggal_ukur ? new Date(m.tanggal_ukur) : new Date();
      const usiaBulanUkur = Math.max(
        0,
        Math.round((tglM.getTime() - tglLahir.getTime()) / (1000 * 60 * 60 * 24 * 30.4375))
      );
      return {
        ...m,
        usia_bulan_ukur: usiaBulanUkur,
      };
    });

    const latestMeasure = enrichedPengukuran.length > 0 ? enrichedPengukuran[enrichedPengukuran.length - 1] : null;
    const tglRef = latestMeasure?.tanggal_ukur ? new Date(latestMeasure.tanggal_ukur) : new Date('2026-09-25');
    const usiaBulan = Math.max(
      0,
      Math.floor((tglRef.getTime() - tglLahir.getTime()) / (1000 * 60 * 60 * 24 * 30.4375))
    );

    const rekomendasiMenu = anak.rekomendasi_menu_spesifik || generatePersonalizedMenu(
      usiaBulan,
      latestMeasure?.status_stunting || 'Normal',
      latestMeasure?.status_gizi || 'Gizi Baik'
    );

    return res.status(200).json({
      sukses: true,
      data: {
        anak: {
          ...anak,
          nik: anak.nik ? decryptData(anak.nik) : anak.nik,
          no_kk: anak.no_kk ? decryptData(anak.no_kk) : anak.no_kk,
          usiaBulan,
          rekomendasi_menu: rekomendasiMenu,
        },
        pengukuran: enrichedPengukuran,
        tindakan: tindakanRows.map((t) => ({
          ...t,
          catatan_tindak_lanjut: t.catatan_tindak_lanjut ? decryptData(t.catatan_tindak_lanjut) : t.catatan_tindak_lanjut,
        })),
        rekomendasiHistory: rekomendasiRows,
        resepCatalog,
        whoCurves,
        evaluasiHistory,
      },
    });
  } catch (error) {
    next(error);
  }
};

const upsertRekomendasiMpasiApi = async (req, res, next) => {
  const connection = await pool.getConnection();
  try {
    await connection.beginTransaction();

    const anakId = Number(req.params.id);
    const {
      rekomendasi_id,
      resep_id,
      catatan_kader,
      rekomendasi_menu_spesifik,
      tanggal_rekomendasi,
    } = req.body;

    if (!anakId) {
      await connection.rollback();
      return res.status(400).json({ sukses: false, pesan: 'ID balita tidak valid.' });
    }

    const menuText = (rekomendasi_menu_spesifik || catatan_kader || '').trim();
    const tgl = tanggal_rekomendasi || new Date().toISOString().split('T')[0];
    const resepIdVal = resep_id ? Number(resep_id) : null;

    const [latestAnalisis] = await connection.execute(
      `SELECT h.id AS analisis_id
       FROM pengukuran_antropometri p
       JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
       WHERE p.anak_id = ?
       ORDER BY p.tanggal_ukur DESC, p.id DESC
       LIMIT 1`,
      [anakId]
    );
    const analisisId = latestAnalisis.length > 0 ? latestAnalisis[0].analisis_id : null;

    let savedId = rekomendasi_id ? Number(rekomendasi_id) : null;
    if (savedId) {
      await connection.execute(
        `UPDATE rekomendasi_diberikan
         SET resep_id = ?, catatan_kader = ?, tanggal_rekomendasi = ?, anak_id = ?, synced_to_supabase = 0
         WHERE id = ?`,
        [resepIdVal, menuText, tgl, anakId, savedId]
      );
    } else {
      const [ins] = await connection.execute(
        `INSERT INTO rekomendasi_diberikan
           (anak_id, analisis_id, resep_id, catatan_kader, tanggal_rekomendasi, synced_to_supabase)
         VALUES (?, ?, ?, ?, ?, 0)`,
        [anakId, analisisId, resepIdVal, menuText, tgl]
      );
      savedId = ins.insertId;
    }

    if (menuText) {
      await connection.execute(
        `UPDATE anak SET rekomendasi_menu_spesifik = ?, synced_to_supabase = 0 WHERE id = ?`,
        [menuText, anakId]
      );
    }

    await connection.commit();
    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.status(200).json({
      sukses: true,
      pesan: 'Rekomendasi menu MPASI balita berhasil disimpan ke database.',
      data: {
        id: savedId,
        anak_id: anakId,
        analisis_id: analisisId,
        resep_id: resepIdVal,
        catatan_kader: menuText,
        tanggal_rekomendasi: tgl,
      },
    });
  } catch (error) {
    await connection.rollback();
    next(error);
  } finally {
    connection.release();
  }
};

const postTambahTindakanApi = async (req, res, next) => {
  try {
    const anakId = Number(req.params.id);
    const { jenis_tindakan, tanggal_tindakan, petugas_pelaksana, catatan_tindak_lanjut } = req.body;

    if (!anakId || !jenis_tindakan) {
      return res.status(400).json({
        sukses: false,
        pesan: 'Jenis tindakan wajib diisi.',
      });
    }

    const tgl = tanggal_tindakan || new Date().toISOString().split('T')[0];
    const petugas = petugas_pelaksana || (req.user ? req.user.nama_lengkap : 'Petugas Puskesmas / Kader');
    const cleanCatatan = catatan_tindak_lanjut ? decryptData(catatan_tindak_lanjut) : null;
    const encryptedCatatan = cleanCatatan ? encryptData(cleanCatatan) : null;

    const [ins] = await pool.execute(
      `INSERT INTO rekam_tindakan_bayi
         (anak_id, jenis_tindakan, tanggal_tindakan, petugas_pelaksana, catatan_tindak_lanjut, synced_to_supabase)
       VALUES (?, ?, ?, ?, ?, 0)`,
      [anakId, jenis_tindakan.trim(), tgl, petugas, encryptedCatatan]
    );

    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.status(201).json({
      sukses: true,
      pesan: 'Rekam tindakan klinis bayi berhasil disimpan.',
      data: {
        id: ins.insertId,
        anak_id: anakId,
        jenis_tindakan,
        tanggal_tindakan: tgl,
        petugas_pelaksana: petugas,
        catatan_tindak_lanjut: cleanCatatan,
      },
    });
  } catch (error) {
    next(error);
  }
};

const postUpdatePerkembanganApi = async (req, res, next) => {
  const connection = await pool.getConnection();
  try {
    await connection.beginTransaction();

    const anakId = Number(req.params.id);
    if (!anakId || anakId <= 0) {
      await connection.rollback();
      return res.status(400).json({ sukses: false, pesan: 'ID balita tidak valid.' });
    }

    const {
      status_speech,
      catatan_speech,
      status_motorik,
      catatan_motorik,
      rekomendasi_menu_spesifik,
      tanggal_evaluasi,
      petugas_pelaksana,
    } = req.body;

    const [anakRows] = await connection.execute(
      `SELECT id, status_speech, catatan_speech, status_motorik, catatan_motorik
       FROM anak
       WHERE id = ?
       LIMIT 1`,
      [anakId]
    );

    if (anakRows.length === 0) {
      await connection.rollback();
      return res.status(404).json({ sukses: false, pesan: 'Data balita tidak ditemukan.' });
    }

    const current = anakRows[0];
    const effectiveSpeech = status_speech || current.status_speech || 'Sesuai Usia';
    const effectiveCatSpeech = catatan_speech !== undefined ? catatan_speech : current.catatan_speech;
    const effectiveMotorik = status_motorik || current.status_motorik || 'Normal / Aktif';
    const effectiveCatMotorik = catatan_motorik !== undefined ? catatan_motorik : current.catatan_motorik;

    await connection.execute(
      `UPDATE anak
       SET status_speech = COALESCE(?, status_speech),
           catatan_speech = COALESCE(?, catatan_speech),
           status_motorik = COALESCE(?, status_motorik),
           catatan_motorik = COALESCE(?, catatan_motorik),
           rekomendasi_menu_spesifik = COALESCE(?, rekomendasi_menu_spesifik),
           synced_to_supabase = 0
       WHERE id = ?`,
      [
        status_speech || null,
        catatan_speech !== undefined ? catatan_speech : null,
        status_motorik || null,
        catatan_motorik !== undefined ? catatan_motorik : null,
        rekomendasi_menu_spesifik !== undefined ? rekomendasi_menu_spesifik : null,
        anakId,
      ]
    );

    const savedEvaluasi = await upsertEvaluasiKlinis(connection, {
      anakId,
      tanggalEvaluasi: tanggal_evaluasi,
      statusSpeech: effectiveSpeech,
      catatanSpeech: effectiveCatSpeech,
      statusMotorik: effectiveMotorik,
      catatanMotorik: effectiveCatMotorik,
      petugasPelaksana: petugas_pelaksana || (req.user ? req.user.nama_lengkap : 'Petugas Puskesmas / Kader'),
    });

    await connection.commit();
    await invalidateAnalyticsCache();
    triggerBatchSync();

    return res.status(200).json({
      sukses: true,
      pesan: 'Evaluasi perkembangan bicara, motorik, dan preskripsi menu berhasil diperbarui.',
      data: {
        ...savedEvaluasi,
        anak_id: anakId,
        catatan_speech: effectiveCatSpeech,
        catatan_motorik: effectiveCatMotorik,
      },
    });
  } catch (error) {
    await connection.rollback();
    next(error);
  } finally {
    connection.release();
  }
};

const getMpasiApi = async (req, res, next) => {
  try {
    const [resepRows] = await pool.execute(
      `SELECT r.id, r.nama_resep, r.kelompok_usia_bulan, r.total_kalori,
              r.total_protein, r.total_zat_besi, r.total_seng,
              r.cara_pembuatan, r.estimasi_biaya,
              GROUP_CONCAT(CONCAT(b.nama_bahan, ' (', ROUND(kr.berat_gram), 'g)') SEPARATOR ', ') AS bahan_list
       FROM resep_mpasi r
       LEFT JOIN komposisi_resep kr ON kr.resep_id = r.id
       LEFT JOIN bahan_pangan_lokal b ON kr.bahan_id = b.id
       GROUP BY r.id
       ORDER BY r.kelompok_usia_bulan ASC, r.total_protein DESC`
    );

    return res.status(200).json({
      sukses: true,
      data: resepRows,
    });
  } catch (error) {
    next(error);
  }
};

module.exports = {
  requireWebAuth,
  webAuth: requireWebAuth,
  redirectIfAuthenticated,
  getLoginPage,
  showLogin: getLoginPage,
  postLoginWeb,
  processLogin: postLoginWeb,
  getRegisterPage,
  showRegister: getRegisterPage,
  postRegisterWeb,
  processRegister: postRegisterWeb,
  logoutWeb,
  logout: logoutWeb,
  getDashboard,
  showDashboard: getDashboard,
  getDashboardStatsApi,
  getAnakPage,
  showAnakWeb: getAnakPage,
  postTambahAnakWeb,
  processTambahAnak: postTambahAnakWeb,
  getMpasiPage,
  showMpasiWeb: getMpasiPage,
  postTambahResepMpasi,
  getSyncPage,
  showSyncWeb: getSyncPage,
  getLaporanPage,
  showLaporanWeb: getLaporanPage,
  getDetailLengkapBalitaApi,
  getBalitaDetailLengkapApi: getDetailLengkapBalitaApi,
  getHistoryMotorikSpeechApi,
  postTambahTindakanApi,
  tambahTindakanBalitaApi: postTambahTindakanApi,
  postUpdatePerkembanganApi,
  updatePerkembanganBalitaApi: postUpdatePerkembanganApi,
  upsertRekomendasiMpasiApi,
  getMpasiApi,
};
