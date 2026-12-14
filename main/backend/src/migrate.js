import { readFile } from 'node:fs/promises';
import pg from 'pg';
if (!process.env.DATABASE_URL) throw new Error('DATABASE_URL is required');
const pool = new pg.Pool({ connectionString: process.env.DATABASE_URL, ssl: process.env.PGSSLMODE === 'disable' ? false : { rejectUnauthorized: true } });
try {
  for (const file of ['001_initial.sql', '002_payments.sql', '003_paypal.sql', '004_midtrans.sql', '005_wallet.sql']) {
    const sql = await readFile(new URL(`../migrations/${file}`, import.meta.url), 'utf8');
    await pool.query(sql);
    console.log(`Applied ${file}`);
  }
} finally { await pool.end(); }
