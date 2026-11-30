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

// images under stable names (the app bundle uses hashed ones)
fs.mkdirSync('img', { recursive: true });
const SHOTS = {
  island: 'The ChickenSMP spawn island from the south-east (path-traced render)',
  street: 'The ChickenSMP spawn island from the south-west',
  west: 'The ChickenSMP spawn island from the north-west',
  above: 'The ChickenSMP spawn island from the north-east',
};
for (const k of Object.keys(SHOTS)) fs.copyFileSync(path.join(process.env.SRC, 'assets/shots', `${k}.jpg`), `img/${k}.jpg`);
fs.copyFileSync(path.join(process.env.SRC, 'assets/shots/island.jpg'), 'og.jpg');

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
const hero = (k) => `<img src="/img/${k}.jpg" alt="${esc(SHOTS[k])}" width="1600" height="1000" style="width:100%;height:auto;max-height:56vh;object-fit:cover;border-radius:24px;display:block">`;

const pages = [
  {
    path: '',
    title: `ChickenSMP – Minecraft Survival Server (Java & Bedrock) | IP ${IP}`,
    desc: `ChickenSMP is a Minecraft survival server for Java and Bedrock ${c.VERSION}. Build with friends, trade in the player economy, do quests and PvP. Server IP: ${IP}.`,
    body: `${hero('island')}
<h1>ChickenSMP – Minecraft Survival Server</h1>
<p>${esc(EN.tagline)}</p>
<p><strong>Server IP: ${IP}</strong> · Minecraft Java &amp; Bedrock ${esc(c.VERSION)}</p>
<h2>What you can do on ChickenSMP</h2>
<ul>${features.map((f) => `<li>${esc(f)}</li>`).join('')}</ul>
<h2>How to join</h2>
${steps(['j1', 'j2', 'j3', 'j4'])}
<p><a href="/join">Full guide for Java and Bedrock</a></p>
<h2>The world</h2>
${['street', 'west', 'above'].map((k) => `<figure><img src="/img/${k}.jpg" alt="${esc(SHOTS[k])}" width="1600" height="1000" loading="lazy" style="width:100%;height:auto;border-radius:18px"><figcaption>${esc(SHOTS[k])}</figcaption></figure>`).join('')}`,
  },
  {
    path: 'join',
    title: `How to join ChickenSMP – Server IP ${IP}`,
    desc: `Join ChickenSMP in a minute. Java Edition: ${IP}. Bedrock: ${IP}, port ${c.BEDROCK_PORT}. Minecraft ${c.VERSION}.`,
    faq: true,
    body: `${hero('street')}
<h1>How to join ChickenSMP</h1>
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
    body: `${hero('above')}
<h1>ChickenSMP Store – Ranks and crate keys</h1>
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
    body: `${hero('west')}
<h1>ChickenSMP Community</h1>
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
    `<meta property="og:image" content="${SITE}/og.jpg"><meta property="og:image:width" content="1600"><meta property="og:image:height" content="1000"><meta property="og:image:alt" content="${esc(SHOTS.island)}">`,
    `<meta name="twitter:card" content="summary_large_image"><meta name="twitter:title" content="${esc(p.title)}"><meta name="twitter:description" content="${esc(p.desc)}"><meta name="twitter:image" content="${SITE}/og.jpg">`,
    '<style>#root>main a{color:#7cc4ff;text-decoration:none}#root>main h1{color:#fff;font-size:40px;line-height:1.15;margin:28px 0 10px}#root>main h2{color:#fff;margin:34px 0 8px}#root>main h3{color:#fff;margin:18px 0 4px}#root>main figure{margin:18px 0}</style>',
    process.env.GOOGLE_VERIFY ? `<meta name="google-site-verification" content="${esc(process.env.GOOGLE_VERIFY)}">` : '',
    ld(p),
  ].join('');
  const body = `<main style="max-width:760px;margin:0 auto;padding:88px 20px 60px;font-family:Poppins,system-ui,sans-serif;color:#c9d5ea;line-height:1.6">${p.body}${nav}<p style="font-size:13px;color:#8c9bb8">Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.</p></main>`;
  const html = base.replace('</head>', `${head}</head>`).replace(/<noscript>[^<]*<\/noscript>/, '').replace(/<div id="root"><\/div>/, `<div id="root">${body}</div>`);
  if (!html.includes(body)) throw new Error('root div not found in index.html');
  const file = p.path ? `${p.path}/index.html` : 'index.html';
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, html);
}

fs.writeFileSync('robots.txt', `User-agent: *\nAllow: /\nDisallow: /api/\n\nSitemap: ${SITE}/sitemap.xml\n`);
const urls = pages.filter((p) => !p.noindex).map((p) => {
  const imgs = (p.path ? [p.path === 'join' ? 'street' : p.path === 'store' ? 'above' : 'west'] : Object.keys(SHOTS))
    .map((k) => `<image:image><image:loc>${SITE}/img/${k}.jpg</image:loc></image:image>`).join('');
  return `<url><loc>${SITE}/${p.path}</loc><lastmod>${today}</lastmod><changefreq>weekly</changefreq><priority>${p.path ? '0.8' : '1.0'}</priority>${imgs}</url>`;
});
fs.writeFileSync('sitemap.xml', `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:image="http://www.google.com/schemas/sitemap-image/1.1">\n${urls.join('\n')}\n</urlset>\n`);
console.log('seo: wrote', pages.length, 'pages, robots.txt, sitemap.xml');
