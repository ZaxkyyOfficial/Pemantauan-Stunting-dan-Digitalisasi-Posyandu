const bcrypt = require('bcryptjs');
const jwt = require('jsonwebtoken');
const pool = require('../config/database');
const { triggerBatchSync } = require('../services/supabaseSyncService');
const { decryptData } = require('../middleware/crypto');

const generateToken = (user) => {
  const payload = {
    id: user.id,
    nama_lengkap: user.nama_lengkap,
    email: user.email,
    peran_id: user.peran_id,
    nama_peran: user.nama_peran || null,
    puskesmas_id: user.puskesmas_id || null,
    posyandu_id: user.posyandu_id || null,
  };

  return jwt.sign(
    payload,
    process.env.JWT_SECRET || 'tumbuhsehat_supersecret_key_change_me',
    { expiresIn: process.env.JWT_EXPIRES_IN || '24h' }
  );
};

const register = async (req, res, next) => {
  try {
    const {
      peran_id = 3,
      puskesmas_id = null,
      posyandu_id = null,
      nama_lengkap,
      nik_nip: rawNikNip,
      email,
      password,
    } = req.body;

    const nik_nip = rawNikNip ? decryptData(rawNikNip) : null;

    if (!nama_lengkap || !email || !password) {
      return res.status(400).json({
        sukses: false,
        pesan: 'Field nama_lengkap, email, dan password wajib diisi.',
      });
    }

    const [existingUsers] = await pool.execute(
      'SELECT id, email, nik_nip FROM pengguna WHERE email = ? OR (nik_nip IS NOT NULL AND nik_nip = ?)',
      [email, nik_nip]
    );

    if (existingUsers.length > 0) {
      return res.status(409).json({
        sukses: false,
        pesan: 'Email atau NIK/NIP sudah terdaftar di sistem.',
      });
    }

    const salt = await bcrypt.genSalt(10);
    const password_hash = await bcrypt.hash(password, salt);

    const [result] = await pool.execute(
      `INSERT INTO pengguna 
        (peran_id, puskesmas_id, posyandu_id, nama_lengkap, nik_nip, email, password_hash, status_aktif, synced_to_supabase)
       VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, 0)`,
      [peran_id, puskesmas_id, posyandu_id, nama_lengkap, nik_nip, email, password_hash]
    );

    const [peranRows] = await pool.execute(
      'SELECT nama_peran FROM peran WHERE id = ?',
      [peran_id]
    );
    const nama_peran = peranRows.length > 0 ? peranRows[0].nama_peran : 'Kader Posyandu';

    const newUser = {
      id: result.insertId,
      nama_lengkap,
      nik_nip,
      email,
      peran_id: Number(peran_id),
      nama_peran,
      puskesmas_id,
      posyandu_id,
    };

    const token = generateToken(newUser);
    triggerBatchSync();

    return res.status(201).json({
      sukses: true,
      pesan: 'Registrasi pengguna berhasil.',
      data: {
        token,
        pengguna: newUser,
      },
    });
  } catch (error) {
    next(error);
  }
};

const login = async (req, res, next) => {
  try {
    const { email, nik_nip, password } = req.body;
    const identifier = email || nik_nip;

    if (!identifier || !password) {
      return res.status(400).json({
        sukses: false,
        pesan: 'Email/NIK dan password wajib diisi.',
      });
    }

    const [rows] = await pool.execute(
      `SELECT u.id, u.nama_lengkap, u.nik_nip, u.email, u.password_hash,
              u.peran_id, r.nama_peran, u.puskesmas_id, u.posyandu_id, pos.nama_posyandu, u.status_aktif
       FROM pengguna u
       LEFT JOIN peran r ON u.peran_id = r.id
       LEFT JOIN posyandu pos ON u.posyandu_id = pos.id
       WHERE u.email = ? OR u.nik_nip = ?
       LIMIT 1`,
      [identifier, identifier]
    );

    if (rows.length === 0) {
      return res.status(401).json({
        sukses: false,
        pesan: 'Kredensial tidak valid (akun tidak ditemukan).',
      });
    }

    const user = rows[0];

    if (!user.status_aktif) {
      return res.status(403).json({
        sukses: false,
        pesan: 'Akun Anda sedang dinonaktifkan. Hubungi Administrator Puskesmas.',
      });
    }

    const isPasswordMatch = await bcrypt.compare(password, user.password_hash);
    if (!isPasswordMatch) {
      return res.status(401).json({
        sukses: false,
        pesan: 'Kredensial tidak valid (password salah).',
      });
    }

    const token = generateToken(user);

    return res.status(200).json({
      sukses: true,
      pesan: 'Login berhasil.',
      data: {
        token,
        pengguna: {
          id: user.id,
          nama_lengkap: user.nama_lengkap,
          nik_nip: user.nik_nip,
          email: user.email,
          peran_id: user.peran_id,
          nama_peran: user.nama_peran,
          puskesmas_id: user.puskesmas_id,
          posyandu_id: user.posyandu_id,
          nama_posyandu: user.nama_posyandu || 'Posyandu Mawar 1',
        },
      },
    });
  } catch (error) {
    next(error);
  }
};

const getProfile = async (req, res, next) => {
  try {
    const [rows] = await pool.execute(
      `SELECT u.id, u.nama_lengkap, u.nik_nip, u.email,
              u.peran_id, r.nama_peran,
              u.puskesmas_id, p.nama_puskesmas,
              u.posyandu_id, pos.nama_posyandu,
              u.status_aktif
       FROM pengguna u
       LEFT JOIN peran r ON u.peran_id = r.id
       LEFT JOIN puskesmas p ON u.puskesmas_id = p.id
       LEFT JOIN posyandu pos ON u.posyandu_id = pos.id
       WHERE u.id = ?`,
      [req.user.id]
    );

    if (rows.length === 0) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Profil pengguna tidak ditemukan.',
      });
    }

    return res.status(200).json({
      sukses: true,
      data: rows[0],
    });
  } catch (error) {
    next(error);
  }
};

module.exports = {
  register,
  login,
  getProfile,
};
