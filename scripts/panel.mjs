// Runs a list of operations on the PenguHost panel (Pterodactyl client API, panel.penguhost.com) from GitHub Actions.
// Needs env PANEL_KEY (repo secret, set by the owner) and OPS (JSON array). Writes panel-out.txt.
//
// ops: {"cmd":"list"} | {"cmds":["a","b"]} | {"wait":5} | {"ls":"/plugins"} | {"read":"/plugins/x/config.yml"}
//      {"pull":{"url":"https://raw...jar","dir":"/plugins","name":"X.jar"}}
//      {"rename":{"root":"/plugins","from":"a.jar","to":"a.jar.disabled"}}
//      {"write":{"path":"/plugins/x/config.yml","repo":"server-config/x/config.yml"}}   (file from this repo)
//      {"copy":{"path":"/plugins/x/config.yml","to":"config.yml.bak-2026-12-03"}}      (backup next to it)
//      {"restart":true}  only if nobody is online (add "force":true to skip the check)
//      {"log":"/logs/2026-12-03-3.log.gz","grep":"regex"}  download (gunzip) a log, optional filter
//      {"api":{"method":"GET","path":"/backups"}}  raw client API call (path relative to the server, '' = server)
//      {"until":"Done (","timeout":240}  wait for a console line
import fs from 'node:fs';
import WebSocket from 'ws';

