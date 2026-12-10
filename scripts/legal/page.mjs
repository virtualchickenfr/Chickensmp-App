// Builds the static legal pages (/terms, /privacy) into dist. Run from dist: node page.mjs
import fs from 'node:fs';
import path from 'node:path';
const here = path.dirname(new URL(import.meta.url).pathname);
const pages = [
  { slug: 'terms', title: 'Terms of Service', file: 'terms.md' },
  { slug: 'privacy', title: 'Privacy Policy', file: 'privacy.md' },
];
const esc = (s) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
const inline = (s) => esc(s).replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/\[(.+?)\]\((.+?)\)/g, '<a href="$2">$1</a>');
function md(src) {
  const out = []; let list = false;
  for (const raw of src.split('\n')) {
    const l = raw.trimEnd();
    if (l.startsWith('- ')) { if (!list) { out.push('<ul>'); list = true; } out.push('<li>' + inline(l.slice(2)) + '</li>'); continue; }
    if (list) { out.push('</ul>'); list = false; }
    if (!l) continue;
    if (l.startsWith('## ')) out.push('<h2>' + inline(l.slice(3)) + '</h2>');
    else if (l.startsWith('# ')) continue;
    else out.push('<p>' + inline(l) + '</p>');
  }
  if (list) out.push('</ul>');
  return out.join('\n');
}
for (const p of pages) {
  const body = md(fs.readFileSync(path.join(here, p.file), 'utf8'));
  const html = `<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>${p.title} – ChickenSMP</title><meta name="description" content="${p.title} of the ChickenSMP Minecraft server and store.chickensmp.net.">
<link rel="canonical" href="https://store.chickensmp.net/${p.slug}"><link rel="icon" href="/icon-192.png">
<style>
:root{color-scheme:dark}*{box-sizing:border-box}body{margin:0;background:#111419;color:#d7dbe2;font:16px/1.65 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
header{border-bottom:1px solid #2c323d;background:#1a1e25}header div{max-width:760px;margin:0 auto;padding:14px 20px;display:flex;align-items:center;justify-content:space-between}
header img{height:34px}header a.back{color:#00a4fc;font-weight:600;text-decoration:none}
main{max-width:760px;margin:0 auto;padding:36px 20px 60px}h1{color:#fff;font-size:34px;line-height:1.2;margin:0 0 6px}.upd{color:#8b93a1;margin:0 0 28px;font-size:14px}
h2{color:#fff;font-size:20px;margin:34px 0 8px}a{color:#00a4fc}ul{padding-left:22px}li{margin:4px 0}strong{color:#fff}
footer{border-top:1px solid #2c323d;color:#8b93a1;font-size:13px}footer div{max-width:760px;margin:0 auto;padding:18px 20px;display:flex;gap:18px;flex-wrap:wrap}footer a{color:#8b93a1}
</style></head><body>
<header><div><a href="/"><img src="/legal-logo.png" alt="ChickenSMP" onerror="this.replaceWith('ChickenSMP')"></a><a class="back" href="/">Back to the website</a></div></header>
<main><h1>${p.title}</h1><p class="upd">Last updated: 10 December 2026</p>
${body}
</main>
<footer><div><span>© 2026 ChickenSMP · Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.</span><a href="/terms">Terms</a><a href="/privacy">Privacy</a></div></footer>
</body></html>`;
  fs.mkdirSync(p.slug, { recursive: true });
  fs.writeFileSync(path.join(p.slug, 'index.html'), html);
  console.log('legal page', p.slug);
}
