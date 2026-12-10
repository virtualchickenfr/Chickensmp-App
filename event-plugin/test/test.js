// Integration test for ChickenSMPEvents with real bots on a Paper 1.21.11 server.
// Run from the server folder (server.in = console, server.log = log).
const mineflayer = require('mineflayer');
const fs = require('fs');
const VERSION = process.env.BOT_VERSION || '1.21.11';
const PORT = +(process.env.BOT_PORT || 25565);
const HOST = process.env.BOT_HOST || '127.0.0.1';
const ONLY = process.env.ONLY ? process.env.ONLY.split(',') : null;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let failed = 0;
const ok = (c, m) => { console.log((c ? 'PASS ' : 'FAIL ') + m); if (!c) failed++; };
const con = (c) => fs.appendFileSync('server.in', c + '\n');
const log = () => fs.readFileSync('server.log', 'utf8');
let mark = 0;
const since = () => log().slice(mark).replace(/\x1b\[[0-9;]*m/g, '');
const setMark = () => { mark = log().length; };
const waitLog = async (re, ms = 15000) => { const t = Date.now(); while (Date.now() - t < ms) { if (re.test(since())) return true; await sleep(200); } return false; };
const waitFor = async (fn, ms = 10000) => { const t = Date.now(); while (Date.now() - t < ms) { try { if (fn()) return true; } catch (e) {} await sleep(200); } return false; };
const names = (b) => b.inventory.items().map((i) => i.name + 'x' + i.count);
const has = (b, n) => b.inventory.items().some((i) => i.name === n);
const count = (b, n) => b.inventory.items().filter((i) => i.name === n).reduce((a, i) => a + i.count, 0);
const worldName = () => { const m = since().match(/created by \S+ in world (chickensmp_event_\w+)/) || log().match(/created by \S+ in world (chickensmp_event_\w+)(?![\s\S]*created by)/); return m ? m[1] : null; };
const run = (name) => !ONLY || ONLY.includes(name);

function bot(name) {
  return new Promise((resolve) => {
    const b = mineflayer.createBot({ host: HOST, port: PORT, username: name, auth: 'offline', version: VERSION });
    b.msgs = [];
    b.on('messagestr', (m) => b.msgs.push(m));
    b.once('spawn', () => resolve(b));
    b.once('error', (e) => { console.log('bot error', name, e.message); resolve(b); });
    b.on('kicked', (r) => console.log('kicked', name, JSON.stringify(r)));
    setTimeout(() => resolve(b), 25000);
  });
}

async function create(args) {
  setMark();
  con('event create ' + args);
  return await waitLog(/is open for joining/, 60000);
}

async function joinAll(bots) {
  for (const b of bots) { b.chat('/event join'); await sleep(400); }
  await sleep(1200);
}

async function ended() {
  return await waitLog(/Event world chickensmp_event_\w+ deleted/, 40000);
}

/** Gives a bot a known inventory and spot so we can check it is restored exactly. */
async function stock(b, item, n, x, z) {
  con('kill @e[type=minecraft:item]');
  con(`clear ${b.username}`);
  await sleep(300);
  con(`give ${b.username} ${item} ${n}`);
  con(`tp ${b.username} ${x} -60 ${z}`);
  con(`gamemode survival ${b.username}`);
  await sleep(1200);
}

function restored(b, item, n, x, z, label) {
  const p = b.entity.position;
  con('data get entity ' + b.username + ' Pos'); con('data get entity ' + b.username + ' Inventory');
  ok(count(b, item) === n && b.inventory.items().length === 1, `${label}: ${b.username} has exactly ${n} ${item} again (${names(b)})`);
  ok(Math.abs(p.x - (x + 0.5)) < 1.5 && Math.abs(p.z - (z + 0.5)) < 1.5 && p.y > -62 && p.y < -55, `${label}: ${b.username} is back at ${x},${z} (${p.x.toFixed(1)},${p.y.toFixed(1)},${p.z.toFixed(1)})`);
  ok(!b.inventory.items().some((i) => /sword|shovel|bow|book|red_dye|heart_of_the_sea|snowball|golden_apple/.test(i.name)), `${label}: no event items left on ${b.username}`);
}

(async () => {
  const A = await bot('Alpha');
  const B = await bot('Bravo');
  const C = await bot('Charlie');
  const D = await bot('Delta');
  await sleep(1500);
  for (const b of [A, B, C, D]) con('deop ' + b.username);
  con('difficulty peaceful');
  con('kill @e[type=!minecraft:player]');
  await sleep(1500);
  con('kill @e[type=minecraft:item]');
  await sleep(500);

  // ------------------------------------------------------------ FFA: join, kit, damage, revive, rekit, win, restore
  if (run('ffa')) {
    await stock(A, 'diamond', 5, 10, 10);
    await stock(B, 'golden_carrot', 3, 12, 10);
    await stock(C, 'dirt', 7, 14, 10);
    ok(await create('ffa 60 0 sword'), 'ffa: event opened');
    const world = worldName();
    ok(!!world && fs.existsSync(world), 'ffa: event world folder exists: ' + world);
    await joinAll([A, B, C]);
    ok(A.entity.position.y > 119, 'ffa: joined players are in the lobby (y ' + A.entity.position.y.toFixed(1) + ')');
    ok(has(A, 'diamond_sword') && !has(A, 'diamond'), 'ffa: own items stored, kit given in the lobby: ' + names(A));
    ok(fs.existsSync('plugins/ChickenSMPEvents/saves/' + A.player.uuid + '.yml'), 'ffa: save file written');
    // blocked command, blocked teleport out, no dropping
    A.chat('/plugins');
    await sleep(800);
    ok(A.msgs.some((m) => /can't use that during an event/.test(m)), 'ffa: other commands are blocked');
    con('execute in minecraft:overworld run tp Alpha 0 -60 0');
    await sleep(800);
    ok(A.entity.position.y > 119, 'ffa: teleporting out of the event is blocked');
    setMark();
    con('event start'); await sleep(1500); ok(A.game.gameMode === 'spectator', 'intro: camera flight running'); await sleep(6500);
    ok(await waitLog(/has started with/), 'ffa: start command');
    for (let i = 0; i < 20 && (A.game.gameMode !== 'survival' || A.entity.position.y > 250); i++) await sleep(500);
    const y0 = A.entity.position.y;
    ok(y0 > 40 && y0 < 200, 'ffa: players on the ground (y ' + y0.toFixed(1) + ')');
    ok(has(A, 'diamond_sword'), 'ffa: sword kit given: ' + names(A));
    const before = A.entity.position.clone();
    A.setControlState('forward', true);
    await sleep(1000);
    A.setControlState('forward', false);
    ok(A.entity.position.distanceTo(before) < 0.6, 'ffa: frozen during countdown');
    await sleep(5000);
    // real hits
    con('tp Bravo Alpha');
    await sleep(800);
    const hpB = B.health;
    const target = A.nearestEntity((e) => e.username === 'Bravo');
    if (target) { for (let i = 0; i < 4; i++) { A.attack(target); await sleep(650); } }
    await sleep(500);
    ok(B.health < hpB, `ffa: hits do damage (${hpB} -> ${B.health})`);
    setMark();
    con('damage Bravo 500 minecraft:player_attack by Alpha');
    ok(await waitLog(/Bravo is out/), 'ffa: lethal hit knocks Bravo out');
    await sleep(800);
    ok(B.game.gameMode === 'spectator', 'ffa: Bravo is spectating (' + B.game.gameMode + ')');
    ok(!/Bravo (was slain|died)/.test(since()), 'ffa: no real death / death message');
    setMark();
    con('event revive Bravo');
    await sleep(1500);
    ok(B.game.gameMode === 'survival' && has(B, 'diamond_sword'), 'ffa: revive brings Bravo back with a kit (' + B.game.gameMode + ', ' + names(B) + ')');
    // rekit
    con('clear Alpha');
    await sleep(500);
    con('event rekit all');
    await sleep(1000);
    ok(has(A, 'diamond_sword'), 'ffa: rekit gives the kit again');
    // drop is blocked
    const sword = A.inventory.items().find((i) => i.name === 'diamond_sword');
    if (sword) { try { await A.tossStack(sword); } catch (e) {} }
    await sleep(800);
    ok(has(A, 'diamond_sword'), 'ffa: items cannot be dropped');
    setMark();
    con('damage Bravo 500 minecraft:player_attack by Alpha');
    await sleep(500);
    con('damage Charlie 500 minecraft:player_attack by Alpha');
    ok(await waitLog(/is over! .*Alpha/), 'ffa: Alpha wins');
    ok(/Prize: moneymanager add Alpha 100000/.test(since()) || await waitLog(/Prize: moneymanager add Alpha 100000/, 4000), 'ffa: first prize command for Alpha');
    ok(/Prize: moneymanager add Charlie 50000/.test(since()), 'ffa: second prize for the last one out (Charlie)');
    ok(await ended(), 'ffa: world deleted after the event');
    await sleep(1500);
    ok(!fs.existsSync(world), 'ffa: world folder gone');
    restored(A, 'diamond', 5, 10, 10, 'ffa');
    restored(B, 'golden_carrot', 3, 12, 10, 'ffa');
    restored(C, 'dirt', 7, 14, 10, 'ffa');
    ok(A.game.gameMode === 'survival', 'ffa: game mode restored');
    ok(!fs.existsSync('plugins/ChickenSMPEvents/saves/' + A.player.uuid + '.yml'), 'ffa: save file removed');
  }

  // ------------------------------------------------------------ Teams: helmets, friendly fire, team win
  if (run('teams')) {
    for (const [b, x] of [[A, 10], [B, 12], [C, 14], [D, 16]]) await stock(b, 'apple', 2, x, 20);
    ok(await create('teams 60 0 sword 2'), 'teams: opened');
    await joinAll([A, B, C, D]);
    setMark();
    con('event start'); await sleep(1500); ok(A.game.gameMode === 'spectator', 'intro: camera flight running'); await sleep(6500);
    let running = false;
    for (let i = 0; i < 40 && !running; i++) { setMark(); con('event status'); await sleep(500); running = /state=RUNNING/.test(since()); }
    ok(running, 'teams: fight running'); await sleep(500);
    ok(A.game.gameMode === 'survival', 'teams: playing (' + A.game.gameMode + ')');
    ok(has(A, 'diamond_sword'), 'teams: sword kit');
    const teamOf = {};
    for (const n of ['Alpha', 'Bravo', 'Charlie', 'Delta']) {
      const m = log().match(new RegExp('You are on team')); // per-bot messages below
    }
    for (const b of [A, B, C, D]) { const m = b.msgs.join('\n').match(/You are on team (RED|BLUE)/); teamOf[b.username] = m ? m[1] : '?'; }
    ok(Object.values(teamOf).filter((t) => t === 'RED').length === 2 && Object.values(teamOf).filter((t) => t === 'BLUE').length === 2, 'teams: 2 vs 2 ' + JSON.stringify(teamOf));
    const red = Object.keys(teamOf).filter((n) => teamOf[n] === 'RED');
    const blue = Object.keys(teamOf).filter((n) => teamOf[n] === 'BLUE');
    const bots = { Alpha: A, Bravo: B, Charlie: C, Delta: D };
    const hp = bots[red[1]].health;
    con(`damage ${red[1]} 6 minecraft:player_attack by ${red[0]}`);
    await sleep(800);
    ok(bots[red[1]].health === hp, 'teams: no friendly fire (' + hp + ' -> ' + bots[red[1]].health + ')');
    setMark();
    con(`damage ${blue[0]} 10 minecraft:player_attack by ${red[0]}`);
    await sleep(1200);
    ok(bots[blue[0]].health < 20 || new RegExp('Applied [0-9.]+ damage to ' + blue[0]).test(since()), 'teams: enemies take damage');
    setMark();
    con(`damage ${blue[0]} 500 minecraft:player_attack by ${red[0]}`);
    await sleep(400);
    con(`damage ${blue[1]} 500 minecraft:player_attack by ${red[1]}`);
    ok(await waitLog(/Team .*RED.* won/), 'teams: red team wins');
    ok(await waitLog(new RegExp('Prize: moneymanager add ' + red[0] + ' 100000'), 5000) && /Prize: moneymanager add .* 100000/.test(since()), 'teams: winners get the first prize');
    ok(await ended(), 'teams: world deleted');
    await sleep(1500);
    for (const [b, x] of [[A, 10], [B, 12], [C, 14], [D, 16]]) restored(b, 'apple', 2, x, 20, 'teams');
  }

  // ------------------------------------------------------------ Spleef: break snow, snowballs, fall out
  if (run('spleef')) {
    await stock(A, 'stone', 1, 10, 30);
    await stock(B, 'stone', 2, 12, 30);
    ok(await create('spleef 60 0'), 'spleef: opened');
    const world = worldName();
    await joinAll([A, B]);
    setMark();
    con('event start'); await sleep(1500); ok(A.game.gameMode === 'spectator', 'intro: camera flight running'); await sleep(6500);
    await sleep(7500);
    ok(has(A, 'diamond_shovel') && A.game.gameMode === 'survival', 'spleef: shovel + survival (' + A.game.gameMode + ')');
    const below = A.blockAt(A.entity.position.offset(1, -1, 0));
    ok(below && below.name === 'snow_block', 'spleef: standing on snow (' + (below && below.name) + ')');
    A.setQuickBarSlot(3); // empty hand: mineflayer can't read 1.21.11 enchantments for dig time
    await sleep(300);
    if (below) { try { await A.dig(below, true); } catch (e) { console.log('dig', e.message); } }
    await sleep(700);
    const after = A.blockAt(below.position);
    ok(after && after.name === 'air', 'spleef: snow breaks (' + (after && after.name) + ')');
    ok(has(A, 'snowball'), 'spleef: breaking snow gives a snowball');
    ok(!A.inventory.items().some((i) => i.name === 'snow_block' || i.name === 'snowball' && i.count > 16), 'spleef: no snow block drops');
    // a stone block of the wall can't be broken
    setMark();
    con(`execute in minecraft:${world} run tp Bravo 0.5 50 0.5`);
    ok(await waitLog(/Bravo is out/), 'spleef: falling through knocks out');
    ok(await waitLog(/is over! .*Alpha/), 'spleef: Alpha wins');
    ok(await ended(), 'spleef: world deleted');
    await sleep(1500);
    restored(A, 'stone', 1, 10, 30, 'spleef');
    restored(B, 'stone', 2, 12, 30, 'spleef');
  }

  // ------------------------------------------------------------ Sumo: rounds, knockback without damage
  if (run('sumo')) {
    await stock(A, 'bread', 1, 10, 40);
    await stock(B, 'bread', 2, 12, 40);
    await stock(C, 'bread', 3, 14, 40);
    ok(await create('sumo 60 1'), 'sumo: opened');
    const world = worldName();
    await joinAll([A, B, C]);
    setMark();
    con('event start'); await sleep(1500); ok(A.game.gameMode === 'spectator', 'intro: camera flight running'); await sleep(6500);
    ok(await waitLog(/Sumo round 1 - /, 15000), 'sumo: round 1 announced');
    const m = since().match(/Round \S*1\S* \S*- \S*(\w+) \S*vs \S*(\w+)/);
    const plain = since().replace(/\x1b\[[0-9;]*m/g, '');
    const r = plain.match(/Sumo round 1 - (\w+) vs (\w+)/);
    ok(!!r, 'sumo: fighters named ' + (r ? r[1] + ' vs ' + r[2] : '?'));
    const bots = { Alpha: A, Bravo: B, Charlie: C };
    if (r) {
      const f1 = bots[r[1]], f2 = bots[r[2]];
      await sleep(3600);
      const hp = f2.health;
      let push = 0;
      f2._client.on('entity_velocity', (d) => { if (d.entityId === f2.entity.id) push = Math.max(push, Math.hypot(d.velocity.x, d.velocity.z)); });
      const t = f1.nearestEntity((e) => e.username === r[2]);
      if (t) {
        await f1.lookAt(t.position.offset(0, 1.6, 0), true);
        f1.setControlState('forward', true);
        for (let k = 0; k < 30 && f1.entity.position.distanceTo(t.position) > 2.5; k++) await sleep(50);
        f1.setControlState('forward', false);
        await sleep(100);
        f1.attack(t);
      }
      await sleep(900);
      // mineflayer does not apply velocity to itself, so check the knockback packet the server sends
      ok(push > 0.3, 'sumo: hit knocks back (push ' + push.toFixed(2) + ')');
      ok(f2.health === hp, 'sumo: hits do no damage (' + hp + ' -> ' + f2.health + ')');
      setMark();
      con(`execute in minecraft:${world} run tp ${r[2]} 0.5 56 0.5`);
      ok(await waitLog(new RegExp(r[2] + ' is out'), 8000), 'sumo: falling off the ring loses');
      ok(await waitLog(/Sumo round 2 - /, 10000), 'sumo: round 2 starts');
      const plain2 = since().replace(/\x1b\[[0-9;]*m/g, '');
      const r2 = plain2.match(/Sumo round 2 - (\w+) vs (\w+)/);
      if (r2) {
        await sleep(3600);
        setMark();
        con(`execute in minecraft:${world} run tp ${r2[1]} 0.5 56 0.5`);
        ok(await waitLog(/is over!/, 10000), 'sumo: last player wins (' + r2[2] + ')');
      } else ok(false, 'sumo: round 2 names');
    }
    ok(await ended(), 'sumo: world deleted');
    await sleep(1500);
    restored(A, 'bread', 1, 10, 40, 'sumo');
    restored(B, 'bread', 2, 12, 40, 'sumo');
    restored(C, 'bread', 3, 14, 40, 'sumo');
  }

  // ------------------------------------------------------------ TNT Run: floor vanishes, quit + rejoin restore
  if (run('tntrun')) {
    await stock(A, 'cobblestone', 4, 10, 50);
    await stock(B, 'cobblestone', 5, 12, 50);
    let Cc = C;
    await stock(Cc, 'cobblestone', 6, 14, 50);
    ok(await create('tntrun 60 0'), 'tntrun: opened');
    const world = worldName();
    await joinAll([A, B, Cc]);
    setMark();
    con('event start'); await sleep(1500); ok(A.game.gameMode === 'spectator', 'intro: camera flight running'); await sleep(6500);
    await sleep(6200);
    const pos = A.entity.position.clone();
    const blk = A.blockAt(pos.offset(0, -1, 0));
    await sleep(3500);
    const gone = A.blockAt(blk.position);
    ok(blk && /concrete/.test(blk.name) && gone && gone.name === 'air', 'tntrun: block under the player vanishes (' + (blk && blk.name) + ' -> ' + (gone && gone.name) + ')');
    // Charlie logs out mid-game
    setMark();
    Cc.quit();
    ok(await waitLog(/Charlie is out/, 8000), 'tntrun: logging out counts as out');
    await sleep(1500);
    Cc = await bot('Charlie');
    await sleep(3000);
    restored(Cc, 'cobblestone', 6, 14, 50, 'tntrun rejoin');
    setMark();
    con('event stop');
    ok(await ended(), 'tntrun: cancelled + world deleted');
    await sleep(1500);
    restored(A, 'cobblestone', 4, 10, 50, 'tntrun');
    restored(B, 'cobblestone', 5, 12, 50, 'tntrun');
    try { Cc.quit(); } catch (e) {}
  }

  // ------------------------------------------------------------ Parkour: finish order, podium, prizes
  if (run('parkour')) {
    await stock(A, 'flint', 1, 10, 60);
    await stock(B, 'flint', 2, 12, 60);
    ok(await create('parkour 60 0'), 'parkour: opened');
    const world = worldName();
    await joinAll([A, B]);
    setMark();
    con('event start'); await sleep(1500); ok(A.game.gameMode === 'spectator', 'intro: camera flight running'); await sleep(6500);
    await sleep(7500);
    ok(has(A, 'heart_of_the_sea'), 'parkour: checkpoint item');
    setMark();
    con('event status');
    await waitLog(/finish=/, 3000);
    const f = since().match(/finish=(-?\d+),(-?\d+),(-?\d+)/);
    ok(!!f, 'parkour: finish found ' + (f ? f.slice(1).join(',') : ''));
    // fall off -> back to start
    con(`execute in minecraft:${world} run tp Alpha 0.5 40 0.5`);
    await sleep(1500);
    ok(A.entity.position.y > 63, 'parkour: falling sends you back (y ' + A.entity.position.y.toFixed(1) + ')');
    setMark();
    con(`execute in minecraft:${world} run tp Bravo ${+f[1] + 0.5} ${f[2]} ${+f[3] + 0.5}`);
    ok(await waitLog(/Bravo finished #1/, 6000), 'parkour: Bravo finishes 1st');
    con(`execute in minecraft:${world} run tp Alpha ${+f[1] + 0.5} ${f[2]} ${+f[3] + 0.5}`);
    ok(await waitLog(/is over! .*Bravo/, 8000), 'parkour: race ends with Bravo as winner');
    ok(await waitLog(/Prize: moneymanager add Alpha 50000/, 5000), 'parkour: 2nd prize for Alpha');
    ok(await ended(), 'parkour: world deleted');
    await sleep(1500);
    restored(A, 'flint', 1, 10, 60, 'parkour');
    restored(B, 'flint', 2, 12, 60, 'parkour');
  }

  // ------------------------------------------------------------ GUI: host menu → setup → start; player menu; spectate; leave
  if (run('gui')) {
    await stock(A, 'emerald', 3, 10, 70);
    await stock(B, 'emerald', 4, 12, 70);
    con('op Alpha');
    await sleep(800);
    A.chat('/event host');
    await waitFor(() => A.currentWindow, 4000);
    ok(A.currentWindow && /ᴇᴠᴇɴᴛ ʜᴏꜱᴛ/.test(JSON.stringify(A.currentWindow.title)), 'gui: host menu opens');
    await A.clickWindow(28, 0, 0); // kit preview
    await sleep(800);
    ok(A.currentWindow && /ᴋɪᴛ/.test(JSON.stringify(A.currentWindow.title)), 'gui: kit preview opens');
    await A.clickWindow(45, 0, 0); // back
    await sleep(800);
    setMark();
    await A.clickWindow(14, 0, 0); // Sumo
    await sleep(800);
    ok(A.currentWindow && /ꜱᴇᴛᴜᴘ/.test(JSON.stringify(A.currentWindow.title)), 'gui: setup menu opens');
    await A.clickWindow(49, 0, 0); // start
    ok(await waitLog(/is open for joining/, 20000), 'gui: event created from the menu');
    B.chat('/event');
    await waitFor(() => B.currentWindow, 4000);
    ok(B.currentWindow && /ᴇᴠᴇɴᴛꜱ/.test(JSON.stringify(B.currentWindow.title)), 'gui: player menu opens for normal players');
    await B.clickWindow(11, 0, 0); // join
    await sleep(1500);
    ok(has(B, 'red_dye'), 'gui: join button works');
    // leave with the item
    const dye = B.inventory.items().find((i) => i.name === 'red_dye');
    if (dye) { await B.equip(dye, 'hand'); B.activateItem(); await sleep(300); B.deactivateItem(); }
    await sleep(1500);
    restored(B, 'emerald', 4, 12, 70, 'gui leave');
    B.chat('/event spectate');
    await sleep(1500);
    ok(B.game.gameMode === 'spectator', 'gui: spectate puts you in spectator');
    B.chat('/event leave');
    await sleep(1500);
    restored(B, 'emerald', 4, 12, 70, 'gui spectate leave');
    A.chat('/event host');
    await waitFor(() => A.currentWindow, 4000);
    await A.clickWindow(40, 0, 0); // manage
    await sleep(800);
    ok(A.currentWindow && /ᴍᴀɴᴀɢᴇ/.test(JSON.stringify(A.currentWindow.title)), 'gui: manage menu opens');
    setMark();
    await A.clickWindow(34, 0, 0);
    await sleep(300);
    await A.clickWindow(34, 0, 0); // cancel (confirm)
    ok(await ended(), 'gui: cancel from the menu deletes the world');
    con('deop Alpha');
    await sleep(1000);
    restored(A, 'emerald', 3, 10, 70, 'gui');
  }

  // ------------------------------------------------------------ crash safety: hard kill during an event
  if (run('crash')) {
    await stock(D, 'lapis_lazuli', 9, 16, 80);
    ok(await create('ffa 120 0'), 'crash: opened');
    const world = worldName();
    await joinAll([D]);
    ok(!has(D, 'lapis_lazuli'), 'crash: items taken while in the event');
    fs.writeFileSync('crash.flag', world);
    console.log('CRASH-READY ' + world);
  }

  await sleep(2000);
  console.log(failed ? failed + ' FAILED' : 'ALL PASSED');
  for (const b of [A, B, C, D]) try { b.quit(); } catch (e) {}
  await sleep(500);
  process.exit(failed ? 1 : 0);
})();
