// New PvP events: natural world, tier kits, kit sorting in the lobby, safety checks.
const mineflayer = require('mineflayer');
const fs = require('fs');
const PORT = 25599;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let failed = 0;
const ok = (c, m) => { console.log((c ? 'PASS ' : 'FAIL ') + m); if (!c) failed++; };
const con = (c) => fs.appendFileSync('server.in', c + '\n');
const log = () => fs.readFileSync('server.log', 'utf8');
let mark = 0;
const since = () => log().slice(mark).replace(/\x1b\[[0-9;]*m/g, '');
const setMark = () => { mark = log().length; };
const waitLog = async (re, ms = 15000) => { const t = Date.now(); while (Date.now() - t < ms) { if (re.test(since())) return true; await sleep(250); } return false; };
const names = (b) => b.inventory.items().map((i) => i.name + 'x' + i.count);
const has = (b, n) => b.inventory.items().some((i) => i.name === n);
const slotName = (b, s) => { const it = b.inventory.slots[s]; return it ? it.name : null; }; // mineflayer window slots: 36-44 hotbar, 9-35 main, 45 offhand
function bot(name) {
  return new Promise((resolve) => {
    const b = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, auth: 'offline', version: '1.21.11' });
    b.msgs = []; b.on('messagestr', (m) => b.msgs.push(m));
    b.once('spawn', () => resolve(b)); b.once('error', (e) => { console.log('err', e.message); resolve(b); });
    setTimeout(() => resolve(b), 25000);
  });
}
(async () => {
  const A = await bot('Alpha'), B = await bot('Bravo'), C = await bot('Charlie');
  await sleep(1500);
  for (const b of [A, B, C]) { con('deop ' + b.username); con('clear ' + b.username); con('give ' + b.username + ' diamond 5'); con('gamemode survival ' + b.username); }
  con('kill @e[type=minecraft:item]');
  await sleep(1500);
  setMark();
  const t0 = Date.now();
  con('event create ffa 60 0 crystal');
  ok(await waitLog(/is open for joining/, 240000), 'event opened (natural world) in ' + ((Date.now() - t0) / 1000).toFixed(0) + 's');
  ok(/Event arena at -?\d+ -?\d+/.test(since()), 'land spot found: ' + (since().match(/Event arena at [^\n]*/) || [''])[0]);
  for (const b of [A, B, C]) { b.chat('/event join'); await sleep(500); }
  await sleep(2000);
  ok(A.entity.position.y > 299, 'in the sky lobby (y ' + A.entity.position.y.toFixed(1) + ')');
  ok(has(A, 'end_crystal') && has(A, 'totem_of_undying') && has(A, 'respawn_anchor') && !has(A, 'diamond'), 'crystal kit preview in the lobby: ' + names(A).slice(0, 8).join(','));
  ok(slotName(A, 36) === 'netherite_sword' && slotName(A, 37) === 'ender_pearl', 'default layout: sword slot 1, pearl slot 2');
  // sort: swap hotbar 1 and 2 (window slots 36/37)
  await A.clickWindow(36, 0, 0); await sleep(300); await A.clickWindow(37, 0, 0); await sleep(300); await A.clickWindow(36, 0, 0); await sleep(500);
  ok(slotName(A, 36) === 'ender_pearl' && slotName(A, 37) === 'netherite_sword', 'Alpha swapped sword and pearl');
  // armour locked
  await A.clickWindow(6, 0, 0); await sleep(500); // chestplate slot
  ok(A.inventory.slots[6] && A.inventory.slots[6].name === 'netherite_chestplate', 'armour stays on (' + (A.inventory.slots[6] || {}).name + ')');
  try { A.closeWindow(A.currentWindow || A.inventory); } catch (e) {}
  await sleep(300);
  // items don't work in the lobby: pearl
  const pearlSlot = A.inventory.slots.findIndex((s) => s && s.name === 'ender_pearl');
  const y1 = A.entity.position.y;
  const pearls0 = A.inventory.items().filter((i) => i.name === 'ender_pearl').reduce((a, i) => a + i.count, 0);
  if (pearlSlot >= 36 && pearlSlot <= 44) { A.setQuickBarSlot(pearlSlot - 36); await sleep(300); A.activateItem(); await sleep(1500); }
  ok(A.inventory.items().filter((i) => i.name === 'ender_pearl').reduce((a, i) => a + i.count, 0) === pearls0, 'pearl can not be thrown in the lobby');
  // drop blocked
  A.setQuickBarSlot(0); await sleep(200); A.tossStack(A.inventory.slots[36]).catch(() => {}); await sleep(800);
  ok(slotName(A, 36) === 'ender_pearl', 'dropping blocked');
  setMark();
  con('event start');
  ok(await waitLog(/has started with/, 10000), 'started');
  await sleep(9500);
  ok(slotName(A, 36) === 'ender_pearl' && slotName(A, 37) === 'netherite_sword', 'Alpha got the kit in HIS order: ' + slotName(A, 36) + ',' + slotName(A, 37));
  ok(slotName(B, 36) === 'netherite_sword', 'Bravo default order');
  const lay = 'plugins/ChickenSMPEvents/layouts/' + A.player.uuid + '.yml';
  ok(fs.existsSync(lay) && /crystal_v2:/.test(fs.readFileSync(lay, 'utf8')), 'layout saved: ' + (fs.existsSync(lay) ? fs.readFileSync(lay, 'utf8').replace(/\n/g, ' ').slice(0, 80) : 'missing'));
  ok(A.entity.position.y < 260 && A.entity.position.y > -60, 'players on the terrain (y ' + A.entity.position.y.toFixed(1) + ')');
  con('execute as Alpha at @s run data get block ~ ~-1 ~'); 
  ok(A.game.gameMode === 'survival', 'survival mode in game');
  await sleep(3500); // countdown end
  // totem pops
  setMark();
  con('damage Bravo 500 minecraft:player_attack by Alpha');
  await sleep(1500);
  ok(!/Bravo is out/.test(since()) && B.game.gameMode === 'survival', 'totem saved Bravo (' + B.game.gameMode + ')');
  ok(!(B.inventory.slots[45] && B.inventory.slots[45].name === 'totem_of_undying'), 'offhand totem used');
  // place obsidian in the game
  const obs = B.inventory.slots.findIndex((s) => s && s.name === 'obsidian');
  ok(obs >= 0, 'Bravo has obsidian');
  setMark();
  con('execute in ' + (log().match(/created by \S+ in world (chickensmp_event_\w+)/g).pop().split(' ').pop().replace('chickensmp', 'minecraft:chickensmp')) + ' run worldborder get');
  await sleep(800);
  ok(/border is currently (\d+)/.test(since()) && +since().match(/border is currently ([\d.]+)/)[1] < 200, 'world border set: ' + (since().match(/border is currently [^\n]*/) || [''])[0]);
  // explosions break blocks in the game (inside the border)
  con('execute at Alpha run fill ~6 ~ ~-1 ~8 ~2 ~1 minecraft:stone');
  await sleep(500);
  con('execute at Alpha run summon minecraft:tnt ~7 ~1 ~ {fuse:1}');
  await sleep(1500);
  setMark();
  con('execute at Alpha unless block ~7 ~1 ~ minecraft:stone run seed');
  await sleep(800);
  ok(/Seed:/.test(since()), 'explosion broke blocks');
  // cancel -> everything back
  // second lethal hit without totem in hand -> out (not dead)
  setMark();
  con('item replace entity Bravo weapon.offhand with air');
  con('clear Bravo totem_of_undying');
  await sleep(500);
  con('damage Bravo 500 minecraft:player_attack by Alpha');
  ok(await waitLog(/Bravo is out/, 5000), 'Bravo knocked out without totem');
  // place a block in the game
  const blk = A.inventory.slots.findIndex((s) => s && s.name === 'obsidian');
  setMark();
  con('event cancel');
  ok(await waitLog(/deleted/, 40000), 'event world deleted');
  await sleep(1500);
  for (const b of [A, B, C]) ok(names(b).join() === 'diamondx5', b.username + ' got exactly his items back: ' + names(b));
  console.log(failed ? 'FAILED ' + failed : 'ALL PASSED');
  process.exit(0);
})();
