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
function bot(name) {
  return new Promise((resolve) => {
    const b = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, auth: 'offline', version: '1.21.11' });
    b.once('spawn', () => resolve(b)); b.once('error', (e) => { console.log('err', e.message); resolve(b); });
    setTimeout(() => resolve(b), 25000);
  });
}
(async () => {
  const A = await bot('Alpha'), B = await bot('Bravo');
  await sleep(1500);
  for (const b of [A, B]) { con('deop ' + b.username); con('clear ' + b.username); con('gamemode survival ' + b.username); }
  await sleep(1000);
  setMark();
  con('event create ffa 60 0 sword');
  ok(await waitLog(/is open for joining/, 240000), 'event open');
  for (const b of [A, B]) { b.chat('/event join'); await sleep(500); }
  await sleep(1500);
  setMark();
  con('event start');
  ok(await waitLog(/has started with/, 10000), 'started');
  await sleep(14000);
  ok(/\[pvp\] tracker interval (Alpha|Bravo) 2 -> 1/.test(since()), 'tracker interval 2 -> 1 for fighters');
  con('event status'); await sleep(800);
  ok(/PvP optimizer: .*fast crystals .*on.*\(2 fighting\)/.test(since()), 'status: ' + (since().match(/PvP optimizer:[^\n]*/) || [''])[0]);
  // --- hit registration: count position updates of Bravo seen by Alpha
  con('tp Bravo Alpha'); await sleep(1500);
  let n = 0;
  const count = (p) => { if (B.entity && p.entityId === B.entity.id) n++; };
  for (const ev of ['rel_entity_move', 'entity_move_look', 'entity_teleport', 'sync_entity_position', 'entity_position_sync']) A._client.on(ev, count);
  let dir = 0;
  const strafe = setInterval(() => { B.setControlState('left', dir % 2 === 0); B.setControlState('right', dir % 2 === 1); dir++; }, 400);
  await sleep(200); n = 0; await sleep(3000);
  clearInterval(strafe); B.clearControlStates();
  ok(n / 3 > 14, 'Alpha sees Bravo move ' + (n / 3).toFixed(1) + ' updates/s (vanilla ~10)');
  await sleep(1000);
  // --- knockback sync: hit Bravo while falling after a jump
  setMark();
  let vel = null;
  B._client.on('entity_velocity', (p) => { if (p.entityId === B.entity.id) vel = p; });
  B.setControlState('jump', true); await sleep(60); B.setControlState('jump', false);
  for (let i = 0; i < 40 && !(B.entity.velocity.y < -0.05); i++) await sleep(10);
  con('damage Bravo 1 minecraft:player_attack by Alpha');
  await sleep(1200);
  ok(/\[pvp\] knockback sync Bravo/.test(since()), 'knockback sync on a falling hit: ' + (since().match(/\[pvp\] knockback sync[^\n]*/) || ['none'])[0]);
  const vy = vel ? (vel.velocity ? vel.velocity.y : vel.velocityY / 8000) : null;
  ok(vy !== null && vy > 0.3, 'Bravo got ground knockback y=' + vy);
  await sleep(1500);
  // --- fast crystals
  con('effect give Alpha weakness 60 255 true');
  con('item replace entity Alpha weapon.mainhand with air');
  con('execute at Alpha run setblock ~2 ~-1 ~ obsidian');
  con('execute at Alpha run summon end_crystal ~2.5 ~ ~0.5 {ShowBottom:0b}');
  await sleep(1500);
  const cr = Object.values(A.entities).find((e) => e.name === 'end_crystal');
  ok(!!cr, 'crystal near Alpha');
  let destroyed = 0, respawned = 0;
  A._client.on('entity_destroy', (p) => { if (cr && p.entityIds.includes(cr.id)) destroyed++; });
  A._client.on('spawn_entity', (p) => { if (cr && p.entityId === cr.id) respawned++; });
  setMark();
  if (cr) { await A.lookAt(cr.position.offset(0, 1, 0)); A.attack(cr); }
  await sleep(1200);
  ok(/\[pvp\] crystal \d+ hidden/.test(since()) && destroyed >= 1, 'crystal hidden for the attacker at once (' + destroyed + ')');
  ok(/\[pvp\] crystal \d+ resent to Alpha/.test(since()) && respawned >= 1, 'hit did not count (weakness) -> crystal shown again (' + respawned + ')');
  con('effect clear Alpha'); con('item replace entity Alpha weapon.mainhand with stone_sword'); await sleep(800);
  setMark();
  const cr2 = Object.values(A.entities).find((e) => e.name === 'end_crystal');
  if (cr2) { await A.lookAt(cr2.position.offset(0, 1, 0)); A.attack(cr2); }
  await sleep(1500);
  ok(/\[pvp\] crystal \d+ hidden/.test(since()) && !/resent/.test(since()) && !Object.values(A.entities).some((e) => e.name === 'end_crystal'), 'real hit: crystal exploded, no resend');
  // --- fast anchors
  con('execute at Alpha run setblock ~ ~-1 ~2 obsidian');
  con('execute at Alpha run setblock ~ ~ ~2 respawn_anchor');
  con('item replace entity Alpha weapon.mainhand with glowstone 4');
  await sleep(1200);
  const ap = A.entity.position.floored().offset(0, 0, 2);
  const blk = A.blockAt(ap);
  ok(blk && blk.name === 'respawn_anchor', 'anchor placed');
  await A.lookAt(ap.offset(0.5, 0.5, 0.5)); await A.activateBlock(blk).catch(() => {}); await sleep(800);
  ok(A.blockAt(ap).getProperties().charges >= 1, 'anchor charged: ' + JSON.stringify(A.blockAt(ap).getProperties()));
  con('item replace entity Alpha weapon.mainhand with stone_sword'); await sleep(800);
  setMark();
  await A.activateBlock(A.blockAt(ap)).catch(() => {}); await sleep(1500);
  ok(/\[pvp\] anchor -?\d+ -?\d+ -?\d+ hidden/.test(since()), 'anchor hidden for the clicker at once');
  ok(A.blockAt(ap).name !== 'respawn_anchor', 'anchor exploded (' + A.blockAt(ap).name + ')');
  ok(!/Exception|ERROR/.test(log().replace(/\x1b\[[0-9;]*m/g, '').replace(/Failed to parse packetevents version[\s\S]*?releases\/latest/, '')), 'no errors in the log');
  con('event stop'); con('event cancel'); await sleep(3000);
  console.log(failed ? 'FAILED ' + failed : 'ALL PASSED');
  A.quit(); B.quit(); process.exit(0);
})();
