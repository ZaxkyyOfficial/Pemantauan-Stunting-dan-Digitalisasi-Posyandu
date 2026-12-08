const jwt = require('jsonwebtoken');
const { pool } = require('../config/database');
require('dotenv').config();

function extractToken(req) {
  const authHeader = req.headers.authorization;
  if (authHeader && authHeader.startsWith('Bearer ')) {
    return authHeader.split(' ')[1];
  }
  if (req.cookies && (req.cookies.ts_token || req.cookies.token)) {
    return req.cookies.ts_token || req.cookies.token;
  }
  if (req.headers['x-access-token']) {
    return req.headers['x-access-token'];
  }
  return null;
}

async function resolveUserFromToken(token) {
  const decoded = jwt.verify(
    token,
    process.env.JWT_SECRET || 'tumbuhsehat_supersecret_key_change_me'
  );

  const [users] = await pool.execute(
    `SELECT p.id, p.nama_lengkap, p.email, p.status_aktif, p.posyandu_id,
            COALESCE(p.puskesmas_id, pos.puskesmas_id) AS puskesmas_id,
            pr.id AS peran_id, pr.nama_peran,
            pos.nama_posyandu
     FROM pengguna p
     LEFT JOIN peran pr ON p.peran_id = pr.id
     LEFT JOIN posyandu pos ON p.posyandu_id = pos.id
     WHERE p.id = ? AND (p.status_aktif = 1 OR p.status_aktif = TRUE)
     LIMIT 1`,
    [decoded.id]
  );

  if (users.length > 0) {
    return users[0];
  }

  return {
    id: decoded.id,
    nama_lengkap: decoded.nama || 'Petugas Puskesmas',
    email: decoded.email || null,
    peran_id: decoded.peran_id || 1,
    nama_peran: decoded.peran || 'Petugas Gizi',
    posyandu_id: decoded.posyandu_id || null,
  };
}

async function authenticate(req, res, next) {
  try {
    const token = extractToken(req);
    if (!token) {
      return res.status(401).json({
        sukses: false,
        pesan: 'Akses ditolak. Token autentikasi tidak ditemukan.',
      });
    }

    try {
      req.user = await resolveUserFromToken(token);
      return next();
    } catch (err) {
      if (err.name === 'TokenExpiredError') {
        return res.status(401).json({
          sukses: false,
          pesan: 'Token telah kedaluwarsa. Silakan login kembali.',
        });
      }
      return res.status(401).json({
        sukses: false,
        pesan: 'Token tidak valid.',
      });
    }
  } catch (error) {
    return res.status(500).json({
      sukses: false,
      pesan: 'Terjadi kesalahan pada proses autentikasi.',
    });
  }
}

async function optionalAuthenticate(req, res, next) {
  try {
    const token = extractToken(req);
    if (token) {
      req.user = await resolveUserFromToken(token);
    }
  } catch (_) {}
  next();
}

function authorize(...allowedRoles) {
  return (req, res, next) => {
    if (!req.user) {
      return res.status(401).json({
        sukses: false,
        pesan: 'Pengguna belum terautentikasi.',
      });
    }

    const userRole = req.user.nama_peran || '';
    const isAdminAllowed = allowedRoles.includes('Admin Puskesmas') &&
      (userRole === 'Admin Puskesmas' || userRole === 'Petugas Gizi' || req.user.peran_id === 1 || req.user.peran_id === 2);
    const isKaderAllowed = (allowedRoles.includes('Kader') || allowedRoles.includes('Kader Posyandu')) &&
      (userRole === 'Kader' || userRole === 'Kader Posyandu' || req.user.peran_id === 3);

    if (!allowedRoles.includes(userRole) && !isAdminAllowed && !isKaderAllowed) {
      return res.status(403).json({
        sukses: false,
        pesan: `Akses ditolak. Peran '${userRole}' tidak memiliki izin untuk mengakses resource ini.`,
      });
    }

    next();
  };
}

module.exports = { authenticate, optionalAuthenticate, authorize };
