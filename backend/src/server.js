const path = require('path');
require('dotenv').config({ path: path.join(__dirname, '..', '.env') });

const app = require('./app');
const { testConnection } = require('./config/database');
const { startSupabaseReplicator } = require('./services/supabaseSyncService');
const { ensureEnhancedSchema } = require('./config/migrateSchema');

const PORT = process.env.PORT || 3000;

async function startServer() {
  await testConnection();
  await ensureEnhancedSchema().catch(() => {});
  startSupabaseReplicator();

  app.listen(PORT, '0.0.0.0', () => {
    process.stdout.write(`Server TumbuhSehat aktif di http://localhost:${PORT}\n`);
  });
}

if (require.main === module) {
  startServer().catch((err) => {
    console.error('Gagal menjalankan server:', err.message);
    process.exit(1);
  });
}

module.exports = app;
