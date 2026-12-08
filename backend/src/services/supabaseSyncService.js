const { createClient } = require('@supabase/supabase-js');
const pool = require('../config/database');

const SUPABASE_URL = process.env.SUPABASE_URL;
const SUPABASE_KEY = process.env.SUPABASE_KEY;
const SYNC_INTERVAL_MS = parseInt(process.env.SUPABASE_SYNC_INTERVAL_MS || '300000', 10);

let supabase = null;
let isSyncRunning = false;
let syncTimer = null;

function getSupabaseClient() {
  if (!supabase && SUPABASE_URL && SUPABASE_KEY) {
    supabase = createClient(SUPABASE_URL, SUPABASE_KEY, {
      auth: { persistSession: false },
    });
  }
  return supabase;
}

const REPLICATION_TABLES = [
  {
    table: 'wilayah',
    columns: ['id', 'nama_desa', 'kecamatan', 'kabupaten'],
    orderBy: 'id ASC',
  },
  {
    table: 'peran',
    columns: ['id', 'nama_peran'],
    orderBy: 'id ASC',
  },
  {
    table: 'puskesmas',
    columns: ['id', 'nama_puskesmas', 'wilayah_id', 'alamat'],
    orderBy: 'id ASC',
  },
  {
    table: 'posyandu',
    columns: ['id', 'puskesmas_id', 'wilayah_id', 'nama_posyandu', 'jadwal_rutin'],
    orderBy: 'id ASC',
  },
  {
    table: 'pengguna',
    columns: ['id', 'peran_id', 'puskesmas_id', 'posyandu_id', 'nama_lengkap', 'nik_nip', 'email', 'password_hash', 'status_aktif'],
    orderBy: 'id ASC',
    transform: (r) => ({
      ...r,
      status_aktif: Boolean(r.status_aktif),
    }),
  },
  {
    table: 'keluarga',
    columns: ['id', 'no_kk', 'nama_ayah', 'nama_ibu', 'no_telepon', 'alamat_domisili', 'wilayah_id'],
    orderBy: 'id ASC',
    includeSyncFlag: true,
  },
  {
    table: 'anak',
    columns: [
      'id', 'keluarga_id', 'posyandu_id', 'nik', 'nama_lengkap',
      'jenis_kelamin', 'tanggal_lahir', 'berat_lahir', 'panjang_lahir',
      'status_speech', 'catatan_speech', 'status_motorik', 'catatan_motorik',
      'rekomendasi_menu_spesifik',
    ],
    dateColumns: ['tanggal_lahir'],
    orderBy: 'id ASC',
    includeSyncFlag: true,
  },
  {
    table: 'rekam_tindakan_bayi',
    columns: ['id', 'anak_id', 'jenis_tindakan', 'tanggal_tindakan', 'petugas_pelaksana', 'catatan_tindak_lanjut'],
    dateColumns: ['tanggal_tindakan'],
    orderBy: 'id ASC',
    includeSyncFlag: true,
  },
  {
    table: 'evaluasi_klinis',
    columns: [
      'id', 'anak_id', 'tanggal_evaluasi', 'status_speech', 'skor_speech',
      'catatan_speech', 'status_motorik', 'skor_motorik', 'catatan_motorik',
      'petugas_pelaksana',
    ],
    dateColumns: ['tanggal_evaluasi'],
    orderBy: 'id ASC',
    includeSyncFlag: true,
  },
  {
    table: 'jadwal_kegiatan',
    columns: ['id', 'posyandu_id', 'tanggal_kegiatan', 'jenis_kegiatan', 'keterangan'],
    dateColumns: ['tanggal_kegiatan'],
    orderBy: 'id ASC',
  },
  {
    table: 'kehadiran',
    columns: ['id', 'jadwal_id', 'anak_id', 'waktu_hadir', 'status_hadir'],
    orderBy: 'id ASC',
  },
  {
    table: 'pengukuran_antropometri',
    columns: ['id', 'anak_id', 'kader_id', 'tanggal_ukur', 'berat_badan', 'tinggi_badan', 'lingkar_kepala'],
    dateColumns: ['tanggal_ukur'],
    orderBy: 'id ASC',
    includeSyncFlag: true,
  },
  {
    table: 'hasil_analisis_gizi',
    columns: ['id', 'pengukuran_id', 'zscore_bbu', 'zscore_tbu', 'zscore_bbtb', 'status_stunting', 'status_gizi', 'indikasi_faltering'],
    orderBy: 'id ASC',
    includeSyncFlag: true,
    transform: (r) => ({
      ...r,
      indikasi_faltering: Boolean(r.indikasi_faltering),
    }),
  },
  {
    table: 'standar_who_zscore',
    columns: ['id', 'indikator', 'jenis_kelamin', 'bulan_usia', 'l_value', 'm_value', 's_value'],
    orderBy: 'id ASC',
  },
  {
    table: 'bahan_pangan_lokal',
    columns: ['id', 'nama_bahan', 'kategori', 'kalori_per_100g', 'protein_per_100g', 'zat_besi_per_100g', 'seng_per_100g'],
    orderBy: 'id ASC',
  },
  {
    table: 'resep_mpasi',
    columns: ['id', 'nama_resep', 'kelompok_usia_bulan', 'total_kalori', 'total_protein', 'total_zat_besi', 'total_seng', 'cara_pembuatan', 'estimasi_biaya'],
    orderBy: 'id ASC',
  },
  {
    table: 'komposisi_resep',
    columns: ['id', 'resep_id', 'bahan_id', 'berat_gram'],
    orderBy: 'id ASC',
  },
  {
    table: 'rekomendasi_diberikan',
    columns: ['id', 'anak_id', 'resep_id', 'tanggal_rekomendasi', 'catatan_kader'],
    dateColumns: ['tanggal_rekomendasi'],
    orderBy: 'id ASC',
  },
  {
    table: 'peringatan_dini',
    columns: ['id', 'anak_id', 'tanggal_peringatan', 'jenis_peringatan', 'pesan_peringatan', 'status_tindak_lanjut'],
    dateColumns: ['tanggal_peringatan'],
    orderBy: 'id ASC',
  },
  {
    table: 'imunisasi_master',
    columns: ['id', 'nama_vaksin', 'usia_wajib_bulan', 'keterangan'],
    orderBy: 'id ASC',
  },
  {
    table: 'catatan_imunisasi',
    columns: ['id', 'anak_id', 'imunisasi_id', 'tanggal_pemberian', 'petugas_id'],
    dateColumns: ['tanggal_pemberian'],
    orderBy: 'id ASC',
  },
  {
    table: 'catatan_vitamin',
    columns: ['id', 'anak_id', 'jenis_vitamin', 'tanggal_pemberian', 'dosis'],
    dateColumns: ['tanggal_pemberian'],
    orderBy: 'id ASC',
  },
  {
    table: 'riwayat_penyakit',
    columns: ['id', 'anak_id', 'nama_penyakit', 'tanggal_mulai', 'tanggal_sembuh', 'keterangan'],
    dateColumns: ['tanggal_mulai', 'tanggal_sembuh'],
    orderBy: 'id ASC',
  },
  {
    table: 'perangkat_kader',
    columns: ['id', 'pengguna_id', 'kode_perangkat', 'terakhir_sinkronisasi'],
    orderBy: 'id ASC',
  },
  {
    table: 'antrean_sinkronisasi',
    columns: ['id', 'perangkat_id', 'nama_tabel', 'id_referensi', 'aksi', 'data_json', 'status_sync', 'waktu_buat', 'waktu_sync'],
    orderBy: 'id ASC',
    transform: (r) => ({
      ...r,
      data_json: typeof r.data_json === 'string'
        ? (() => { try { return JSON.parse(r.data_json); } catch (_) { return {}; } })()
        : (r.data_json || {}),
    }),
  },
];

