// Rank hosting: monthly quota, prize forced off, limited panel.
const mineflayer = require('mineflayer');
const fs = require('fs');
const PORT = +(process.env.BOT_PORT || 25565);
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let failed = 0;
const ok = (c, m) => { console.log((c ? 'PASS ' : 'FAIL ') + m); if (!c) failed++; };
const con = (c) => fs.appendFileSync('server.in', c + '\n');
const log = () => fs.readFileSync('server.log', 'utf8');
let mark = 0;
const since = () => log().slice(mark).replace(/\x1b\[[0-9;]*m/g, '');
const setMark = () => { mark = log().length; };
const waitLog = async (re, ms = 15000) => { const t = Date.now(); while (Date.now() - t < ms) { if (re.test(since())) return true; await sleep(200); } return false; };
function bot(name) {
  return new Promise((resolve) => {
    const b = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, auth: 'offline', version: '1.21.11' });
    b.msgs = []; b.on('messagestr', (m) => b.msgs.push(m));
    b.once('spawn', () => resolve(b)); setTimeout(() => resolve(b), 25000);
  });
}
const winTitle = (b) => b.currentWindow ? JSON.stringify(b.currentWindow.title) : '';
const lore = (it) => { try { return JSON.stringify(it.components || it.nbt || ''); } catch (e) { return ''; } };
(async () => {
  try { fs.unlinkSync('plugins/ChickenSMPEvents/hosted.yml'); } catch (e) {}
  con('deop RankHost'); con('deop Guest');
  const A = await bot('RankHost'); const B = await bot('Guest');
  await sleep(1500);
  A.msgs = []; A.chat('/event host'); await sleep(1500);
  ok(A.msgs.some((m) => /rank perk/i.test(m)), 'no rank: perk info shown: ' + A.msgs.join(' | '));
  ok(!A.currentWindow, 'no rank: no menu');
  con('permgrant RankHost chickensmp.events.host.monthly.1'); await sleep(800);
  A.chat('/event host'); await sleep(1500);
  ok(/Event host/.test(winTitle(A)), 'rank: host menu opens ' + winTitle(A));
  const info = A.currentWindow && A.currentWindow.slots[36];
  ok(info && /YOUR EVENTS/.test(lore(info)), 'rank: quota item shown');
  setMark();
  await A.clickWindow(13, 0, 0); await sleep(1200); // spleef
  ok(/setup/.test(winTitle(A)), 'rank: setup opens ' + winTitle(A));
  const slots = A.currentWindow.slots;
  const prizeItem = slots.find((s) => s && /PRIZE/.test(lore(s)));
  ok(prizeItem && /Only staff events have prizes/.test(lore(prizeItem)), 'rank: prize locked');
  await A.clickWindow(49, 0, 0); await sleep(500);
  ok(await waitLog(/is open for joining/, 60000), 'rank: event created');
  const st = log();
  B.chat('/event join'); A.chat('/event join'); await sleep(1500);
  // manage panel: staff-only buttons locked
  A.chat('/event host'); await sleep(1200);
  await A.clickWindow(40, 0, 0); await sleep(1200);
  ok(/Manage event/.test(winTitle(A)), 'rank: own event manage opens ' + winTitle(A));
  ok(A.currentWindow && /STAFF ONLY/.test(lore(A.currentWindow.slots[29])), 'rank: heal locked');
  // guest can't manage
  B.chat('/event host'); await sleep(1200);
  ok(!B.currentWindow || !/Manage/.test(winTitle(B)), 'guest: no manage');
  setMark();
  await A.clickWindow(19, 0, 0); await sleep(500); // start now
  ok(await waitLog(/hosted a rank event \(1 this month\)/, 15000), 'rank: charged when started');
  A.closeWindow && A.currentWindow && A.closeWindow(A.currentWindow);
  con('event stop'); await sleep(8000);
  A.msgs = []; A.chat('/event host'); await sleep(1500);
  ok(A.msgs.some((m) => /hosted all 1/.test(m)), 'rank: quota used up: ' + A.msgs.slice(-2).join(' | '));
  ok(/month: '?20\d\d-\d\d'?/.test(fs.readFileSync('plugins/ChickenSMPEvents/hosted.yml', 'utf8')), 'hosted.yml written');
  console.log(failed ? 'SOME FAILED' : 'ALL PASSED');
  process.exit(0);
})();
