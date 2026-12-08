const express = require('express');
const router = express.Router();
const syncController = require('../controllers/syncController');
const { optionalAuthenticate } = require('../middleware/authMiddleware');

router.post('/push', optionalAuthenticate, syncController.pushSync);
router.get('/pull', optionalAuthenticate, syncController.pullSync);
router.get('/queue-status', optionalAuthenticate, syncController.getSyncQueueStatus);
router.get('/jobs/:jobId', optionalAuthenticate, syncController.getSyncJobDetail);

module.exports = router;
