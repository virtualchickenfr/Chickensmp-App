// Search engine pages for the web build. Runs inside build/dist after `expo export`.
// Writes one HTML file per page (own title, description, canonical, social preview,
// structured data and the page text as plain HTML inside #root, which the app replaces
// when it starts), plus robots.txt, sitemap.xml and the images Google can index.
import fs from 'fs';
import path from 'path';

const SITE = 'https://store.chickensmp.net';
const c = await import(process.env.CONTENT);
const EN = c.STRINGS.en;
const IP = c.IP;
const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const today = new Date().toISOString().slice(0, 10);

// social preview image under a stable name (the app bundle uses hashed ones)
const OG_ALT = 'ChickenSMP logo – Minecraft survival server, IP chickensmp.net';
fs.copyFileSync(path.join(process.env.SRC, 'assets/shots/og.jpg'), 'og.jpg');
fs.copyFileSync(path.join(process.env.SRC, 'assets/logo.png'), 'boot-logo.png');
// Clean loading screen while the app starts; the app fades it out. Crawlers still get the text in #root.
const BOOT = '<div id="boot" aria-hidden="true"><img src="/boot-logo.png" alt="" width="260" height="112"><div class="bar"><i></i></div></div>';
const BOOT_CSS = '<script>document.documentElement.classList.add("js")</script><style>.js #root>main{visibility:hidden}#boot{position:fixed;inset:0;z-index:9999;background:#111419;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:28px;transition:opacity .45s ease}#boot.done{opacity:0;pointer-events:none}#boot img{width:260px;height:auto;animation:bootIn .6s cubic-bezier(.2,.8,.2,1) both}#boot .bar{width:140px;height:3px;border-radius:3px;background:#232833;overflow:hidden}#boot .bar i{display:block;width:40%;height:100%;background:#00a4fc;border-radius:3px;animation:bootBar 1.1s ease-in-out infinite}@keyframes bootIn{from{opacity:0;transform:translateY(8px)}to{opacity:1;transform:none}}@keyframes bootBar{0%{transform:translateX(-100%)}100%{transform:translateX(250%)}}@media (prefers-reduced-motion:reduce){#boot img,#boot .bar i{animation:none}}</style>';

const steps = (keys) => `<ol>${keys.map((k) => `<li>${esc(EN[k])}</li>`).join('')}</ol>`;
const features = [
  'Survival with friends: build bases, set homes and form teams.',
  'Player economy: shop, auction house, buy orders and an ore stock market.',
  'Quests, daily rewards and crate keys.',
  'PvP area around spawn and a 1v1 queue.',
  'Kill effects, chat tags, homes, kits, fishing and coinflip.',
];
const faq = [
  ['What is the ChickenSMP server IP?', `The server address is ${IP}. It works for Minecraft Java Edition ${c.VERSION}.`],
  ['Which Minecraft version does ChickenSMP use?', `ChickenSMP runs on Minecraft ${c.VERSION} for Java and Bedrock.`],
  ['Is ChickenSMP free to play?', 'Yes. Ranks and crate keys in the store are optional.'],
];
const nav = `<nav style="display:flex;gap:18px;flex-wrap:wrap;margin:28px 0"><a href="/">Home</a><a href="/join">How to join</a><a href="/store">Store</a><a href="/community">Community</a></nav>`;

