const net = require('net');
const Bull = require('bull');

const REDIS_HOST = process.env.REDIS_HOST || '127.0.0.1';
const REDIS_PORT = Number(process.env.REDIS_PORT) || 6379;
const REDIS_PASSWORD = process.env.REDIS_PASSWORD || undefined;

let isBullRedisReady = false;
let syncBatchQueue = null;
let reportExportQueue = null;

const inMemoryJobs = new Map();
let jobSequence = 1;

const registeredProcessors = {
  syncBatch: null,
  reportExport: null,
};

function probeRedisPort(host, port, timeoutMs = 400) {
  return new Promise((resolve) => {
    const socket = new net.Socket();
    let settled = false;

    const done = (ok) => {
      if (!settled) {
        settled = true;
        socket.destroy();
        resolve(ok);
      }
    };

    socket.setTimeout(timeoutMs);
    socket.once('connect', () => done(true));
    socket.once('timeout', () => done(false));
    socket.once('error', () => done(false));
    socket.connect(port, host);
  });
}

probeRedisPort(REDIS_HOST, REDIS_PORT).then((reachable) => {
  if (!reachable) {
    isBullRedisReady = false;
    return;
  }

  try {
    const redisConfig = {
      redis: {
        host: REDIS_HOST,
        port: REDIS_PORT,
        password: REDIS_PASSWORD,
        maxRetriesPerRequest: 1,
        connectTimeout: 1500,
        enableReadyCheck: false,
        retryStrategy(times) {
          if (times > 2) return null;
          return Math.min(times * 500, 1500);
        },
      },
    };

    syncBatchQueue = new Bull('tumbuhsehat-batch-sync', redisConfig);
    reportExportQueue = new Bull('tumbuhsehat-report-export', redisConfig);

    syncBatchQueue.on('error', () => {
      isBullRedisReady = false;
    });
    reportExportQueue.on('error', () => {
      isBullRedisReady = false;
    });

    syncBatchQueue.isReady().then(() => {
      isBullRedisReady = true;
    }).catch(() => {
      isBullRedisReady = false;
    });

    reportExportQueue.isReady().catch(() => {
      isBullRedisReady = false;
    });

    syncBatchQueue.process(async (job) => {
      if (typeof registeredProcessors.syncBatch === 'function') {
        return registeredProcessors.syncBatch(job.data);
      }
      return { processed: true, timestamp: new Date().toISOString() };
    });

    reportExportQueue.process(async (job) => {
      if (typeof registeredProcessors.reportExport === 'function') {
        return registeredProcessors.reportExport(job.data);
      }
      return { exported: true, timestamp: new Date().toISOString() };
    });
  } catch (_) {
    isBullRedisReady = false;
  }
});

function registerSyncBatchProcessor(fn) {
  registeredProcessors.syncBatch = fn;
}

function registerReportExportProcessor(fn) {
  registeredProcessors.reportExport = fn;
}

async function enqueueBatchSyncJob(payload) {
  const jobId = `SYNC-JOB-${String(jobSequence++).padStart(4, '0')}`;
  const createdAt = new Date().toISOString();

  if (isBullRedisReady && syncBatchQueue) {
    try {
      const bullJob = await syncBatchQueue.add(payload, {
        jobId,
        removeOnComplete: 50,
        removeOnFail: 50,
      });
      return {
        job_id: String(bullJob.id),
        engine: 'Bull (Redis)',
        status: 'queued',
        created_at: createdAt,
      };
    } catch (_) {}
  }

  const record = {
    job_id: jobId,
    queue_name: 'tumbuhsehat-batch-sync',
    engine: 'Bull Hybrid (In-Memory Worker)',
    status: 'active',
    payload_summary: {
      kode_perangkat: payload.kode_perangkat || 'ANDROID-DEFAULT-01',
      jumlah_item: Array.isArray(payload.items) ? payload.items.length : 0,
    },
    created_at: createdAt,
    completed_at: null,
    result: null,
    error: null,
  };
  inMemoryJobs.set(jobId, record);

  setImmediate(async () => {
    try {
      if (typeof registeredProcessors.syncBatch === 'function') {
        record.result = await registeredProcessors.syncBatch(payload);
      }
      record.status = 'completed';
      record.completed_at = new Date().toISOString();
    } catch (err) {
      record.status = 'failed';
      record.error = err.message;
      record.completed_at = new Date().toISOString();
    }
  });

  return record;
}

