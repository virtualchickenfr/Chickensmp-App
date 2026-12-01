// Website/app login with the Minecraft name: the server shows a code in the game chat.
// Staff accounts can't use this; they log in with /app (old code login in app.js).
// First login of an account = verified: the server plugin gives the Verified tag.
import crypto from 'node:crypto';
import { getJson, putJson, delPath, sha, readBody, listPlayers } from './_store.js';

// Raw Redis command (same Upstash database as _store.js)
async function cmd(...args) {
  const url = process.env.KV_REST_API_URL || process.env.UPSTASH_REDIS_REST_URL || '';
  const token = process.env.KV_REST_API_TOKEN || process.env.UPSTASH_REDIS_REST_TOKEN || '';
  const r = await fetch(url, { method: 'POST', headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }, body: JSON.stringify(args) });
  const d = await r.json();
  if (d.error) throw new Error(d.error);
  return d.result;
}
const ALLOWED_IPS = (process.env.MC_SERVER_IPS || '45.93.248.37').split(',').map((x) => x.trim());

const STAFF_GROUPS = ['owner', 'dev', 'manager', 'admin', 'sr.mod', 'mod', 'helper', 'jr.helper', 'socialmedia'];
const CODE_ABC = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

function cors(res) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'POST, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type');
}

export default async function handler(req, res) {
  cors(res);
  if (req.method === 'OPTIONS') return res.status(204).end();
  if (req.method !== 'POST') return res.status(405).json({ error: 'method' });
  const action = String((req.query && req.query.action) || '');
  const body = readBody(req);

  // The game server picks up codes to show and accounts to verify (same secret as api/mc).
  if (action === 'inbox') {
    const ip = String(req.headers['x-real-ip'] || String(req.headers['x-forwarded-for'] || '').split(',')[0]).trim();
    if (!ALLOWED_IPS.includes(ip)) return res.status(403).json({ error: 'ip' });
    const reg = await getJson('server/secret.json');
    if (!reg || reg.hash !== sha(String(body.secret || ''))) return res.status(401).json({ error: 'secret' });
    let items = [];
    try { items = (await cmd('LPOP', 'inbox', '50')) || []; } catch { items = []; }
    const out = items.map((x) => { try { return JSON.parse(x); } catch { return null; } }).filter(Boolean);
    return res.json({ ok: true, items: out });
  }

  if (action === 'start') {
    const name = String(body.name || '').trim();
    if (!/^\.?[A-Za-z0-9_]{2,16}$/.test(name)) return res.status(400).json({ error: 'name' });
    const ok = await cmd('SET', `rl/login/${sha(name.toLowerCase())}`, '1', 'EX', '30', 'NX');
    if (!ok) return res.status(429).json({ error: 'wait' });
    const p = (await listPlayers()).find((x) => x && x.name && x.name.toLowerCase() === name.toLowerCase());
    if (!p) return res.status(404).json({ error: 'unknown' });
    const groups = [p.rank, ...(p.groups || [])].filter(Boolean).map((g) => String(g).toLowerCase());
    if (groups.some((g) => STAFF_GROUPS.includes(g))) return res.status(403).json({ error: 'staff' });
    let code = '';
    for (const b of crypto.randomBytes(6)) code += CODE_ABC[b % CODE_ABC.length];
    await putJson(`codes/${sha(code)}.json`, { uuid: p.uuid, name: p.name, via: 'name', exp: Date.now() + 10 * 60 * 1000 }, { ex: 600 });
    await cmd('RPUSH', 'inbox', JSON.stringify({ type: 'code', uuid: p.uuid, name: p.name, code }));
    return res.json({ ok: true, name: p.name });
  }

  if (action === 'code') {
    const code = String(body.code || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
    if (code.length < 6) return res.status(400).json({ error: 'invalid' });
    const key = `codes/${sha(code)}.json`;
    const c = await getJson(key);
    if (!c || !c.exp || c.exp < Date.now()) return res.status(400).json({ error: 'invalid' });
    // A code from the name login only works together with that name.
    if (c.via === 'name' && String(body.name || '').toLowerCase() !== String(c.name).toLowerCase()) return res.status(400).json({ error: 'invalid' });
    await delPath(key);
    const token = crypto.randomBytes(32).toString('hex');
    await putJson(`tokens/${sha(token)}.json`, { uuid: c.uuid, name: c.name, createdAt: Date.now() });
    try {
      const first = await cmd('SET', `verified/${c.uuid}`, String(Date.now()), 'NX');
      if (first) await cmd('RPUSH', 'inbox', JSON.stringify({ type: 'verify', uuid: c.uuid, name: c.name }));
    } catch { /* the tag can be given later */ }
    return res.json({ token, uuid: c.uuid, name: c.name });
  }

  return res.status(400).json({ error: 'action' });
}