const pages = [
  {
    path: '',
    title: `ChickenSMP – Minecraft Survival Server (Java & Bedrock) | IP ${IP}`,
    desc: `ChickenSMP is a Minecraft survival server for Java and Bedrock ${c.VERSION}. Build with friends, trade in the player economy, do quests and PvP. Server IP: ${IP}.`,
    body: `<h1>ChickenSMP – Minecraft Survival Server</h1>
<p>${esc(EN.tagline)}</p>
<p><strong>Server IP: ${IP}</strong> · Minecraft Java &amp; Bedrock ${esc(c.VERSION)}</p>
<h2>What you can do on ChickenSMP</h2>
<ul>${features.map((f) => `<li>${esc(f)}</li>`).join('')}</ul>
<h2>How to join</h2>
${steps(['j1', 'j2', 'j3', 'j4'])}
<p><a href="/join">Full guide for Java and Bedrock</a></p>`,
  },
  {
    path: 'join',
    title: `How to join ChickenSMP – Server IP ${IP}`,
    desc: `Join ChickenSMP in a minute. Java Edition: ${IP}. Bedrock: ${IP}, port ${c.BEDROCK_PORT}. Minecraft ${c.VERSION}.`,
    faq: true,
    body: `<h1>How to join ChickenSMP</h1>
<p>${esc(EN.joinIntro)}</p>
<h2>Minecraft Java Edition</h2>
${steps(['j1', 'j2', 'j3', 'j4'])}
<h2>Minecraft Bedrock Edition</h2>
${steps(['b1', 'b2', 'b3', 'b4'])}
<h2>Questions</h2>
${faq.map(([q, a]) => `<h3>${esc(q)}</h3><p>${esc(a)}</p>`).join('')}`,
  },
  {
    path: 'store',
    title: 'ChickenSMP Store – Ranks and Crate Keys',
    desc: `Ranks ${c.RANKS.map((r) => r.name).join(', ')} from ${c.RANKS[0].price} and crate keys for ChickenSMP: more homes, kits, chat tags and kill effects.`,
    body: `<h1>ChickenSMP Store – Ranks and crate keys</h1>
<p>${esc(EN.storeIntro)}</p>
<h2>Ranks</h2>
<ul>${c.RANKS.map((r) => `<li><strong>${esc(r.name)}</strong> – ${esc(r.price)}: ${esc(EN[r.desc] || '')}</li>`).join('')}</ul>
<h2>Crate keys</h2>
<ul>${c.KEYS.map((k) => `<li>${esc(k.name)} – ${esc(k.price)}</li>`).join('')}</ul>`,
  },
  {
    path: 'community',
    title: 'ChickenSMP Community – Rules, Team and Discord',
    desc: `Rules, staff team and Discord of the ChickenSMP Minecraft server. ${EN.discordText}`,
    body: `<h1>ChickenSMP Community</h1>
<p>${esc(EN.discordText)}</p>
<h2>Rules</h2>
<p>${esc(EN.rulesIntro)}</p>
<ol>${c.RULES.map((r) => `<li><strong>${esc(EN[r])}</strong> – ${esc(EN[r + 'p'] || '')}</li>`).join('')}</ol>
<h2>Team</h2>
<ul>${c.TEAM.map((m) => `<li>${esc(m.name)} – ${esc(m.role)}</li>`).join('')}</ul>`,
  },
  { path: 'profile', title: 'Your profile – ChickenSMP', desc: EN.profileIntro, noindex: true, body: `<h1>Your ChickenSMP profile</h1><p>${esc(EN.profileIntro)}</p>` },
  { path: 'tickets', title: 'Support ticket – ChickenSMP', desc: EN.tkIntro, noindex: true, body: `<h1>ChickenSMP support ticket</h1><p>${esc(EN.tkIntro)}</p>` },
];

const ld = (p) => {
  const url = `${SITE}/${p.path}`;
  const out = [];
  if (!p.path) {
    out.push({ '@context': 'https://schema.org', '@type': 'WebSite', name: 'ChickenSMP', alternateName: ['Chicken SMP', 'chickensmp.net', 'ChickenSMP Minecraft Server'], url: `${SITE}/`, inLanguage: 'en' });
    out.push({
      '@context': 'https://schema.org', '@type': 'Organization', name: 'ChickenSMP', url: `${SITE}/`, logo: `${SITE}/icon-512.png`,
      description: 'Minecraft survival server for Java and Bedrock.',
      sameAs: ['https://www.tiktok.com/@chickensmpnet', 'https://www.youtube.com/channel/UCK05N8LXaqojGe14Kd0dBmw'],
    });
  }
  if (p.faq) {
    out.push({ '@context': 'https://schema.org', '@type': 'FAQPage', mainEntity: faq.map(([q, a]) => ({ '@type': 'Question', name: q, acceptedAnswer: { '@type': 'Answer', text: a } })) });
  }
  if (p.path) {
    out.push({ '@context': 'https://schema.org', '@type': 'BreadcrumbList', itemListElement: [
      { '@type': 'ListItem', position: 1, name: 'ChickenSMP', item: `${SITE}/` },
      { '@type': 'ListItem', position: 2, name: p.title.split(' – ')[0], item: url },
    ] });
  }
  return out.map((o) => `<script type="application/ld+json">${JSON.stringify(o).replace(/</g, '\\u003c')}</script>`).join('');
};