async function enqueueReportExportJob(payload) {
  const jobId = `EXPORT-JOB-${String(jobSequence++).padStart(4, '0')}`;
  const createdAt = new Date().toISOString();

  if (isBullRedisReady && reportExportQueue) {
    try {
      const bullJob = await reportExportQueue.add(payload, {
        jobId,
        removeOnComplete: 50,
        removeOnFail: 50,
      });
      return {
        job_id: String(bullJob.id),
        engine: 'Bull (Redis)',
        status: 'queued',
        created_at: createdAt,
      };
    } catch (_) {}
  }

  const record = {
    job_id: jobId,
    queue_name: 'tumbuhsehat-report-export',
    engine: 'Bull Hybrid (In-Memory Worker)',
    status: 'active',
    payload_summary: {
      format: payload.format || 'pdf',
      periode: payload.periode || '2026-09',
      kategori: payload.kategori || 'semua',
    },
    created_at: createdAt,
    completed_at: null,
    result: null,
    error: null,
  };
  inMemoryJobs.set(jobId, record);

  setImmediate(async () => {
    try {
      if (typeof registeredProcessors.reportExport === 'function') {
        record.result = await registeredProcessors.reportExport(payload);
      }
      record.status = 'completed';
      record.completed_at = new Date().toISOString();
    } catch (err) {
      record.status = 'failed';
      record.error = err.message;
      record.completed_at = new Date().toISOString();
    }
  });

  return record;
}

function recordCompletedSyncJob({ kode_perangkat, jumlah_item, berhasil, gagal }) {
  const jobId = `SYNC-JOB-${String(jobSequence++).padStart(4, '0')}`;
  const now = new Date().toISOString();
  const record = {
    job_id: jobId,
    queue_name: 'tumbuhsehat-batch-sync',
    engine: isBullRedisReady ? 'Bull (Redis)' : 'Bull Hybrid Worker',
    status: gagal > 0 && berhasil === 0 ? 'failed' : 'completed',
    payload_summary: {
      kode_perangkat: kode_perangkat || 'ANDROID-DEFAULT-01',
      jumlah_item: jumlah_item || 0,
      berhasil: berhasil || 0,
      gagal: gagal || 0,
    },
    created_at: now,
    completed_at: now,
  };
  inMemoryJobs.set(jobId, record);
  return record;
}

async function getJobStatus(jobId) {
  if (inMemoryJobs.has(jobId)) {
    return inMemoryJobs.get(jobId);
  }
  if (isBullRedisReady) {
    for (const q of [syncBatchQueue, reportExportQueue]) {
      if (!q) continue;
      try {
        const job = await q.getJob(jobId);
        if (job) {
          const state = await job.getState();
          return {
            job_id: String(job.id),
            queue_name: q.name,
            engine: 'Bull (Redis)',
            status: state,
            payload_summary: job.data,
            result: job.returnvalue || null,
          };
        }
      } catch (_) {}
    }
  }
  return null;
}

async function getQueueTelemetry() {
  const jobs = Array.from(inMemoryJobs.values()).reverse().slice(0, 25);
  const completedCount = jobs.filter((j) => j.status === 'completed').length;
  const activeCount = jobs.filter((j) => j.status === 'active' || j.status === 'queued').length;
  const failedCount = jobs.filter((j) => j.status === 'failed').length;

  return {
    engine: isBullRedisReady ? 'Bull (Redis Connected)' : 'Bull Queue (Hybrid Worker)',
    queues: ['tumbuhsehat-batch-sync', 'tumbuhsehat-report-export'],
    counts: {
      active: activeCount,
      completed: completedCount,
      failed: failedCount,
      total: jobs.length,
    },
    recent_jobs: jobs,
  };
}

module.exports = {
  syncBatchQueue,
  reportExportQueue,
  registerSyncBatchProcessor,
  registerReportExportProcessor,
  enqueueBatchSyncJob,
  enqueueReportExportJob,
  recordCompletedSyncJob,
  getJobStatus,
  getQueueTelemetry,
};
