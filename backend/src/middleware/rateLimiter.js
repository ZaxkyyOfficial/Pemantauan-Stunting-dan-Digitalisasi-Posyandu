const rateLimit = require('express-rate-limit');

const authLimiter = rateLimit({
  windowMs: 7 * 60 * 1000,
  max: 3,
  standardHeaders: true,
  legacyHeaders: false,
  handler: (req, res) => {
    const isHtmlRequest = req.accepts('html') && !req.originalUrl.startsWith('/api/');
    if (isHtmlRequest) {
      return res.status(429).render('login', {
        title: 'Login — TumbuhSehat Puskesmas',
        error: 'Terlalu banyak percobaan login gagal (Maksimal 3x). Silakan tunggu 7 menit sebelum mencoba kembali demi keamanan akun.',
        success: null,
      });
    }

    return res.status(429).json({
      sukses: false,
      pesan: 'Terlalu banyak percobaan autentikasi. Akun dikunci sementara selama 7 menit.',
      retry_after_minutes: 7,
    });
  },
});

const apiLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  max: 100,
  standardHeaders: true,
  legacyHeaders: false,
  message: {
    sukses: false,
    pesan: 'Batas frekuensi permintaan API terlampaui (Maksimal 100 request per 15 menit).',
  },
});

module.exports = {
  authLimiter,
  apiLimiter,
};
