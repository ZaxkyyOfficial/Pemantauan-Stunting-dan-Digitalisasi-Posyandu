const crypto = require('crypto');

/**
 * Spesifikasi Kriptografi Transmisi Rekam Medis:
 * Algoritma: AES-128-CBC (Advanced Encryption Standard 128-bit Cipher Block Chaining)
 * Padding: PKCS#7 (standar default Node.js crypto & Android Cipher PKCS5Padding)
 * Panjang Key & IV: Eksak 16-byte (128-bit) UTF-8.
 */
const ALGORITHM = 'aes-128-cbc';
const DEFAULT_KEY = 'TumbuhSehatSecretKey16B';
const DEFAULT_IV = 'TumbuhSehatIV16B!';

function getKeyBuffer() {
  const rawKey = process.env.CRYPTO_SECRET_KEY || DEFAULT_KEY;
  return Buffer.from(rawKey.padEnd(16, '0').slice(0, 16), 'utf8');
}

function getIvBuffer() {
  const rawIv = process.env.CRYPTO_IV || DEFAULT_IV;
  return Buffer.from(rawIv.padEnd(16, '0').slice(0, 16), 'utf8');
}

function isAlreadyEncryptedHex(str) {
  if (typeof str !== 'string' || str.length < 32 || str.length % 32 !== 0 || !/^[0-9a-fA-F]+$/.test(str)) {
    return false;
  }
  try {
    const decipher = crypto.createDecipheriv(ALGORITHM, getKeyBuffer(), getIvBuffer());
    decipher.update(str, 'hex', 'utf8');
    decipher.final('utf8');
    return true;
  } catch (_) {
    return false;
  }
}

function encryptData(plainText) {
  if (plainText === null || plainText === undefined || plainText === '') {
    return plainText;
  }

  const textStr = typeof plainText === 'object' ? JSON.stringify(plainText) : String(plainText);
  if (isAlreadyEncryptedHex(textStr)) {
    return textStr;
  }

  const cipher = crypto.createCipheriv(ALGORITHM, getKeyBuffer(), getIvBuffer());
  let encrypted = cipher.update(textStr, 'utf8', 'hex');
  encrypted += cipher.final('hex');
  return encrypted;
}

function decryptData(encryptedText) {
  if (encryptedText === null || encryptedText === undefined || encryptedText === '') {
    return encryptedText;
  }

  const str = String(encryptedText).trim();
  if (/^\d{16}$/.test(str)) {
    return str;
  }

  try {
    const isHex = /^[0-9a-fA-F]+$/.test(str) && str.length >= 32 && str.length % 32 === 0;
    const inputEncoding = isHex ? 'hex' : 'base64';

    const decipher = crypto.createDecipheriv(ALGORITHM, getKeyBuffer(), getIvBuffer());
    let decrypted = decipher.update(str, inputEncoding, 'utf8');
    decrypted += decipher.final('utf8');
    return decrypted;
  } catch (_) {
    return str;
  }
}

function decryptRequestPayload(fields = ['nik', 'no_kk', 'catatan_tindak_lanjut', 'encrypted_payload']) {
  return (req, res, next) => {
    if (!req.body || typeof req.body !== 'object') {
      return next();
    }

    if (req.body.encrypted_payload && typeof req.body.encrypted_payload === 'string') {
      const rawJson = decryptData(req.body.encrypted_payload);
      try {
        const parsed = JSON.parse(rawJson);
        req.body = { ...req.body, ...parsed };
        delete req.body.encrypted_payload;
      } catch (_) {}
    }

    for (const field of fields) {
      if (req.body[field] && typeof req.body[field] === 'string') {
        req.body[field] = decryptData(req.body[field]);
      }
    }

    next();
  };
}

function encryptResponse(req, res, next) {
  const originalJson = res.json.bind(res);
  res.json = (body) => {
    if (body && typeof body === 'object' && body.data) {
      const encryptedPayload = encryptData(body.data);
      return originalJson({
        ...body,
        encryption: 'AES-128-CBC',
        encrypted_payload: encryptedPayload,
      });
    }
    return originalJson(body);
  };
  next();
}

module.exports = {
  encryptData,
  decryptData,
  decryptRequestPayload,
  encryptResponse,
};
