const express = require('express');
const router = express.Router();
const laporanController = require('../controllers/laporanController');
const { optionalAuthenticate } = require('../middleware/authMiddleware');
const { uploadBerkasEppgbm } = require('../middleware/uploadMiddleware');

router.use(optionalAuthenticate);

router.get('/export-excel', laporanController.exportExcel);
router.get('/export-pdf', laporanController.exportPdf);
router.post('/export-async', laporanController.enqueuePdfExportApi);
router.get('/jobs/:jobId', laporanController.getExportJobStatusApi);
router.post('/import-eppgbm', uploadBerkasEppgbm.single('berkas_eppgbm'), laporanController.importBerkasEppgbm);

module.exports = router;