const base = fs.readFileSync('index.html', 'utf8').replace(/<title>[^<]*<\/title>/g, '').replace(/<html[^>]*>/, '<html lang="en">');
for (const p of pages) {
  const url = `${SITE}/${p.path}`;
  const head = [
    `<title>${esc(p.title)}</title>`,
    `<meta name="description" content="${esc(p.desc)}">`,
    `<link rel="canonical" href="${url}">`,
    `<meta name="robots" content="${p.noindex ? 'noindex, follow' : 'index, follow, max-image-preview:large'}">`,
    `<meta property="og:type" content="website"><meta property="og:site_name" content="ChickenSMP"><meta property="og:locale" content="en_US">`,
    `<meta property="og:title" content="${esc(p.title)}"><meta property="og:description" content="${esc(p.desc)}"><meta property="og:url" content="${url}">`,
    `<meta property="og:image" content="${SITE}/og.jpg"><meta property="og:image:width" content="1200"><meta property="og:image:height" content="630"><meta property="og:image:alt" content="${esc(OG_ALT)}">`,
    `<meta name="twitter:card" content="summary_large_image"><meta name="twitter:title" content="${esc(p.title)}"><meta name="twitter:description" content="${esc(p.desc)}"><meta name="twitter:image" content="${SITE}/og.jpg">`,
    '<style>#root>main a{color:#7cc4ff;text-decoration:none}#root>main h1{color:#fff;font-size:40px;line-height:1.15;margin:28px 0 10px}#root>main h2{color:#fff;margin:34px 0 8px}#root>main h3{color:#fff;margin:18px 0 4px}#root>main figure{margin:18px 0}</style>',
    BOOT_CSS,
    process.env.GOOGLE_VERIFY ? `<meta name="google-site-verification" content="${esc(process.env.GOOGLE_VERIFY)}">` : '',
    ld(p),
  ].join('');
  const body = `<main style="max-width:760px;margin:0 auto;padding:88px 20px 60px;font-family:Poppins,system-ui,sans-serif;color:#c9d5ea;line-height:1.6">${p.body}${nav}<p style="font-size:13px;color:#8c9bb8">Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.</p></main>`;
  const html = base.replace('</head>', `${head}</head>`).replace(/<noscript>[^<]*<\/noscript>/, '').replace(/<div id="root"><\/div>/, `${BOOT}<div id="root">${body}</div>`);
  if (!html.includes(body)) throw new Error('root div not found in index.html');
  const file = p.path ? `${p.path}/index.html` : 'index.html';
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, html);
}

fs.writeFileSync('robots.txt', `User-agent: *\nAllow: /\nDisallow: /api/\n\nSitemap: ${SITE}/sitemap.xml\n`);
const urls = pages.filter((p) => !p.noindex).map((p) => {
  const imgs = p.path ? '' : `<image:image><image:loc>${SITE}/og.jpg</image:loc></image:image>`;
  return `<url><loc>${SITE}/${p.path}</loc><lastmod>${today}</lastmod><changefreq>weekly</changefreq><priority>${p.path ? '0.8' : '1.0'}</priority>${imgs}</url>`;
});
fs.writeFileSync('sitemap.xml', `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:image="http://www.google.com/schemas/sitemap-image/1.1">\n${urls.join('\n')}\n</urlset>\n`);
console.log('seo: wrote', pages.length, 'pages, robots.txt, sitemap.xml');