async function ensureSyncColumns() {
  const connection = await pool.getConnection();
  try {
    for (const spec of REPLICATION_TABLES) {
      try {
        await connection.execute(
          `ALTER TABLE ${spec.table} ADD COLUMN synced_to_supabase TINYINT(1) DEFAULT 0`
        );
      } catch (err) {
        if (err.code !== 'ER_DUP_FIELDNAME') {
        }
      }
    }
  } finally {
    connection.release();
  }
}

async function markRowsSynced(connection, table, ids) {
  if (!ids || ids.length === 0) return;
  const placeholders = ids.map(() => '?').join(',');
  await connection.execute(
    `UPDATE ${table} SET synced_to_supabase = 1 WHERE id IN (${placeholders})`,
    ids
  );
}

function buildSelectClause(spec) {
  const dateSet = new Set(spec.dateColumns || []);
  return spec.columns
    .map((col) => (dateSet.has(col) ? `DATE_FORMAT(${col}, '%Y-%m-%d') AS ${col}` : col))
    .join(', ');
}

async function syncTableBatch(connection, client, spec, batchLimit = 200) {
  const selectCols = buildSelectClause(spec);
  const [rows] = await connection.execute(
    `SELECT ${selectCols}
     FROM ${spec.table}
     WHERE synced_to_supabase = 0 OR synced_to_supabase IS NULL
     ORDER BY ${spec.orderBy}
     LIMIT ${batchLimit}`
  );

  if (rows.length === 0) {
    return 0;
  }

  let payload = rows.map((row) => {
    const base = spec.transform ? spec.transform(row) : { ...row };
    if (spec.includeSyncFlag) {
      base.synced_to_supabase = true;
    }
    return base;
  });

  let { error } = await client.from(spec.table).upsert(payload, { onConflict: 'id' });

  if (error && spec.includeSyncFlag && String(error.message || '').includes('synced_to_supabase')) {
    payload = payload.map(({ synced_to_supabase, ...rest }) => rest);
    const retry = await client.from(spec.table).upsert(payload, { onConflict: 'id' });
    error = retry.error;
  }

  if (error) {
    return 0;
  }

  await markRowsSynced(connection, spec.table, rows.map((r) => r.id));
  return rows.length;
}

