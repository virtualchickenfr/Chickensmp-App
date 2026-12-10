#!/usr/bin/env bash
# Builds the installable web app (iPhone / any browser) into build/dist
set -euo pipefail
BASE="${BASE:-}"   # e.g. /Chickensmp-App for GitHub Pages
rm -rf build
npx --yes create-expo-app@latest build --template blank --yes
cp -r App.js app.json src assets build/
cd build
if [ -n "$BASE" ]; then BASE="$BASE" node -e 'const f="app.json",j=require("./"+f);j.expo.experiments={baseUrl:process.env.BASE};require("fs").writeFileSync(f,JSON.stringify(j,null,2))'; fi
npx expo install expo-updates react-native-android-widget expo-constants expo-clipboard expo-status-bar expo-font @expo/vector-icons @expo-google-fonts/poppins @react-native-async-storage/async-storage react-native-safe-area-context react-dom react-native-web @expo/metro-runtime
npx expo export --platform web --output-dir dist
cd dist
cp ../assets/apple-touch-icon.png ../assets/icon-192.png ../assets/icon-512.png .
cat > manifest.json <<JSON
{"name":"ChickenSMP","short_name":"ChickenSMP","start_url":"$BASE/","scope":"$BASE/","display":"standalone","orientation":"portrait","background_color":"#111419","theme_color":"#111419",
 "icons":[{"src":"$BASE/icon-192.png","sizes":"192x192","type":"image/png"},{"src":"$BASE/icon-512.png","sizes":"512x512","type":"image/png","purpose":"any maskable"}]}
JSON
HEADFILE="$(cd ../.. && pwd)/scripts/web-head.html" BASE="$BASE" node -e '
const fs=require("fs"),B=process.env.BASE||"";
let h=fs.readFileSync("index.html","utf8");
h=h.replace(/<meta name="viewport"[^>]*>/, `<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, viewport-fit=cover">`);
const head=`<link rel="manifest" href="${B}/manifest.json"><link rel="apple-touch-icon" href="${B}/apple-touch-icon.png"><meta name="apple-mobile-web-app-capable" content="yes"><meta name="mobile-web-app-capable" content="yes"><meta name="apple-mobile-web-app-status-bar-style" content="black-translucent"><meta name="apple-mobile-web-app-title" content="ChickenSMP"><title>ChickenSMP</title>`+fs.readFileSync(process.env.HEADFILE,"utf8");
h=h.replace("</head>", head+"</head>");
fs.writeFileSync("index.html",h);
'
cp ../src/content.js ../content.mjs
CONTENT="$(cd .. && pwd)/content.mjs" SRC="$(cd .. && pwd)" GOOGLE_VERIFY="${GOOGLE_VERIFY:-DNRtOhqYqc6V0-c2CnfOMdaCOsFu6KpTIL8cL_SvFJc}" node "$(cd ../.. && pwd)/scripts/seo.mjs"
# Google Search Console ownership file (property https://store.chickensmp.net/)
echo "google-site-verification: google2eeacf3c4ce10a95.html" > google2eeacf3c4ce10a95.html
# Terms + privacy pages (/terms, /privacy) from scripts/legal/*.md
cp ../assets/logo.png legal-logo.png
node "$(cd ../.. && pwd)/scripts/legal/page.mjs"
touch .nojekyll
cp index.html 404.html
