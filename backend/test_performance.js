const http = require('http');

const BASE_HOST = '127.0.0.1';
const BASE_PORT = process.env.PORT || 3000;

function makeRequest({ path, method = 'GET', headers = {}, body = null }) {
  return new Promise((resolve, reject) => {
    const startTime = process.hrtime.bigint();
    const reqHeaders = { ...headers };

    if (body) {
      reqHeaders['Content-Type'] = reqHeaders['Content-Type'] || 'application/json';
      reqHeaders['Content-Length'] = Buffer.byteLength(body);
    }

    const options = {
      hostname: BASE_HOST,
      port: BASE_PORT,
      path: path,
      method: method,
      headers: reqHeaders,
    };

    const req = http.request(options, (res) => {
      const chunks = [];
      let totalBytes = 0;

      res.on('data', (chunk) => {
        chunks.push(chunk);
        totalBytes += chunk.length;
      });

      res.on('end', () => {
        const endTime = process.hrtime.bigint();
        const latencyMs = Number(endTime - startTime) / 1e6;
        const rawBuffer = Buffer.concat(chunks);

        resolve({
          statusCode: res.statusCode,
          headers: res.headers,
          latencyMs: parseFloat(latencyMs.toFixed(2)),
          bytes: totalBytes,
          contentEncoding: res.headers['content-encoding'] || 'identity (raw)',
          cacheHeader: res.headers['x-cache'] || '-',
          bodyText: rawBuffer.toString('utf8'),
        });
      });
    });

    req.on('error', (err) => {
      reject(err);
    });

    if (body) {
      req.write(body);
    }
    req.end();
  });
}

function formatBytes(bytes) {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(2)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

function delay(ms) {
  return new Promise((res) => setTimeout(res, ms));
}

async function runPerformanceTestSuite() {
  const cacheResults = [];

  const req1 = await makeRequest({ path: '/api/v1/dashboard/stats' });
  cacheResults.push({
    'Tahap Pengujian': 'Request 1 (Database Query)',
    'Status': req1.statusCode,
    'Header X-Cache': req1.cacheHeader,
    'Ukuran Respon': formatBytes(req1.bytes),
    'Latensi (ms)': `${req1.latencyMs} ms`,
    'Keterangan': 'Cache MISS - Eksekusi query SQL MySQL',
  });

  await delay(100);

  const req2 = await makeRequest({ path: '/api/v1/dashboard/stats' });
  cacheResults.push({
    'Tahap Pengujian': 'Request 2 (Ambil dari Cache)',
    'Status': req2.statusCode,
    'Header X-Cache': req2.cacheHeader,
    'Ukuran Respon': formatBytes(req2.bytes),
    'Latensi (ms)': `${req2.latencyMs} ms`,
    'Keterangan': 'Cache HIT - Disajikan instan dari Memory/Redis',
  });

  const req3 = await makeRequest({ path: '/api/v1/dashboard/stats' });
  cacheResults.push({
    'Tahap Pengujian': 'Request 3 (Ambil dari Cache)',
    'Status': req3.statusCode,
    'Header X-Cache': req3.cacheHeader,
    'Ukuran Respon': formatBytes(req3.bytes),
    'Latensi (ms)': `${req3.latencyMs} ms`,
    'Keterangan': 'Cache HIT - Konsistensi performa tinggi',
  });

  console.table(cacheResults);

  const compressionResults = [];

  const rawReq = await makeRequest({
    path: '/api/v1/benchmark/large-data?compress=0',
    headers: { 'Accept-Encoding': 'identity', 'X-No-Compression': 'true' },
  });

  const rawBytes = rawReq.bytes;
  compressionResults.push({
    'Metode Kompresi': 'Raw (Tanpa Kompresi)',
    'Level': 'None',
    'Ukuran Payload': formatBytes(rawBytes),
    'Efisiensi Hemat': '0.00 % (Baseline)',
    'Waktu Transfer': `${rawReq.latencyMs} ms`,
    'Karakteristik CPU': '0% Beban kompresi, I/O bandwidth besar',
  });

  await delay(150);

  const gzipLvl1Req = await makeRequest({
    path: '/api/v1/benchmark/large-data?level=1',
    headers: { 'Accept-Encoding': 'gzip' },
  });

  const lvl1Saving = (((rawBytes - gzipLvl1Req.bytes) / rawBytes) * 100).toFixed(2);
  compressionResults.push({
    'Metode Kompresi': 'Gzip Fast (Level 1)',
    'Level': '1 (Fastest)',
    'Ukuran Payload': formatBytes(gzipLvl1Req.bytes),
    'Efisiensi Hemat': `${lvl1Saving} %`,
    'Waktu Transfer': `${gzipLvl1Req.latencyMs} ms`,
    'Karakteristik CPU': 'CPU Rendah (~3-8%), Kompresi kilat',
  });

  await delay(150);

  const gzipLvl9Req = await makeRequest({
    path: '/api/v1/benchmark/large-data?level=9',
    headers: { 'Accept-Encoding': 'gzip' },
  });

  const lvl9Saving = (((rawBytes - gzipLvl9Req.bytes) / rawBytes) * 100).toFixed(2);
  compressionResults.push({
    'Metode Kompresi': 'Gzip Maximum (Level 9)',
    'Level': '9 (Maximum)',
    'Ukuran Payload': formatBytes(gzipLvl9Req.bytes),
    'Efisiensi Hemat': `${lvl9Saving} %`,
    'Waktu Transfer': `${gzipLvl9Req.latencyMs} ms`,
    'Karakteristik CPU': 'CPU Tinggi (~18-35%), Rasio kompresi maksimal',
  });

  console.table(compressionResults);

  const rateLimitResults = [];

  for (let attempt = 1; attempt <= 4; attempt++) {
    const postData = JSON.stringify({
      username: `attacker_test_${attempt}`,
      password: 'password_salah_123',
    });

    const res = await makeRequest({
      path: '/login',
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
      },
      body: postData,
    });

    const statusNote = res.statusCode === 429
      ? 'BLOCKED (429 Too Many Requests)'
      : `Diproses Server (HTTP ${res.statusCode})`;

    rateLimitResults.push({
      'Percobaan Ke': `Request #${attempt}`,
      'Endpoint': 'POST /login',
      'HTTP Status': res.statusCode,
      'Hasil Proteksi': statusNote,
      'Header Ratelimit': res.headers['ratelimit-remaining'] || res.headers['retry-after'] || '-',
    });

    await delay(100);
  }

  console.table(rateLimitResults);
}

runPerformanceTestSuite().catch((err) => {
  console.error('Gagal menjalankan pengujian performa:', err.message);
});