async function syncPendingToSupabase() {
  const client = getSupabaseClient();
  if (!client) {
    return { synced: false, reason: 'Supabase credentials not configured' };
  }

  if (isSyncRunning) {
    return { synced: false, reason: 'Sync already in progress' };
  }

  isSyncRunning = true;
  const connection = await pool.getConnection();
  const summary = {};
  let totalSynced = 0;

  try {
    for (const spec of REPLICATION_TABLES) {
      try {
        const count = await syncTableBatch(connection, client, spec);
        summary[spec.table] = count;
        totalSynced += count;
      } catch (_) {
        summary[spec.table] = 0;
      }
    }

    return { synced: true, totalSynced, summary };
  } catch (err) {
    return { synced: false, error: err.message };
  } finally {
    connection.release();
    isSyncRunning = false;
  }
}

function triggerBatchSync() {
  setImmediate(() => {
    syncPendingToSupabase().catch(() => {});
  });
}

async function startSupabaseReplicator() {
  if (!SUPABASE_URL || !SUPABASE_KEY) {
    return;
  }

  try {
    await ensureSyncColumns();
    await syncPendingToSupabase();

    if (syncTimer) clearInterval(syncTimer);
    syncTimer = setInterval(() => {
      syncPendingToSupabase().catch(() => {});
    }, SYNC_INTERVAL_MS);
  } catch (err) {
  }
}

module.exports = {
  startSupabaseReplicator,
  startPeriodicSync: startSupabaseReplicator,
  syncPendingToSupabase,
  triggerBatchSync,
  REPLICATION_TABLES,
};
