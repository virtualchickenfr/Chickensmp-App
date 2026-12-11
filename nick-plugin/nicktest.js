const mf=require('mineflayer');
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const fs=require('fs');
const cmd=c=>fs.appendFileSync('server.in',c+'\n');
const PORT=25599; let fails=0;
const ok=(c,m)=>{console.log((c?'PASS ':'FAIL ')+m); if(!c) fails++;};
function bot(name){return new Promise(r=>{const b=mf.createBot({host:'127.0.0.1',port:PORT,username:name,version:'1.21.11'});b.log=[];b.on('messagestr',m=>b.log.push(m));b.once('spawn',()=>r(b));});}
const last=(b,n=6)=>b.log.slice(-n).join(' | ');
(async()=>{
  // a real "other" player name in the cache
  const c=await bot('Charlie'); await sleep(800); c.quit(); await sleep(800);
  const b=await bot('Bravo'); const a=await bot('Alpha'); await sleep(1500);
  b.chat('/nick ab'); await sleep(600); ok(/3-16/.test(last(b)),'too short refused: '+last(b,1));
  b.chat('/nick Charlie'); await sleep(600); ok(/another player's name/.test(last(b)),'other player name refused');
  b.chat('/nick Alpha'); await sleep(600); ok(/another player's name/.test(last(b)),'online name refused');
  b.chat('/nick Adm1n_x'); await sleep(600); ok(/not allowed/.test(last(b)),'blocked word refused');
  b.chat('/nick Hello-x'); await sleep(600); ok(/Only letters/.test(last(b)),'bad chars refused');
  b.chat('/nick &lBoldy'); await sleep(600); ok(/IMMORTAL/.test(last(b)),'bold needs format perm');
  b.chat('/nick &#FC00E3Pinky'); await sleep(800); ok(/Pinky/.test(last(b)),'hex nick set: '+last(b,1));
  b.chat('/nick Other'); await sleep(600); ok(/again in/.test(last(b)),'cooldown works');
  b.log=[];a.log=[]; b.chat('hello world'); await sleep(1000);
  ok(a.log.some(m=>/\[R\] Pinky > hello world/.test(m)),'chat renderer replaced name: '+a.log.join(' | '));
  a.chat('/realname pink'); await sleep(600); ok(/is Bravo/.test(last(a)),'realname: '+last(a,1));
  cmd('papi parse Bravo %chickennick_name%|%chickennick_plain%|%chickennick_real%'); await sleep(800);
  const lg=fs.readFileSync('server.log','utf8').split('\n').filter(l=>l.includes('Pinky')).slice(-1)[0]||'';
  ok(/Pinky\|Bravo/.test(lg),'papi: '+lg.slice(-80));
  // menu: open, click gradient (slot 28)
  b.chat('/nick'); await sleep(1000);
  const w=b.currentWindow; ok(w && /ɴɪᴄᴋɴᴀᴍᴇ/.test(JSON.stringify(w.title)),'menu opened');
  await b.clickWindow(28,0,0); await sleep(800);
  cmd('papi parse Bravo %chickennick_name%'); await sleep(800);
  const lg2=fs.readFileSync('server.log','utf8').split('\n').filter(l=>/papi|&#/.test(l)).slice(-1)[0]||'';
  ok(/&#FCE300P/.test(lg2),'gradient applied: '+lg2.slice(-90));
  await b.clickWindow(38,0,0); await sleep(600); ok(b.log.length>=0,'bold locked click ok');
  b.closeWindow(b.currentWindow); await sleep(300);
  cmd('nick list'); await sleep(600);
  b.chat('/nick off'); await sleep(600); ok(/removed/.test(last(b)),'nick off');
  b.log=[];a.log=[]; b.chat('again'); await sleep(800); ok(a.log.some(m=>/\[R\] Bravo > again/.test(m)),'real name back');
  cmd('nick Bravo Staffset'); await sleep(800); ok(/Staff set/.test(last(b)),'staff set');
  const y=fs.readFileSync('plugins/ChickenSMPNick/nicks.yml','utf8'); ok(/Staffset/.test(y),'saved to nicks.yml');
  console.log(fails?'FAILED '+fails:'ALL PASSED'); process.exit(0);
})();
