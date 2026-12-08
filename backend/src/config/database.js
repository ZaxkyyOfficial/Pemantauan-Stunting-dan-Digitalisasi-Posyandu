const path = require('path');
const mysql = require('mysql2/promise');
require('dotenv').config({ path: path.join(__dirname, '..', '..', '.env') });

const promisePool = mysql.createPool({
  host: process.env.DB_HOST || '127.0.0.1',
  port: parseInt(process.env.DB_PORT, 10) || 3306,
  user: process.env.DB_USER || 'root',
  password: process.env.DB_PASSWORD || '',
  database: process.env.DB_NAME || 'db_posyandu_stunting',
  waitForConnections: true,
  connectionLimit: 20,
  queueLimit: 0,
  enableKeepAlive: true,
  keepAliveInitialDelay: 10000,
  timezone: '+07:00',
  dateStrings: true,
});

async function testConnection() {
  const connection = await promisePool.getConnection();
  connection.release();
  return true;
}

const dbWrapper = {
  execute: (...args) => promisePool.execute(...args),
  query: (...args) => promisePool.query(...args),
  getConnection: (...args) => promisePool.getConnection(...args),
  end: (...args) => promisePool.end(...args),
  pool: promisePool,
  testConnection,
};

module.exports = dbWrapper;
