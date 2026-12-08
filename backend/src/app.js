const path = require('path');
require('dotenv').config({ path: path.join(__dirname, '..', '.env') });
require('express-async-errors');

const express = require('express');
const cors = require('cors');
const morgan = require('morgan');
const cookieParser = require('cookie-parser');

const errorHandler = require('./middleware/errorHandler');
const { authLimiter, apiLimiter } = require('./middleware/rateLimiter');
const { authenticate, optionalAuthenticate } = require('./middleware/authMiddleware');
const compressionMiddleware = require('./middleware/compressionMiddleware');
const { cacheMiddleware } = require('./middleware/cacheMiddleware');
const { uploadFotoBalita, uploadBerkasEppgbm } = require('./middleware/uploadMiddleware');
const { decryptRequestPayload } = require('./middleware/crypto');

const authRoutes = require('./routes/authRoutes');
const balitaRoutes = require('./routes/balitaRoutes');
const pengukuranRoutes = require('./routes/pengukuranRoutes');
const syncRoutes = require('./routes/syncRoutes');
const laporanRoutes = require('./routes/laporanRoutes');
const benchmarkRoutes = require('./routes/benchmarkRoutes');
const aiRoutes = require('./routes/aiRoutes');
const webController = require('./controllers/webController');
const balitaController = require('./controllers/balitaController');
const laporanController = require('./controllers/laporanController');

const app = express();

app.use(compressionMiddleware);

app.use(cors({
  origin: '*',
  methods: ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS'],
  allowedHeaders: ['Content-Type', 'Authorization', 'Accept-Encoding', 'X-Access-Token'],
}));

app.use(express.json({ limit: '10mb' }));
app.use(express.urlencoded({ extended: true }));
app.use(cookieParser());

if (process.env.NODE_ENV === 'production') {
  app.use(morgan('combined'));
} else {
  app.use(morgan('dev'));
}

app.set('view engine', 'ejs');
app.set('views', path.join(__dirname, 'views'));
app.use('/public', express.static(path.join(__dirname, 'public')));

app.use('/api/v1', apiLimiter);

app.get('/api/v1/health', (_req, res) => {
  res.status(200).json({
    sukses: true,
    pesan: 'TumbuhSehat API berjalan normal.',
    versi: '1.0.0',
    waktu: new Date().toISOString(),
  });
});

app.use('/api/v1/auth', authRoutes);
app.use('/api/v1/sync', syncRoutes);
app.use('/api/v1/laporan', laporanRoutes);
app.use('/api/v1/benchmark', benchmarkRoutes);
app.use('/api/v1/ai', aiRoutes);

app.get('/api/v1/dashboard/stats', optionalAuthenticate, cacheMiddleware(2), webController.getDashboardStatsApi);
app.get('/api/v1/balita/:id/detail-lengkap', optionalAuthenticate, webController.getDetailLengkapBalitaApi);
app.get('/api/v1/balita/:id/history-motorik-speech', optionalAuthenticate, webController.getHistoryMotorikSpeechApi);
app.post(
  '/api/v1/balita/:id/tindakan',
  optionalAuthenticate,
  decryptRequestPayload(['catatan_tindak_lanjut']),
  webController.postTambahTindakanApi
);
app.post('/api/v1/balita/:id/perkembangan', optionalAuthenticate, webController.postUpdatePerkembanganApi);
app.post('/api/v1/balita/:id/rekomendasi-mpasi', optionalAuthenticate, webController.upsertRekomendasiMpasiApi);
app.put('/api/v1/balita/:id/rekomendasi-mpasi', optionalAuthenticate, webController.upsertRekomendasiMpasiApi);
app.post(
  '/api/v1/balita/:id/foto',
  optionalAuthenticate,
  uploadFotoBalita.single('foto_balita'),
  balitaController.uploadFotoProfilBalita
);
app.get('/api/v1/mpasi', optionalAuthenticate, cacheMiddleware(300), webController.getMpasiApi);
app.post('/api/v1/mpasi', optionalAuthenticate, webController.postTambahResepMpasi);

app.use('/api/v1', balitaRoutes);
app.use('/api/v1', pengukuranRoutes);

app.get('/', (_req, res) => res.redirect('/dashboard'));
app.get('/login', webController.redirectIfAuthenticated, webController.getLoginPage);
app.post('/login', authLimiter, webController.postLoginWeb);
app.get('/register', webController.redirectIfAuthenticated, webController.getRegisterPage);
app.post('/register', webController.postRegisterWeb);
app.get('/logout', webController.logoutWeb);
app.get('/dashboard', webController.requireWebAuth, webController.getDashboard);
app.get('/anak-web', webController.requireWebAuth, webController.getAnakPage);
app.post(
  '/anak-web/tambah',
  webController.requireWebAuth,
  uploadFotoBalita.single('foto_balita'),
  webController.postTambahAnakWeb
);
app.get('/mpasi-web', webController.requireWebAuth, cacheMiddleware(300), webController.getMpasiPage);
app.post('/mpasi-web/tambah', webController.requireWebAuth, webController.postTambahResepMpasi);
app.get('/sync-web', webController.requireWebAuth, webController.getSyncPage);
app.get('/laporan-web', webController.requireWebAuth, webController.getLaporanPage);
app.post(
  '/laporan-web/import',
  webController.requireWebAuth,
  uploadBerkasEppgbm.single('berkas_eppgbm'),
  laporanController.importBerkasEppgbm
);

app.use((req, res) => {
  res.status(404).json({
    sukses: false,
    pesan: `Endpoint ${req.method} ${req.originalUrl} tidak ditemukan.`,
  });
});

app.use(errorHandler);

module.exports = app;
