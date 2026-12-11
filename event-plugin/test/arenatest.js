const mineflayer = require('mineflayer');
const fs = require('fs');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let failed = 0;
const ok = (c, m) => { console.log((c ? 'PASS ' : 'FAIL ') + m); if (!c) failed++; };
const con = (c) => fs.appendFileSync('server.in', c + '\n');
const log = () => fs.readFileSync('server.log', 'utf8');
let mark = 0;
const since = () => log().slice(mark).replace(/\x1b\[[0-9;]*m/g, '');
const setMark = () => { mark = log().length; };
const waitLog = async (re, ms = 15000) => { const t = Date.now(); while (Date.now() - t < ms) { if (re.test(since())) return true; await sleep(250); } return false; };
function bot(name) {
  return new Promise((resolve) => {
    const b = mineflayer.createBot({ host: '127.0.0.1', port: 25599, username: name, auth: 'offline', version: '1.21.11' });
    b.once('spawn', () => resolve(b)); b.once('error', (e) => { console.log('err', e.message); resolve(b); });
    setTimeout(() => resolve(b), 25000);
  });
}
async function round(bots, cmd, label, teams) {
  setMark();
  con(cmd);
  ok(await waitLog(/is open for joining/, 60000), label + ': arena built and open');
  for (const b of bots) { b.chat('/event join'); await sleep(400); }
  await sleep(1500);
  setMark(); con('event start');
  ok(await waitLog(/has started with/, 10000), label + ': started');
  await sleep(7000);
  for (const b of bots) {
    const p = b.entity.position;
    const d = Math.hypot(p.x, p.z);
    ok(p.y >= 64.9 && p.y <= 67.1 && d < 54, label + ': ' + b.username + ' on the arena floor (' + p.x.toFixed(1) + ' ' + p.y.toFixed(1) + ' ' + p.z.toFixed(1) + ', r ' + d.toFixed(1) + ')');
  }
  if (teams) {
    const [A, B] = bots;
    const a = Math.atan2(A.entity.position.z, A.entity.position.x), c = Math.atan2(B.entity.position.z, B.entity.position.x);
    let diff = Math.abs(a - c); if (diff > Math.PI) diff = 2 * Math.PI - diff;
    ok(diff > 2.5, label + ': teams start at opposite gates (' + (diff * 180 / Math.PI).toFixed(0) + ' deg)');
  }
  return bots;
}
(async () => {
  const A = await bot('Alpha'), B = await bot('Bravo');
  await sleep(1500);
  for (const b of [A, B]) { con('deop ' + b.username); con('clear ' + b.username); con('gamemode survival ' + b.username); }
  await sleep(1000);
  await round([A, B], 'event create ffa 60 2 crystal 2 prize arena', 'FFA large', false);
  // floor protection: dig the block under Alpha
  const under = A.blockAt(A.entity.position.offset(0, -1, 0));
  const name0 = under && under.name;
  try { A.setQuickBarSlot(0); await A.dig(under, true); } catch (e) {}
  await sleep(800);
  ok(A.blockAt(under.position).name === name0, 'arena floor can not be broken (' + name0 + ' -> ' + A.blockAt(under.position).name + ')');
  // place obsidian + crystal explosion keeps the floor
  con('execute at Alpha run setblock ~2 ~ ~ obsidian'); await sleep(500);
  con('execute at Alpha run summon end_crystal ~2.5 ~1 ~0.5'); await sleep(800);
  const fl = A.blockAt(A.entity.position.offset(2, -1, 0)).name;
  const cr = Object.values(A.entities).find((e) => e.name === 'end_crystal');
  if (cr) { await A.lookAt(cr.position.offset(0, 1, 0)); A.attack(cr); }
  await sleep(1500);
  ok(A.blockAt(A.entity.position.offset(2, -1, 0)).name === fl, 'crystal explosion did not hole the floor (' + fl + ')');
  setMark(); con('event status'); await sleep(800);
  ok(/world=chickensmp_event_/.test(since()), 'status ok');
  con('event end'); await sleep(1200); con('event end'); await sleep(13000);
  await round([A, B], 'event create teams 60 0 sword 2 prize arena', 'Teams small', true);
  con('event end'); await sleep(1200); con('event end'); await sleep(13000);
  await round([A, B], 'event create ffa 60 1 sword', 'FFA vanilla world (unchanged)', false).catch(() => {});
  con('event cancel'); await sleep(3000);
  const L = log().replace(/\x1b\[[0-9;]*m/g, '').split('\n').filter((l) => /ERROR|Exception/.test(l) && !/packetevents version|api\.github|403/.test(l));
  ok(L.length === 0, 'no errors: ' + L.slice(0, 3).join(' | '));
  console.log(failed ? 'FAILED ' + failed : 'ALL PASSED');
  A.quit(); B.quit(); process.exit(0);
})();
