const fs = require('fs');
const path = require('path');
const multer = require('multer');

const uploadBaseDir = path.join(__dirname, '..', 'public', 'uploads');
const fotoBalitaDir = path.join(uploadBaseDir, 'foto-balita');
const berkasEppgbmDir = path.join(uploadBaseDir, 'eppgbm');

[uploadBaseDir, fotoBalitaDir, berkasEppgbmDir].forEach((dir) => {
  if (!fs.existsSync(dir)) {
    fs.mkdirSync(dir, { recursive: true });
  }
});

const fotoBalitaStorage = multer.diskStorage({
  destination: (_req, _file, cb) => {
    cb(null, fotoBalitaDir);
  },
  filename: (req, file, cb) => {
    const ext = path.extname(file.originalname || '').toLowerCase() || '.jpg';
    const safeAnakId = req.params.id || 'new';
    cb(null, `balita-${safeAnakId}-${Date.now()}${ext}`);
  },
});

const berkasEppgbmStorage = multer.diskStorage({
  destination: (_req, _file, cb) => {
    cb(null, berkasEppgbmDir);
  },
  filename: (_req, file, cb) => {
    const ext = path.extname(file.originalname || '').toLowerCase() || '.xlsx';
    const baseName = path
      .basename(file.originalname || 'eppgbm', ext)
      .replace(/[^a-zA-Z0-9_-]/g, '_')
      .slice(0, 40);
    cb(null, `${baseName}-${Date.now()}${ext}`);
  },
});

function imageFileFilter(_req, file, cb) {
  const allowedMimes = ['image/jpeg', 'image/png', 'image/webp', 'image/jpg'];
  if (allowedMimes.includes(file.mimetype)) {
    return cb(null, true);
  }
  const err = new Error('Format file foto tidak didukung. Gunakan JPG, PNG, atau WEBP.');
  err.statusCode = 400;
  return cb(err, false);
}

function documentFileFilter(_req, file, cb) {
  const ext = path.extname(file.originalname || '').toLowerCase();
  const allowedExts = ['.xlsx', '.xls', '.csv', '.pdf'];
  if (allowedExts.includes(ext)) {
    return cb(null, true);
  }
  const err = new Error('Format berkas laporan tidak didukung. Gunakan XLSX, CSV, atau PDF.');
  err.statusCode = 400;
  return cb(err, false);
}

const uploadFotoBalita = multer({
  storage: fotoBalitaStorage,
  limits: { fileSize: 5 * 1024 * 1024 },
  fileFilter: imageFileFilter,
});

const uploadBerkasEppgbm = multer({
  storage: berkasEppgbmStorage,
  limits: { fileSize: 10 * 1024 * 1024 },
  fileFilter: documentFileFilter,
});

module.exports = {
  uploadFotoBalita,
  uploadBerkasEppgbm,
  fotoBalitaDir,
  berkasEppgbmDir,
};