const HOST = process.env.PANEL_HOST || 'https://panel.penguhost.com';
const BASE = HOST + '/api/client/servers/' + (process.env.PANEL_SERVER || 'b11147a6');
const KEY = process.env.PANEL_KEY;
const out = [];
const log = (s) => { const l = `[${new Date().toISOString().slice(11, 19)}] ${s}`; out.push(l); console.log(l); };
const console_ = [];
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const strip = (s) => s.replace(/\x1b\[[0-9;]*[A-Za-z]/g, '').replace(/§./g, '');

async function api(path, opt = {}) {
  const res = await fetch(BASE + path, {
    ...opt,
    headers: { Authorization: 'Bearer ' + KEY, Accept: 'application/json', 'Content-Type': opt.raw ? 'text/plain' : 'application/json', ...(opt.headers || {}) },
  });
  const text = await res.text();
  if (!res.ok) throw new Error(`${opt.method || 'GET'} ${path} -> ${res.status} ${text.slice(0, 300)}`);
  return text;
}

let ws;
async function connect() {
  const { data } = JSON.parse(await api('/websocket'));
  ws = new WebSocket(data.socket, { origin: HOST });
  ws.on('open', () => ws.send(JSON.stringify({ event: 'auth', args: [data.token] })));
  ws.on('message', async (m) => {
    const e = JSON.parse(m.toString());
    if (e.event === 'console output') for (const a of e.args) console_.push(strip(a));
    if (e.event === 'token expiring' || e.event === 'token expired') {
      const t = JSON.parse(await api('/websocket')).data.token;
      ws.send(JSON.stringify({ event: 'auth', args: [t] }));
    }
  });
  ws.on('error', (err) => log('websocket error: ' + err.message));
  await sleep(2000);
}

async function cmd(c) {
  const mark = console_.length;
  await api('/command', { method: 'POST', body: JSON.stringify({ command: c }) });
  await sleep(1500); // LuckPerms drops edits sent faster than ~1/s
  log('> ' + c);
  for (const l of console_.slice(mark)) out.push('    ' + l);
}

async function online() {
  const mark = console_.length;
  await api('/command', { method: 'POST', body: JSON.stringify({ command: 'list' }) });
  for (let i = 0; i < 10; i++) {
    await sleep(700);
    for (const l of console_.slice(mark)) {
      const m = l.match(/There are (\d+) of a max/);
      if (m) return { n: +m[1], line: l };
    }
  }
  return null;
}

async function until(text, timeout = 240) {
  const mark = console_.length;
  const end = Date.now() + timeout * 1000;
  while (Date.now() < end) {
    const hit = console_.slice(mark).find((l) => l.includes(text));
    if (hit) { log('seen: ' + hit); return true; }
    await sleep(1000);
  }
  log(`not seen within ${timeout}s: ${text}`);
  return false;
}

const enc = (p) => encodeURIComponent(p);
const ops = JSON.parse(process.env.OPS || '[]');
let failed = false;
try {
  if (!KEY) throw new Error('Secret PANEL_KEY is missing');
  await connect();
  const st = JSON.parse(await api('/resources')).attributes;
  log(`server state: ${st.current_state}, ram ${(st.resources.memory_bytes / 1e9).toFixed(1)} GB, disk ${(st.resources.disk_bytes / 1e9).toFixed(1)} GB`);
  for (const op of ops) {
    if (op.cmd) await cmd(op.cmd);
    else if (op.cmds) for (const c of op.cmds) await cmd(c);
    else if (op.wait) { const mark = console_.length; await sleep(op.wait * 1000); log(`waited ${op.wait}s`); for (const l of console_.slice(mark)) out.push('    ' + l); }
    else if (op.ls) {
      const d = JSON.parse(await api('/files/list?directory=' + enc(op.ls))).data;
      log('ls ' + op.ls);
      for (const f of d) out.push(`    ${f.attributes.is_file ? ' ' : 'd'} ${String(f.attributes.size).padStart(10)}  ${f.attributes.modified_at.slice(0, 16)}  ${f.attributes.name}`);
    } else if (op.read) {
      const t = await api('/files/contents?file=' + enc(op.read));
      log(`read ${op.read} (${t.length} chars)`);
      out.push('-----8<-----', t.length > 200000 ? t.slice(-200000) : t, '-----8<-----');
    } else if (op.log) {
      const u = JSON.parse(await api('/files/download?file=' + enc(op.log))).attributes.url;
      let buf = Buffer.from(await (await fetch(u)).arrayBuffer());
      if (op.log.endsWith('.gz')) buf = (await import('node:zlib')).gunzipSync(buf);
      let t = buf.toString('utf8');
      if (op.grep) t = t.split('\n').filter((l) => new RegExp(op.grep, 'i').test(l)).join('\n');
      log(`log ${op.log} (${t.length} chars${op.grep ? ', grep ' + op.grep : ''})`);
      out.push('-----8<-----', t.length > 200000 ? t.slice(-200000) : t, '-----8<-----');
    } else if (op.save) {
      // download a (binary) server file into the repo checkout; the workflow pushes it to panel-log/files/
      const u = JSON.parse(await api('/files/download?file=' + enc(op.save))).attributes.url;
      const buf = Buffer.from(await (await fetch(u)).arrayBuffer());
      fs.mkdirSync('/tmp/log/files', { recursive: true });
      const name = op.as || op.save.split('/').filter(Boolean).join('__');
      fs.writeFileSync('/tmp/log/files/' + name, buf);
      log(`saved ${op.save} (${buf.length} bytes) -> files/${name}`);
    } else if (op.fetch) {
      // download any URL into panel-log/files/ (e.g. the resource pack)
      const buf = Buffer.from(await (await fetch(op.fetch)).arrayBuffer());
      fs.mkdirSync('/tmp/log/files', { recursive: true });
      fs.writeFileSync('/tmp/log/files/' + op.as, buf);
      log(`fetched ${op.fetch} (${buf.length} bytes) -> files/${op.as}`);
    } else if (op.api) {
      // raw client API call: {api:{method:'GET',path:'/backups',body:{...}}} (path relative to the server)
      const r = await api(op.api.path, op.api.body ? { method: op.api.method || 'POST', body: JSON.stringify(op.api.body) } : { method: op.api.method || 'GET' });
      log(`api ${op.api.method || 'GET'} ${op.api.path}`); out.push(r.slice(0, 20000));
    } else if (op.replace) {
      // in-place text edit of a server file: {replace: path, from: regex, to: text}
      const t = await api('/files/contents?file=' + enc(op.replace));
      const n = t.replace(new RegExp(op.from, 'm'), op.to);
      if (n === t) log(`replace ${op.replace}: no match for ${op.from}`);
      else { await api('/files/write?file=' + enc(op.replace), { method: 'POST', body: n, raw: true }); log(`replace ${op.replace}: ${op.from} -> ${op.to}`); }
    } else if (op.pull) {
      await api('/files/pull', { method: 'POST', body: JSON.stringify({ url: op.pull.url, directory: op.pull.dir, filename: op.pull.name, use_header: false, foreground: true }) });
      log(`pulled ${op.pull.url} -> ${op.pull.dir}/${op.pull.name}`);
    } else if (op.rename) {
      await api('/files/rename', { method: 'PUT', body: JSON.stringify({ root: op.rename.root, files: [{ from: op.rename.from, to: op.rename.to }] }) });
      log(`renamed ${op.rename.root}/${op.rename.from} -> ${op.rename.to}`);
    } else if (op.copy) {
      const t = await api('/files/contents?file=' + enc(op.copy.path));
      const dir = op.copy.path.slice(0, op.copy.path.lastIndexOf('/'));
      await api('/files/write?file=' + enc(dir + '/' + op.copy.to), { method: 'POST', body: t, raw: true });
      log(`backup ${op.copy.path} -> ${dir}/${op.copy.to}`);
    } else if (op.write) {
      const t = fs.readFileSync(op.write.repo, 'utf8');
      await api('/files/write?file=' + enc(op.write.path), { method: 'POST', body: t, raw: true });
      log(`wrote ${op.write.repo} -> ${op.write.path} (${t.length} chars)`);
    } else if (op.restart) {
      const o = await online();
      log('players: ' + (o ? o.line : 'unknown'));
      if (!op.force && (!o || o.n > 0)) throw new Error('restart refused: players online or count unknown');
      await api('/power', { method: 'POST', body: JSON.stringify({ signal: 'restart' }) });
      log('restart sent');
      await sleep(5000);
      try { ws.terminate(); } catch {}
      for (let i = 0; i < 20; i++) { try { await connect(); break; } catch { await sleep(5000); } }
    } else if (op.until) await until(op.until, op.timeout);
    else log('unknown op: ' + JSON.stringify(op));
  }
} catch (e) {
  failed = true;
  log('ERROR ' + e.message);
}
try { ws && ws.terminate(); } catch {}
fs.writeFileSync('panel-out.txt', out.join('\n') + '\n');
process.exit(failed ? 1 : 0);
