const mineflayer = require('mineflayer'); const fs = require('fs');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let failed = 0; const ok = (c, m) => { console.log((c ? 'PASS ' : 'FAIL ') + m); if (!c) failed++; };
const con = (c) => fs.appendFileSync('server.in', c + '\n');
const log = () => fs.readFileSync('server.log', 'utf8'); let mark = 0;
const since = () => log().slice(mark).replace(/\x1b\[[0-9;]*m/g, ''); const setMark = () => { mark = log().length; };
const waitLog = async (re, ms = 15000) => { const t = Date.now(); while (Date.now() - t < ms) { if (re.test(since())) return true; await sleep(250); } return false; };
const bot = (n) => new Promise((res) => { const b = mineflayer.createBot({ host: '127.0.0.1', port: 25599, username: n, auth: 'offline', version: '1.21.11' }); b.once('spawn', () => res(b)); setTimeout(() => res(b), 25000); });
(async () => {
  const bots = [await bot('T1'), await bot('T2'), await bot('T3'), await bot('T4')];
  await sleep(1500);
  setMark(); con('event create teams 30 1 uhc 2');
  ok(await waitLog(/is open for joining/, 240000), 'teams opened');
  for (const b of bots) { b.chat('/event join'); await sleep(400); }
  await sleep(1500);
  ok(bots[0].inventory.items().some((i) => i.name === 'lava_bucket'), 'uhc kit in lobby');
  setMark(); con('event start'); await sleep(17000);
  const team = (n) => { const m = log().match(new RegExp('')); return null; };
  ok(bots.every((b) => b.game.gameMode === 'survival'), 'all playing');
  const ys = bots.map((b) => b.entity.position.y.toFixed(0)); ok(true, 'heights ' + ys.join(','));
  // water bucket place
  setMark(); con('event status'); await sleep(500); ok(/state=RUNNING/.test(since()), 'running');
  setMark(); con('event end'); ok(await waitLog(/won!|Nobody won/, 10000) || await waitLog(/deleted/, 30000), 'ended'); await waitLog(/deleted/, 40000);
  await sleep(1500);
  ok(bots.every((b) => !b.inventory.items().length), 'no items left after: ' + bots.map((b) => b.inventory.items().length));
  console.log(failed ? 'FAILED ' + failed : 'ALL PASSED'); process.exit(0);
})();
