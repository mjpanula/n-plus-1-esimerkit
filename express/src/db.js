// Tietokantayhteys, SQL-kyselyjen laskuri ja tietokannan alustus.
//
// Spring Bootissa yhteys konfiguroidaan application.propertiesissa. Tässä
// Sequelize-olio luodaan itse.

import { AsyncLocalStorage } from 'node:async_hooks';
import { readFileSync } from 'node:fs';
import sqlite3 from 'sqlite3';
import { Sequelize } from 'sequelize';

const DB_PATH = process.env.DB_PATH ?? 'names.db';
const SHOW_SQL = (process.env.SHOW_SQL ?? 'true') === 'true';

// ---------------------------------------------------------------------------
// SQL-kyselyjen laskuri
// ---------------------------------------------------------------------------
// Node.js käsittelee kaikki pyynnöt yhdessä säikeessä (event loop), joten
// Javan ThreadLocal ei toimisi. AsyncLocalStorage seuraa asynkronista
// suoritusketjua (await, callbackit). Sen avulla jokaisella pyynnöllä on
// oma "pyyntökohtainen muuttuja". app.js:n middleware luo listan.
export const queryLog = new AsyncLocalStorage();

// Sequelize kutsuu logging-funktiota jokaiselle SQL-lauseelle
// (vrt. Hibernaten StatementInspector ja spring.jpa.show-sql=true).
function logSql(message) {
  const sql = message.replace(/^Executing \([^)]*\): /, '');
  queryLog.getStore()?.push(sql);
  if (SHOW_SQL) console.log(sql);
}

export const sequelize = new Sequelize({
  dialect: 'sqlite',
  storage: DB_PATH,
  logging: logSql,
});

/**
 * Luo taulut ja lisää testidatan (vrt. spring.sql.init.mode=always).
 * Ajetaan sqlite3-ajurilla suoraan, koska Sequelize ajaa vain yhden
 * SQL-lauseen kerrallaan. Kaikki lauseet yhdessä transaktiossa (nopea).
 */
export function initDb() {
  const script = readFileSync('db/schema.sql', 'utf8') + readFileSync('db/data.sql', 'utf8');
  return new Promise((resolve, reject) => {
    const db = new sqlite3.Database(DB_PATH);
    db.exec(`BEGIN;\n${script}\nCOMMIT;`, (err) => {
      db.close();
      if (err) reject(err);
      else resolve();
    });
  });
}
