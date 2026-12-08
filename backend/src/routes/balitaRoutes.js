const express = require('express');
const router = express.Router();
const balitaController = require('../controllers/balitaController');
const { authenticate, authorize } = require('../middleware/authMiddleware');
const { cacheMiddleware } = require('../middleware/cacheMiddleware');
const { uploadFotoBalita } = require('../middleware/uploadMiddleware');
const { decryptRequestPayload } = require('../middleware/crypto');

router.use(['/keluarga', '/anak'], authenticate);

router.get('/keluarga', balitaController.getAllKeluarga);
router.get('/keluarga/:id', balitaController.getKeluargaById);
router.post('/keluarga', decryptRequestPayload(['no_kk']), balitaController.createKeluarga);
router.put('/keluarga/:id', decryptRequestPayload(['no_kk']), balitaController.updateKeluarga);
router.delete('/keluarga/:id', authorize('Admin Puskesmas'), balitaController.deleteKeluarga);

router.get('/anak', cacheMiddleware(300), balitaController.getAllAnak);
router.get('/anak/:id', balitaController.getAnakById);
router.post('/anak', uploadFotoBalita.single('foto_balita'), decryptRequestPayload(['nik']), balitaController.createAnak);
router.put('/anak/:id', decryptRequestPayload(['nik']), balitaController.updateAnak);
router.post('/anak/:id/foto', uploadFotoBalita.single('foto_balita'), balitaController.uploadFotoProfilBalita);
router.delete('/anak/:id', authorize('Admin Puskesmas'), balitaController.deleteAnak);

module.exports = router;
