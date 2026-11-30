import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import {
  Animated, Easing, Image, Linking, Pressable, RefreshControl, ScrollView,
  Platform, StyleSheet, Text, View, useWindowDimensions,
} from 'react-native';
import { SafeAreaProvider, useSafeAreaInsets } from 'react-native-safe-area-context';
import { StatusBar } from 'expo-status-bar';
import * as Clipboard from 'expo-clipboard';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { Ionicons } from '@expo/vector-icons';
import {
  useFonts, Poppins_400Regular, Poppins_500Medium, Poppins_600SemiBold, Poppins_700Bold, Poppins_800ExtraBold,
} from '@expo-google-fonts/poppins';
import {
  BEDROCK_PORT, C, DISCORD, DISCORD_INVITE_API, EXTRAS, IP, KEYS, PIXELS, RANKS, RULES,
  STATUS_API, STATUS_API_BACKUP, STRINGS, TEAM, VERSION, WEBSITE,
} from './src/content';
import ProfileScreen from './src/Profile';
import Updater from './src/Updater';
import OtaUpdate from './src/OtaUpdate';
import TicketScreen from './src/Tickets';
import DailyReward from './src/Daily';
import { API } from './src/Profile';

const F = {
  r: 'Poppins_400Regular', m: 'Poppins_500Medium', s: 'Poppins_600SemiBold', b: 'Poppins_700Bold', x: 'Poppins_800ExtraBold', p: 'PixelifySans', d: 'LilitaOne',
};
const WEB = Platform.OS === 'web';
const ND = !WEB; // native driver only off the web
const REDUCED = WEB && typeof window !== 'undefined' && !!window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
const GLASS = WEB ? 'rgba(255,255,255,0.06)' : 'rgba(18,28,54,0.66)';
const GLASS_STRONG = WEB ? 'rgba(255,255,255,0.10)' : 'rgba(26,38,70,0.78)';
const EDGE = 'rgba(255,255,255,0.14)';
const SHINE = 'rgba(255,255,255,0.28)';

/* ---------------- app state ---------------- */
const Ctx = createContext(null);
const useApp = () => useContext(Ctx);

function useLiveData() {
  const [status, setStatus] = useState({ state: 'loading', players: null, max: null });
  const [discord, setDiscord] = useState({ members: null, online: null });
  const load = useCallback(async () => {
    try {
      // Two status services: a single failed lookup should not show the server as offline.
      const isMaint = (txt) => /maintenance|ᴍᴀɪɴᴛᴇɴᴀɴᴄᴇ|wartung/i.test(String(txt || ''));
      let res = null;
      try {
        const d = await (await fetch(STATUS_API)).json();
        if (d && d.online) res = { players: d.players ? d.players.online : 0, max: d.players ? d.players.max : 0, maint: isMaint([].concat((d.motd && d.motd.clean) || []).join(' ') + ' ' + (d.version || '')) };
      } catch (e) { /* try the backup */ }
      if (!res) {
        try {
          const d = await (await fetch(STATUS_API_BACKUP)).json();
          if (d && d.online) res = { players: d.players ? d.players.online : 0, max: d.players ? d.players.max : 0, maint: isMaint(((d.motd && d.motd.clean) || '') + ' ' + ((d.version && d.version.name_clean) || '')) };
        } catch (e) { /* both failed */ }
      }
      if (res) setStatus({ state: res.maint ? 'maintenance' : 'online', players: res.players, max: res.max });
      else setStatus({ state: 'offline', players: null, max: null });
    } catch (e) {
      setStatus({ state: 'offline', players: null, max: null });
    }
    try {
      let members = null; let online = null;
      try {
        const r = await fetch(DISCORD_INVITE_API);
        const d = await r.json();
        members = d.approximate_member_count ?? null; online = d.approximate_presence_count ?? null;
      } catch (e) { /* blocked (e.g. browser) – try our backend */ }
      if (members == null) {
        const r2 = await fetch(`${API}?action=discord`);
        const d2 = await r2.json();
        members = d2.members ?? null; online = d2.online ?? null;
      }
      setDiscord({ members, online });
    } catch (e) { /* keep last */ }
  }, []);
  useEffect(() => {
    load();
    const id = setInterval(load, 60000);
    return () => clearInterval(id);
  }, [load]);
  return { status, discord, reload: load };
}

/* ---------------- liquid background ---------------- */
const BLOBS = {
  blue: require('./assets/blob-blue.png'),
  sky: require('./assets/blob-sky.png'),
  purple: require('./assets/blob-purple.png'),
  green: require('./assets/blob-green.png'),
};

function Blob({ src, size, x, y, dur, delay, opacity }) {
  const v = useRef(new Animated.Value(0)).current;
  useEffect(() => {
    const loop = Animated.loop(Animated.sequence([
      Animated.timing(v, { toValue: 1, duration: dur, delay, easing: Easing.inOut(Easing.sin), useNativeDriver: true }),
      Animated.timing(v, { toValue: 0, duration: dur, easing: Easing.inOut(Easing.sin), useNativeDriver: true }),
    ]));
    loop.start();
    return () => loop.stop();
  }, [v, dur, delay]);
  const transform = [
    { translateX: v.interpolate({ inputRange: [0, 1], outputRange: [0, size * 0.18] }) },
    { translateY: v.interpolate({ inputRange: [0, 1], outputRange: [0, -size * 0.14] }) },
    { rotate: v.interpolate({ inputRange: [0, 1], outputRange: ['0deg', '40deg'] }) },
    { scaleX: v.interpolate({ inputRange: [0, 0.5, 1], outputRange: [1, 1.25, 0.9] }) },
    { scaleY: v.interpolate({ inputRange: [0, 0.5, 1], outputRange: [1, 0.85, 1.15] }) },
  ];
  return (
    <Animated.Image
      source={src}
      style={{ position: 'absolute', left: x, top: y, width: size, height: size, opacity, transform }}
      resizeMode="contain"
    />
  );
}

function LiquidBackground() {
  const { width, height } = useWindowDimensions();
  const s = Math.max(width, 360) * 1.1;
  return (
    <View style={[StyleSheet.absoluteFill, { overflow: 'hidden' }]} pointerEvents="none">
      <View style={[StyleSheet.absoluteFill, { backgroundColor: C.bg }]} />
      <Blob src={BLOBS.blue} size={s} x={-s * 0.45} y={-s * 0.35} dur={9000} delay={0} opacity={0.55} />
      <Blob src={BLOBS.purple} size={s * 0.9} x={width - s * 0.5} y={height * 0.18} dur={11000} delay={800} opacity={0.4} />
      <Blob src={BLOBS.sky} size={s * 0.8} x={-s * 0.3} y={height * 0.55} dur={10000} delay={1600} opacity={0.38} />
      <Blob src={BLOBS.green} size={s * 0.6} x={width - s * 0.35} y={height * 0.78} dur={12000} delay={400} opacity={0.18} />
      <View style={[StyleSheet.absoluteFill, { backgroundColor: 'rgba(7,12,24,0.5)' }]} />
    </View>
  );
}

const LOGO = require('./assets/logo.png');

function useIntro(duration, delay = 0) {
  const v = useRef(new Animated.Value(REDUCED ? 1 : 0)).current;
  useEffect(() => {
    if (REDUCED) return;
    Animated.timing(v, { toValue: 1, duration, delay, easing: Easing.out(Easing.cubic), useNativeDriver: ND }).start();
  }, [v, duration, delay]);
  return v;
}

function useLoop(duration, delay = 0) {
  const v = useRef(new Animated.Value(0)).current;
  useEffect(() => {
    if (REDUCED) return undefined;
    const loop = Animated.loop(Animated.sequence([
      Animated.timing(v, { toValue: 1, duration, delay, easing: Easing.inOut(Easing.sin), useNativeDriver: ND }),
      Animated.timing(v, { toValue: 0, duration, easing: Easing.inOut(Easing.sin), useNativeDriver: ND }),
    ]));
    loop.start();
    return () => loop.stop();
  }, [v, duration, delay]);
  return v;
}

// Plays once when the element scrolls into view (web), right after mount elsewhere.
function useReveal(duration = 1200) {
  const ref = useRef(null);
  const v = useRef(new Animated.Value(REDUCED ? 1 : 0)).current;
  useEffect(() => {
    if (REDUCED) return undefined;
    const run = () => Animated.timing(v, { toValue: 1, duration, easing: Easing.out(Easing.cubic), useNativeDriver: ND }).start();
    const el = ref.current;
    if (WEB && el && typeof IntersectionObserver !== 'undefined' && el instanceof Element) {
      const io = new IntersectionObserver((es) => { if (es.some((e) => e.isIntersecting)) { run(); io.disconnect(); } }, { threshold: 0.15 });
      io.observe(el);
      return () => io.disconnect();
    }
    const id = setTimeout(run, 150);
    return () => clearTimeout(id);
  }, [v, duration]);
  return [ref, v];
}

// Dark gradient over images (CSS gradient on the web, stacked bands on phones).
function Fade({ dir = 'down', style }) {
  if (WEB) return <View pointerEvents="none" dataSet={{ fade: dir }} style={[StyleSheet.absoluteFill, style]} />;
  const n = 12;
  // alpha per band from top (0) to bottom (1)
  const prof = {
    down: (t) => Math.pow(t, 1.7),
    top: (t) => Math.pow(1 - t, 1.5) * 0.6,
    left: (t) => Math.pow(1 - t, 1.5) * 0.6,
    hero: (t) => (t < 0.3 ? 0.72 - t * 1.4 : t < 0.62 ? 0.3 + (t - 0.3) * 0.4 : 0.43 + Math.pow((t - 0.62) / 0.38, 1.6) * 0.57),
    shot: (t) => (t < 0.4 ? 0.7 * (1 - t / 0.4) : t > 0.7 ? (t - 0.7) * 1.2 : 0),
  }[dir] || ((t) => t);
  return (
    <View pointerEvents="none" style={[StyleSheet.absoluteFill, { flexDirection: dir === 'left' ? 'row' : 'column' }, style]}>
      {Array.from({ length: n }).map((_, i) => (
        <View key={i} style={{ flex: 1, backgroundColor: `rgba(7,12,24,${Math.max(0, Math.min(1, prof((i + 0.5) / n))).toFixed(3)})` }} />
      ))}
    </View>
  );
}

function Pulse({ color }) {
  const v = useLoop(1100);
  return (
    <View style={{ width: 10, height: 10, alignItems: 'center', justifyContent: 'center' }}>
      <Animated.View style={{ position: 'absolute', width: 10, height: 10, borderRadius: 5, backgroundColor: color, opacity: v.interpolate({ inputRange: [0, 1], outputRange: [0.55, 0] }), transform: [{ scale: v.interpolate({ inputRange: [0, 1], outputRange: [1, 2.6] }) }] }} />
      <View style={{ width: 8, height: 8, borderRadius: 4, backgroundColor: color }} />
    </View>
  );
}

/* ---------------- building blocks ---------------- */
function Glass({ style, children, strong, accent }) {
  return (
    <View dataSet={{ glass: '1' }} style={[styles.glass, strong && { backgroundColor: GLASS_STRONG }, accent && { borderColor: accent }, style]}>
      <View style={styles.glassShine} pointerEvents="none" />
      {children}
    </View>
  );
}

function Squish({ onPress, style, children, disabled, data }) {
  const s = useRef(new Animated.Value(1)).current;
  const to = (v) => Animated.spring(s, { toValue: v, useNativeDriver: true, speed: 30, bounciness: 12 }).start();
  return (
    <Pressable onPress={onPress} disabled={disabled} onPressIn={() => to(0.95)} onPressOut={() => to(1)}>
      <Animated.View dataSet={data} style={[style, { transform: [{ scale: s }] }]}>{children}</Animated.View>
    </Pressable>
  );
}

function Btn({ label, icon, kind = 'primary', onPress, small, style }) {
  const bg = kind === 'primary' ? C.blue : kind === 'discord' ? C.discord : kind === 'done' ? C.green : GLASS_STRONG;
  const fg = kind === 'done' ? '#06210f' : '#fff';
  return (
    <Squish onPress={onPress} data={kind === 'primary' ? { btn: 'primary' } : kind === 'ghost' ? { glass: '1' } : undefined} style={[styles.btn, small && styles.btnSm, { backgroundColor: bg }, kind === 'ghost' && { borderWidth: 1, borderColor: EDGE }, kind !== 'ghost' && styles.btnGlow, kind !== 'ghost' && { shadowColor: bg }, style]}>
      {icon ? <Ionicons name={icon} size={small ? 16 : 19} color={fg} /> : null}
      <Text style={[styles.btnText, small && { fontSize: 14 }, { color: fg }]} numberOfLines={1}>{label}</Text>
    </Squish>
  );
}

function CopyBtn({ value, small, kind = 'primary', label }) {
  const { t, toast } = useApp();
  const [done, setDone] = useState(false);
  const press = async () => {
    await Clipboard.setStringAsync(value);
    setDone(true);
    toast(value === IP ? t('ipCopied') : t('copied'));
    setTimeout(() => setDone(false), 1500);
  };
  return <Btn small={small} kind={done ? 'done' : kind} icon={done ? 'checkmark' : 'copy-outline'} label={done ? t('copied') : (label || t('copy'))} onPress={press} />;
}

function Eyebrow({ children, dot, center }) {
  return (
    <View style={[styles.eyebrow, center && { alignSelf: 'center' }]}>
      {dot ? <View style={styles.eyebrowDot} /> : null}
      <Text style={styles.eyebrowText}>{children}</Text>
    </View>
  );
}

// Page header: title on a deep glass banner with a big glowing page icon.
function PageHead({ title, intro, icon = 'sparkles' }) {
  const { desk } = useApp();
  const intro2 = useIntro(1400);
  const bob = useLoop(3600);
  return (
    <View style={[styles.banner, desk && styles.bannerDesk]} dataSet={{ fade: 'banner' }}>
      <View pointerEvents="none" dataSet={{ fade: 'glow' }} style={[styles.bannerGlow, desk && { right: 30, width: 460, height: 460, top: -90 }]} />
      <Animated.View
        pointerEvents="none"
        style={[styles.bannerIcon, desk && styles.bannerIconDesk, {
          opacity: intro2.interpolate({ inputRange: [0, 1], outputRange: [0, 0.9] }),
          transform: [
            { translateY: bob.interpolate({ inputRange: [0, 1], outputRange: [0, -10] }) },
            { rotate: bob.interpolate({ inputRange: [0, 1], outputRange: ['-6deg', '4deg'] }) },
            { scale: intro2.interpolate({ inputRange: [0, 1], outputRange: [0.7, 1] }) },
          ],
        }]}
      >
        <Ionicons name={icon} size={desk ? 190 : 120} color="rgba(124,196,255,0.22)" />
      </Animated.View>
      <View style={styles.bannerEdge} pointerEvents="none" />
      <Animated.View style={[styles.bannerText, desk && { left: 40, bottom: 36, right: '40%' }, { opacity: intro2.interpolate({ inputRange: [0.2, 0.8], outputRange: [0, 1], extrapolate: 'clamp' }), transform: [{ translateY: intro2.interpolate({ inputRange: [0, 1], outputRange: [18, 0] }) }] }]}>
        <Text style={[styles.bannerTitle, desk && styles.bannerTitleDesk]}>{title}</Text>
        {intro ? <Text style={[styles.bannerIntro, desk && { fontSize: 17, lineHeight: 26 }]}>{intro}</Text> : null}
      </Animated.View>
    </View>
  );
}

function Pixel({ name, color, size = 6 }) {
  const rows = PIXELS[name];
  const shade = (hex, a) => {
    const n = parseInt(hex.slice(1), 16);
    const c = (v) => Math.max(0, Math.min(255, Math.round(v + a)));
    return `rgb(${c(n >> 16)},${c((n >> 8) & 255)},${c(n & 255)})`;
  };
  const pal = { a: shade(color, -70), b: color, c: name === 'crown' ? C.red : name === 'star' ? '#fff' : shade(color, 60), d: shade(color, -30) };
  return (
    <View>
      {rows.map((row, y) => {
        const runs = [];
        for (const ch of row) {
          const last = runs[runs.length - 1];
          if (last && last.ch === ch) last.n += 1; else runs.push({ ch, n: 1 });
        }
        return (
          <View key={y} style={{ flexDirection: 'row', height: size, marginTop: y ? -0.5 : 0 }}>
            {runs.map((r, i) => (
              <View key={i} style={{ width: r.n * size + (r.ch === '.' ? 0 : 0.5), marginRight: r.ch === '.' ? 0 : -0.5, height: size + 0.5, backgroundColor: r.ch === '.' ? 'transparent' : pal[r.ch] }} />
            ))}
          </View>
        );
      })}
    </View>
  );
}

/* ---------------- screens ---------------- */
function StatusPill() {
  const { t, live } = useApp();
  const st = live.status.state;
  const color = st === 'online' ? C.green : st === 'maintenance' ? C.gold : st === 'offline' ? C.red : C.muted;
  const text = st === 'loading' ? t('checking') : st === 'online' ? `${t('serverOnline')} · ${live.status.players}/${live.status.max}` : st === 'maintenance' ? t('serverMaint') : t('serverOffline');
  return (
    <View style={styles.statusPill}>
      <View style={[styles.statusDot, { backgroundColor: color }]} />
      <Text style={styles.statusText}>{text}</Text>
    </View>
  );
}

function OnlineNow() {
  const { t } = useApp();
  const [names, setNames] = useState(null);
  useEffect(() => {
    let alive = true;
    const load = () => fetch(`${API}?action=online`).then((r) => r.json()).then((d) => { if (alive) setNames(d.names || []); }).catch(() => {});
    load();
    const id = setInterval(load, 60000);
    return () => { alive = false; clearInterval(id); };
  }, []);
  if (!names || names.length === 0) return null;
  return (
    <Glass style={{ padding: 16, marginTop: 14 }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8, marginBottom: 12 }}>
        <View style={[styles.statusDot, { backgroundColor: C.green }]} />
        <Text style={{ color: '#fff', fontFamily: F.b, fontSize: 17 }}>{t('onlineList')}</Text>
        <Text style={{ color: C.muted, fontFamily: F.b, fontSize: 13 }}>{names.length}</Text>
      </View>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: 12 }}>
        {names.map((n) => (
          <View key={n} style={{ alignItems: 'center', width: 64 }}>
            <Image source={{ uri: `https://mc-heads.net/avatar/${encodeURIComponent(n)}/64` }} style={{ width: 44, height: 44, borderRadius: 10 }} />
            <Text style={{ color: C.soft, fontFamily: F.m, fontSize: 11, marginTop: 4 }} numberOfLines={1}>{n}</Text>
          </View>
        ))}
      </ScrollView>
    </Glass>
  );
}

const TITLE = 'ChickenSMP';

// Little pixel squares drifting up behind the hero.
const PIXELS_BG = [
  [0.06, 0.70, 10, '#7cc4ff', 7400], [0.14, 0.30, 6, '#3b7bff', 9100], [0.22, 0.82, 8, '#ffd36b', 8300],
  [0.31, 0.18, 5, '#c58bff', 10200], [0.69, 0.22, 7, '#7cc4ff', 8800], [0.78, 0.74, 9, '#3b7bff', 7700],
  [0.86, 0.36, 6, '#6be3a8', 9600], [0.93, 0.62, 8, '#c58bff', 8100], [0.47, 0.90, 6, '#7cc4ff', 9900],
  [0.58, 0.10, 5, '#ffd36b', 10800], [0.03, 0.40, 5, '#6be3a8', 11200], [0.97, 0.14, 6, '#7cc4ff', 9400],
];
function DriftPixel({ x, y, size, color, dur }) {
  const v = useLoop(dur, Math.round(dur * x) % 3000);
  return (
    <Animated.View
      pointerEvents="none"
      style={{
        position: 'absolute', left: `${x * 100}%`, top: `${y * 100}%`, width: size, height: size, borderRadius: 2, backgroundColor: color,
        opacity: v.interpolate({ inputRange: [0, 0.5, 1], outputRange: [0.15, 0.55, 0.15] }),
        transform: [{ translateY: v.interpolate({ inputRange: [0, 1], outputRange: [0, -38] }) }, { rotate: v.interpolate({ inputRange: [0, 1], outputRange: ['0deg', '45deg'] }) }],
      }}
    />
  );
}

// One side of the hero (play / Discord): round button + three lines, mirrored around the logo.
function HeroSide({ side, icon, bg, data, badge, title, line, hint, onPress, anim }) {
  const { desk } = useApp();
  const left = side === 'left';
  const button = (
    <View style={[styles.sideBtn, { backgroundColor: bg }, !desk && { width: 42, height: 42 }]} dataSet={data}>
      <Ionicons name={icon} size={desk ? 26 : 19} color="#fff" />
      {badge != null ? <View style={styles.sideBadge}><Text style={styles.sideBadgeText}>{badge}</Text></View> : null}
    </View>
  );
  const text = (
    <View style={[{ flexShrink: 1 }, desk && left && { alignItems: 'flex-end' }]}>
      <Text style={[styles.sideTitle, !desk && { fontSize: 17, lineHeight: 20 }]} numberOfLines={1}>{title}</Text>
      <Text style={[styles.sideLine, !desk && { fontSize: 12, fontFamily: F.s }]} numberOfLines={1}>{line}</Text>
      {desk ? <Text style={styles.sideHint} numberOfLines={1}>{hint}</Text> : null}
    </View>
  );
  return (
    <Animated.View style={[desk ? { flex: 1, alignItems: left ? 'flex-end' : 'flex-start' } : { flex: 1 }, anim]}>
      <Pressable onPress={onPress} accessibilityRole="button" accessibilityLabel={`${title}: ${line}`}>
        <View dataSet={{ side: '1' }} style={[styles.side, !desk && styles.sideMob]}>
          {desk && left ? text : button}
          {desk && left ? button : text}
        </View>
      </Pressable>
    </Animated.View>
  );
}

// Home opener: a real in-game screenshot of the spawn, play button with the IP on the left,
// the logo in the middle, Discord on the right, the headline under it.
const SPAWN_SUNRISE = require('./assets/shots/spawn-sunrise.jpg');
const SPAWN_AVENUE = require('./assets/shots/spawn-avenue.jpg');
function PortalHero({ headerH }) {
  const { t, live, desk, toast } = useApp();
  const { width } = useWindowDimensions();
  const bg = useIntro(1800, 0);
  const logo = useIntro(1300, 250);
  const sides = useIntro(1000, 750);
  const late = useIntro(900, 1000);
  const bob = useLoop(3800);
  const st = live.status.state;
  const rise = (v, d) => ({ opacity: v, transform: [{ translateY: v.interpolate({ inputRange: [0, 1], outputRange: [d, 0] }) }] });
  const lw = desk ? Math.min(480, width * 0.36) : Math.min(width - 56, 420);
  const copy = async () => { await Clipboard.setStringAsync(IP); toast(t('ipCopied')); };
  const play = (
    <HeroSide
      side="left" icon="play" bg={C.blue} data={{ btn: 'primary' }} anim={rise(sides, 14)}
      badge={st === 'online' ? live.status.players : null}
      title={t('playNow')} line={IP}
      hint={st === 'maintenance' ? t('hMaint') : t('hCopyHint')}
      onPress={copy}
    />
  );
  const discord = (
    <HeroSide
      side="right" icon="logo-discord" bg={C.discord} anim={rise(sides, 14)}
      title="Discord"
      line={live.discord.members ? `${live.discord.members.toLocaleString('de-DE')} ${t('members')}` : t(desk ? 'discordCommunity' : 'discordShort')}
      hint={t('clickJoin')}
      onPress={() => Linking.openURL(DISCORD)}
    />
  );
  const logoEl = (
    <View dataSet={{ tilt: '1' }} accessibilityRole="header" accessibilityLabel={TITLE}>
      <Animated.Image
        source={LOGO}
        resizeMode="contain"
        style={{
          width: lw, height: lw * (441 / 1024), opacity: logo,
          transform: [
            { translateY: Animated.add(logo.interpolate({ inputRange: [0, 1], outputRange: [30, 0] }), bob.interpolate({ inputRange: [0, 1], outputRange: [0, -10] })) },
            { scale: logo.interpolate({ inputRange: [0, 1], outputRange: [0.88, 1] }) },
          ],
        }}
      />
    </View>
  );
  const words = (
    <Animated.View style={[{ alignItems: 'center', paddingHorizontal: 8 }, rise(late, 12)]}>
      <Text style={[styles.heroHead, desk && styles.heroHeadDesk]}>{t('heroHead')}</Text>
      <Text style={[styles.heroSub, desk && styles.heroSubDesk]}>{t('heroSub')}</Text>
    </Animated.View>
  );
  return (
    <View style={[styles.logoHero, { paddingTop: headerH + (desk ? 46 : 22), paddingBottom: desk ? 90 : 46, minHeight: desk ? 600 : undefined }]}>
      <Animated.Image
        source={SPAWN_SUNRISE}
        resizeMode="cover"
        accessibilityLabel={t('spawnAlt')}
        style={[StyleSheet.absoluteFill, { width: '100%', height: '100%', opacity: bg, transform: [{ scale: bg.interpolate({ inputRange: [0, 1], outputRange: [1.08, 1] }) }] }]}
      />
      <Fade dir="hero" />
      <View pointerEvents="none" dataSet={{ fade: 'shadow' }} style={[styles.logoGlow, { width: lw * 1.6, height: lw * 0.9, top: headerH + 10, backgroundColor: WEB ? 'transparent' : 'rgba(7,12,24,0.25)' }]} />
      {desk ? (
        <View style={styles.heroRow}>
          {play}
          {logoEl}
          {discord}
        </View>
      ) : (
        <View style={{ width: '100%', maxWidth: 528, alignItems: 'center' }}>{logoEl}</View>
      )}
      <View style={{ marginTop: desk ? 8 : 14, width: '100%', alignItems: 'center' }}>{words}</View>
      {desk ? null : <View style={{ flexDirection: 'row', gap: 10, width: '100%', maxWidth: 528, marginTop: 20 }}>{play}{discord}</View>}
    </View>
  );
}

function SectionHead({ title, intro }) {
  const { desk } = useApp();
  return (
    <View style={{ marginTop: desk ? 72 : 40, marginBottom: desk ? 22 : 14 }}>
      <Text style={[styles.secTitle, desk && styles.secTitleDesk]}>{title}</Text>
      {intro ? <Text style={[styles.secIntro, desk && { fontSize: 17, lineHeight: 26 }]}>{intro}</Text> : null}
    </View>
  );
}

// Counts up to a number when it first scrolls into view.
function CountUp({ value, style, format = (v) => Math.round(v).toLocaleString('de-DE') }) {
  const [shown, setShown] = useState(0);
  const ref = useRef(null);
  useEffect(() => {
    if (value == null) return undefined;
    if (REDUCED) { setShown(value); return undefined; }
    let raf; let start = null; let io;
    const run = () => {
      const step = (ts) => {
        if (start == null) start = ts;
        const k = Math.min(1, (ts - start) / 1400);
        setShown(value * (1 - Math.pow(1 - k, 3)));
        if (k < 1) raf = requestAnimationFrame(step);
      };
      raf = requestAnimationFrame(step);
    };
    const el = ref.current;
    if (WEB && el && typeof IntersectionObserver !== 'undefined' && el instanceof Element) {
      io = new IntersectionObserver((es) => { if (es.some((e) => e.isIntersecting)) { run(); io.disconnect(); } }, { threshold: 0.3 });
      io.observe(el);
    } else run();
    return () => { if (io) io.disconnect(); if (raf) cancelAnimationFrame(raf); };
  }, [value]);
  return <Text ref={ref} style={style}>{value == null ? '–' : format(shown)}</Text>;
}

function useBoard() {
  const [board, setBoard] = useState(null);
  useEffect(() => {
    let alive = true;
    fetch(`${API}?action=leaderboard`).then((r) => r.json()).then((j) => { if (alive) setBoard(j); }).catch(() => {});
    return () => { alive = false; };
  }, []);
  return board;
}

const fmtHoursTicks = (v) => { const h = (v || 0) / 72000; return h >= 1 ? `${Math.round(h).toLocaleString('de-DE')} h` : `${Math.round(h * 60)} min`; };
const fmtMoney = (v) => {
  const n = Number(v || 0);
  if (n >= 1e9) return `$${(n / 1e9).toFixed(1)}B`;
  if (n >= 1e6) return `$${(n / 1e6).toFixed(1)}M`;
  if (n >= 1e3) return `$${(n / 1e3).toFixed(1)}K`;
  return `$${Math.round(n)}`;
};
const headUrl = (p, size, body) => {
  const id = p.uuid && !/^0{8}-0{4}-0{4}/.test(p.uuid) ? p.uuid : 'MHF_Steve';
  return `https://mc-heads.net/${body ? 'body' : 'avatar'}/${id}/${size}`;
};

function TopPlayers({ board }) {
  const { t, desk } = useApp();
  const [key, setKey] = useState('playtime');
  const bars = useRef([...Array(10)].map(() => new Animated.Value(0))).current;
  const rows = (board && board[key]) || [];
  const max = rows.length > 3 ? rows[3].value : 1;
  const fmt = key === 'playtime' ? fmtHoursTicks : key === 'balance' ? fmtMoney : (v) => Math.round(v).toLocaleString('de-DE');
  const [ref, seen] = useReveal(900);
  useEffect(() => {
    bars.forEach((b) => b.setValue(0));
    Animated.stagger(70, rows.map((r, i) => Animated.timing(bars[i], { toValue: Math.min(1, r.value / max), duration: 900, easing: Easing.out(Easing.cubic), useNativeDriver: false }))).start();
  }, [key, board]); // eslint-disable-line react-hooks/exhaustive-deps
  const podium = [rows[1], rows[0], rows[2]];
  const heights = [desk ? 120 : 84, desk ? 160 : 112, desk ? 96 : 66];
  const medal = ['#c9d5ea', '#ffd36b', '#e3a06b'];
  const place = [2, 1, 3];
  return (
    <View ref={ref}>
      <Segmented
        items={[{ id: 'playtime', label: t('stPlaytime') }, { id: 'playerKills', label: t('stKills') }, { id: 'balance', label: t('stBalance') }]}
        value={key}
        onChange={setKey}
      />
      {!rows.length ? <Text style={[styles.tileSub, { marginTop: 16 }]}>{board ? t('nobodyYet') : t('checking')}</Text> : (
        <Animated.View style={[desk && { flexDirection: 'row', gap: 22, alignItems: 'flex-end' }, { opacity: seen }]}>
          <View style={[styles.podium, desk && { flex: 1 }]}>
            {podium.map((p, i) => (p ? (
              <View key={p.uuid + key} style={styles.podiumCol}>
                <Image source={{ uri: headUrl(p, desk ? 120 : 90, true) }} style={{ width: desk ? 66 : 50, height: desk ? 120 : 90 }} resizeMode="contain" />
                <Text style={styles.podiumName} numberOfLines={1}>{p.name}</Text>
                <Text style={[styles.podiumVal, { color: medal[i] }]}>{fmt(p.value)}</Text>
                <View dataSet={{ glass: '1' }} style={[styles.podiumBlock, { height: heights[i], borderColor: medal[i] + '66' }]}>
                  <Text style={[styles.podiumPlace, { color: medal[i] }]}>{place[i]}</Text>
                </View>
              </View>
            ) : <View key={i} style={styles.podiumCol} />))}
          </View>
          <Glass style={[{ padding: 14, gap: 10, marginTop: desk ? 0 : 16 }, desk && { flex: 1.2, padding: 20 }]}>
            {rows.slice(3).map((p, i) => (
              <View key={p.uuid + key} style={styles.lbRow}>
                <Text style={styles.lbPos}>{i + 4}</Text>
                <Image source={{ uri: headUrl(p, 40) }} style={styles.lbHead} />
                <View style={{ flex: 1 }}>
                  <View style={{ flexDirection: 'row', justifyContent: 'space-between' }}>
                    <Text style={styles.lbName} numberOfLines={1}>{p.name}</Text>
                    <Text style={styles.lbVal}>{fmt(p.value)}</Text>
                  </View>
                  <View style={styles.lbTrack}>
                    <Animated.View style={[styles.lbFill, { width: bars[i + 3].interpolate({ inputRange: [0, 1], outputRange: ['0%', '100%'] }) }]} dataSet={{ btn: 'primary' }} />
                  </View>
                </View>
              </View>
            ))}
            {rows.length <= 3 ? <Text style={styles.tileSub}>{t('nobodyYet')}</Text> : null}
          </Glass>
        </Animated.View>
      )}
    </View>
  );
}

// Web: true once the element scrolled into view (phones: right away).
function useInView(ref) {
  const [seen, setSeen] = useState(!WEB);
  useEffect(() => {
    const el = ref.current;
    if (!WEB || !el || typeof IntersectionObserver === 'undefined' || !(el instanceof Element)) { setSeen(true); return undefined; }
    const io = new IntersectionObserver((es) => { if (es.some((e) => e.isIntersecting)) { setSeen(true); io.disconnect(); } }, { threshold: 0.35 });
    io.observe(el);
    return () => io.disconnect();
  }, [ref]);
  return seen;
}

// Big home tile: title in the corner over its own picture; on hover it lifts and shows where it leads.
function Tile({ title, sub, tip, onPress, style, children, minH, photo }) {
  const { desk } = useApp();
  const body = (
    <View dataSet={onPress ? { glass: '1', tile: '1', zoom: photo ? '1' : undefined } : { glass: '1' }} style={[styles.glass, styles.tile, { minHeight: minH }, !desk && { borderRadius: 24 }]}>
      {photo ? (
        <View style={StyleSheet.absoluteFill} pointerEvents="none">
          <Image source={photo} resizeMode="cover" dataSet={{ zoomimg: '1' }} style={{ width: '100%', height: '100%' }} />
          <Fade dir="shot" />
        </View>
      ) : null}
      <View style={styles.glassShine} pointerEvents="none" />
      {children}
      <View style={styles.tileHead} pointerEvents="none">
        <Text style={[styles.tileHeadTitle, desk && { fontSize: 22 }]}>{title}</Text>
        {sub ? <Text style={styles.tileHeadSub} numberOfLines={2}>{sub}</Text> : null}
      </View>
      {WEB && tip ? (
        <View dataSet={{ tiptag: '1' }} style={styles.tipTag} pointerEvents="none">
          <Text style={styles.tipText}>{tip}</Text>
          <Ionicons name="chevron-forward" size={13} color="#0b1426" />
        </View>
      ) : null}
    </View>
  );
  if (!onPress) return <View style={style}>{body}</View>;
  return (
    <Pressable onPress={onPress} style={style} accessibilityRole="button" accessibilityLabel={title}>{body}</Pressable>
  );
}

// "How to join" tile: the Minecraft add-server screen, filled in by itself.
const MC_NAME = 'ChickenSMP';
function McJoin() {
  const { t, toast, desk } = useApp();
  const ref = useRef(null);
  const seen = useInView(ref);
  const total = MC_NAME.length + IP.length;
  const [n, setN] = useState(REDUCED ? total : 0);
  const [blink, setBlink] = useState(true);
  useEffect(() => {
    if (!seen || n >= total) return undefined;
    const id = setTimeout(() => setN((v) => v + 1), n === 0 ? 500 : n === MC_NAME.length ? 650 : 75);
    return () => clearTimeout(id);
  }, [seen, n, total]);
  useEffect(() => {
    const id = setInterval(() => setBlink((b) => !b), 530);
    return () => clearInterval(id);
  }, []);
  const name = MC_NAME.slice(0, Math.min(n, MC_NAME.length));
  const addr = IP.slice(0, Math.max(0, n - MC_NAME.length));
  const onName = n < MC_NAME.length;
  const cursor = (on) => (on && blink ? '_' : ' ');
  const copy = async () => { await Clipboard.setStringAsync(IP); toast(t('ipCopied')); };
  const fs = desk ? 21 : 17;
  return (
    <View ref={ref} dataSet={{ mcbg: '1' }} style={styles.mcScreen}>
      <View style={[styles.mcForm, { paddingTop: desk ? 92 : 76 }]}>
        <Text style={[styles.mcLabel, { fontSize: fs - 3 }]}>{t('mcName')}</Text>
        <View style={styles.mcBox}><Text style={[styles.mcInput, { fontSize: fs }]} numberOfLines={1}>{name}{cursor(onName)}</Text></View>
        <Text style={[styles.mcLabel, { fontSize: fs - 3, marginTop: 12 }]}>{t('mcAddr')}</Text>
        <View style={styles.mcBox}><Text style={[styles.mcInput, { fontSize: fs }]} numberOfLines={1}>{addr}{cursor(!onName)}</Text></View>
        <Pressable onPress={copy} style={{ marginTop: 16 }} accessibilityRole="button" accessibilityLabel={t('copyIp')}>
          <View dataSet={{ mcbtn: '1' }} style={styles.mcBtn}><Text style={[styles.mcBtnText, { fontSize: fs - 2 }]}>{t('copyIp')}</Text></View>
        </Pressable>
      </View>
    </View>
  );
}

// Store tile: the four rank crowns in their colours.
function CrownBob({ r, i, size }) {
  const v = useLoop(3200, i * 420);
  return (
    <Animated.View style={{ alignItems: 'center', transform: [{ translateY: v.interpolate({ inputRange: [0, 1], outputRange: [0, -8] }) }] }}>
      <Pixel name="crown" color={r.color} size={size} />
      <Text style={[styles.crownName, { color: r.color }]} numberOfLines={1}>{r.name}</Text>
      <Text style={styles.crownPrice}>{r.price}</Text>
    </Animated.View>
  );
}
function StoreArt() {
  const { desk } = useApp();
  const size = desk ? 6 : 5;
  return (
    <View style={styles.tileArt}>
      <View pointerEvents="none" dataSet={{ fade: 'glow' }} style={[styles.artGlow, { backgroundColor: WEB ? 'transparent' : 'rgba(255,184,107,0.08)' }]} />
      <View style={{ flexDirection: 'row', gap: desk ? 14 : 12, alignItems: 'flex-end' }}>
        {RANKS.map((r, i) => <CrownBob key={r.name} r={r} i={i} size={size} />)}
      </View>
    </View>
  );
}

// Top players tile: the three most active players on a small podium.
function TopArt({ board }) {
  const { t, desk } = useApp();
  const rows = (board && board.playtime) || [];
  if (!rows.length) return <View style={styles.tileArt}><Text style={styles.tileSub}>{board ? t('nobodyYet') : t('checking')}</Text></View>;
  const order = [rows[1], rows[0], rows[2]];
  const h = desk ? [30, 46, 20] : [26, 38, 16];
  const col = ['#c9d5ea', '#ffd36b', '#e3a06b'];
  return (
    <View style={[styles.tileArt, { justifyContent: 'flex-end', paddingBottom: 0 }]}>
      <View style={{ flexDirection: 'row', alignItems: 'flex-end', gap: 8 }}>
        {order.map((p, i) => (p ? (
          <View key={p.uuid} style={{ alignItems: 'center', width: desk ? 92 : 84 }}>
            <Image source={{ uri: headUrl(p, 100, true) }} style={{ width: desk ? 50 : 44, height: desk ? 96 : 84 }} resizeMode="contain" />
            <Text style={styles.podiumName} numberOfLines={1}>{p.name}</Text>
            <View style={[styles.miniBlock, { height: h[i], borderColor: col[i] + '77' }]}><Text style={[styles.miniPlace, { color: col[i] }]}>{[2, 1, 3][i]}</Text></View>
          </View>
        ) : <View key={i} style={{ width: desk ? 92 : 84 }} />))}
      </View>
    </View>
  );
}

// Team tile: the three heads of the team.
function TeamArt() {
  const { desk } = useApp();
  return (
    <View style={styles.tileArt}>
      <View style={{ flexDirection: 'row', gap: desk ? 16 : 12 }}>
        {TEAM.map((m) => (
          <View key={m.name} style={{ alignItems: 'center', width: desk ? 84 : 76 }}>
            <Image source={{ uri: `https://mc-heads.net/avatar/${encodeURIComponent(m.name)}/96` }} style={[styles.teamHead, { borderColor: m.color }]} />
            <Text style={[styles.crownName, { color: m.color, marginTop: 8 }]} numberOfLines={1}>{m.role}</Text>
          </View>
        ))}
      </View>
    </View>
  );
}

// Live tile: players online right now, how many joined so far, the version.
function LiveArt({ board }) {
  const { t, live, desk } = useApp();
  const st = live.status.state;
  const color = st === 'online' ? C.green : st === 'maintenance' ? C.gold : st === 'offline' ? C.red : C.muted;
  return (
    <View style={[styles.tileArt, { alignItems: 'flex-start', justifyContent: 'flex-end', paddingHorizontal: desk ? 24 : 20 }]}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
        <Pulse color={color} />
        {st === 'online'
          ? <CountUp value={live.status.players} style={[styles.liveNum, !desk && { fontSize: 44, lineHeight: 50 }]} />
          : <Text style={[styles.liveNum, { color, fontSize: desk ? 34 : 28, lineHeight: desk ? 40 : 34 }]}>{st === 'maintenance' ? t('maintWord') : st === 'offline' ? t('offline') : '…'}</Text>}
      </View>
      <Text style={styles.liveLabel}>{st === 'online' ? t('onlineList') : st === 'maintenance' ? t('hMaint') : t('serverOffline')}</Text>
      <View style={styles.liveFacts}>
        <View style={styles.liveFact}><Ionicons name="people" size={14} color={C.sky} /><CountUp value={board ? board.players : null} style={styles.liveFactNum} /><Text style={styles.liveFactText}>{t('stJoined')}</Text></View>
        <View style={styles.liveFact}><Ionicons name="cube" size={14} color={C.gold} /><Text style={styles.liveFactNum}>{VERSION}</Text><Text style={styles.liveFactText}>Java & Bedrock</Text></View>
      </View>
    </View>
  );
}

function HomeScreen({ go }) {
  const { t, toast, desk, jump } = useApp();
  const board = useBoard();
  const lbY = useRef(0);
  const top1 = board && board.playtime && board.playtime[0];
  const join = <Tile title={t('cardJoin')} sub={t('bJoinSub')} tip={t('tipJoin')} onPress={() => go('join')} minH={desk ? 340 : 300} style={desk ? { flex: 2 } : null}><McJoin /></Tile>;
  const store = <Tile title={t('cardStore')} sub={t('bStoreSub')} tip={t('tipStore')} onPress={() => go('store')} minH={desk ? 340 : 230} style={desk ? { flex: 1 } : null}><StoreArt /></Tile>;
  const top = <Tile title={t('topTitle')} sub={top1 ? `#1 ${top1.name} · ${fmtHoursTicks(top1.value)}` : null} tip={t('tipTop')} onPress={() => jump(lbY.current)} minH={desk ? 260 : 240} style={desk ? { flex: 1 } : null}><TopArt board={board} /></Tile>;
  const team = <Tile title={t('bTeam')} sub={t('bTeamSub')} tip={t('tipTeam')} onPress={() => go('community')} minH={desk ? 260 : 200} style={desk ? { flex: 1 } : null}><TeamArt /></Tile>;
  const liveT = <Tile title={t('bLive')} minH={desk ? 300 : 210} style={desk ? { flex: 1 } : null}><LiveArt board={board} /></Tile>;
  const spawn = <Tile title={t('bSpawn')} sub={t('bSpawnSub')} tip={t('tipSpawn')} onPress={() => go('join')} photo={SPAWN_AVENUE} minH={desk ? 300 : 220} style={desk ? { flex: 2 } : null} />;
  return (
    <View>
      <View style={{ gap: desk ? 18 : 12 }}>
        {desk ? (
          <>
            <View style={styles.bentoRow}>{join}{store}</View>
            <View style={styles.bentoRow}>{spawn}{liveT}</View>
            <View style={styles.bentoRow}>{top}{team}</View>
          </>
        ) : (
          <>{join}{spawn}{store}{liveT}{top}{team}</>
        )}
      </View>

      <View style={{ marginTop: desk ? 18 : 12 }}>
        <DailyReward ui={{ t, toast, Glass, Btn }} go={go} />
      </View>
      <OnlineNow />

      <View onLayout={(e) => { lbY.current = e.nativeEvent.layout.y; }}>
        <SectionHead title={t('topTitle')} intro={t('topIntro')} />
        <TopPlayers board={board} />
      </View>
    </View>
  );
}

function ChipCard({ icon, tint, value, label }) {
  return (
    <Glass style={styles.chipCard} strong>
      <View style={[styles.chipIcon, { backgroundColor: tint + '2a' }]}><Ionicons name={icon} size={18} color={tint} /></View>
      <Text style={styles.chipValue} numberOfLines={1}>{value}</Text>
      <Text style={styles.chipLabel} numberOfLines={1}>{label.toUpperCase()}</Text>
    </Glass>
  );
}

function Segmented({ items, value, onChange }) {
  const [w, setW] = useState(0);
  const idx = Math.max(0, items.findIndex((i) => i.id === value));
  const pos = useRef(new Animated.Value(idx)).current;
  const stretch = useRef(new Animated.Value(1)).current;
  useEffect(() => {
    Animated.parallel([
      Animated.spring(pos, { toValue: idx, useNativeDriver: true, speed: 14, bounciness: 9 }),
      Animated.sequence([
        Animated.timing(stretch, { toValue: 1.25, duration: 110, useNativeDriver: true }),
        Animated.spring(stretch, { toValue: 1, useNativeDriver: true, speed: 16, bounciness: 14 }),
      ]),
    ]).start();
  }, [idx, pos, stretch]);
  const seg = w ? (w - 8) / items.length : 0;
  return (
    <Glass style={styles.segment} strong>
      <View style={{ flexDirection: 'row' }} onLayout={(e) => setW(e.nativeEvent.layout.width + 8)}>
        {seg ? (
          <Animated.View
            style={[styles.segmentPill, { width: seg, transform: [{ translateX: Animated.multiply(pos, seg) }, { scaleX: stretch }] }]}
          />
        ) : null}
        {items.map((it) => (
          <Pressable key={it.id} style={styles.segmentItem} onPress={() => onChange(it.id)}>
            <Text style={[styles.segmentText, it.id === value && { color: '#fff' }]} numberOfLines={1}>{it.label}</Text>
          </Pressable>
        ))}
      </View>
    </Glass>
  );
}

function Field({ label, value, copy }) {
  return (
    <View style={styles.field}>
      <View style={{ flex: 1 }}>
        <Text style={styles.fieldLabel}>{label.toUpperCase()}</Text>
        <Text style={styles.fieldValue}>{value}</Text>
      </View>
      {copy ? <CopyBtn small value={value} /> : null}
    </View>
  );
}

function Steps({ items }) {
  return (
    <View style={{ gap: 12, marginTop: 16 }}>
      {items.map((s, i) => (
        <View key={i} style={{ flexDirection: 'row', gap: 12, alignItems: 'flex-start' }}>
          <View style={styles.stepNum}><Text style={styles.stepNumText}>{i + 1}</Text></View>
          <Text style={styles.stepText}>{s}</Text>
        </View>
      ))}
    </View>
  );
}

function HelpPanel() {
  const { t } = useApp();
  return (
    <Glass style={{ padding: 20, marginTop: 16, alignItems: 'center' }}>
      <Text style={styles.h2}>{t('helpTitle')}</Text>
      <Text style={[styles.body, { textAlign: 'center', marginBottom: 14 }]}>{t('helpText')}</Text>
      <Btn kind="discord" icon="logo-discord" label={t('joinDiscord')} onPress={() => Linking.openURL(DISCORD)} />
    </Glass>
  );
}

function EditionCard({ ed }) {
  const { t } = useApp();
  return (
    <Glass style={{ padding: 24, flex: 1 }}>
      <View style={styles.joinHead}>
        <Text style={styles.h2}>{ed === 'java' ? 'JAVA EDITION' : 'BEDROCK EDITION'}</Text>
        <View style={[styles.chip, ed === 'bedrock' && { backgroundColor: 'rgba(61,220,132,0.15)' }]}>
          <Text style={[styles.chipText, ed === 'bedrock' && { color: C.green }]}>{ed === 'java' ? 'PC · Mac' : 'Mobile · Console'}</Text>
        </View>
      </View>
      <View style={{ gap: 10 }}>
        <Field label={t('address')} value={IP} copy />
        {ed === 'java' ? <Field label={t('version')} value={VERSION} /> : <Field label={t('port')} value={BEDROCK_PORT} copy />}
      </View>
      <Steps items={ed === 'java' ? [t('j1'), t('j2'), t('j3'), t('j4')] : [t('b1'), t('b2'), t('b3'), t('b4')]} />
    </Glass>
  );
}

function JoinScreen() {
  const { t, desk } = useApp();
  const [ed, setEd] = useState('java');
  if (desk) {
    return (
      <View>
        <PageHead title={t('joinTitle')} intro={t('joinIntro')} icon="game-controller" />
        <View style={styles.dRow}>
          <EditionCard ed="java" />
          <EditionCard ed="bedrock" />
        </View>
        <HelpPanel />
      </View>
    );
  }
  return (
    <View>
      <PageHead title={t('joinTitle')} intro={t('joinIntro')} icon="game-controller" />
      <Segmented items={[{ id: 'java', label: 'Java' }, { id: 'bedrock', label: 'Bedrock' }]} value={ed} onChange={setEd} />
      <Glass style={{ padding: 20, marginTop: 14 }}>
        <View style={styles.joinHead}>
          <Text style={styles.h2}>{ed === 'java' ? 'JAVA EDITION' : 'BEDROCK EDITION'}</Text>
          <View style={[styles.chip, ed === 'bedrock' && { backgroundColor: 'rgba(61,220,132,0.15)' }]}>
            <Text style={[styles.chipText, ed === 'bedrock' && { color: C.green }]}>{ed === 'java' ? 'PC · Mac' : 'Mobile · Console'}</Text>
          </View>
        </View>
        <View style={{ gap: 10 }}>
          <Field label={t('address')} value={IP} copy />
          {ed === 'java' ? <Field label={t('version')} value={VERSION} /> : <Field label={t('port')} value={BEDROCK_PORT} copy />}
        </View>
        <Steps items={ed === 'java' ? [t('j1'), t('j2'), t('j3'), t('j4')] : [t('b1'), t('b2'), t('b3'), t('b4')]} />
      </Glass>
      <HelpPanel />
    </View>
  );
}

function PackageCard({ it }) {
  const { t } = useApp();
  const [open, setOpen] = useState(false);
  const h = useRef(new Animated.Value(0)).current;
  useEffect(() => {
    Animated.spring(h, { toValue: open ? 1 : 0, useNativeDriver: false, speed: 14, bounciness: 6 }).start();
  }, [open, h]);
  const price = it.price === 'free' ? t('free') : it.price || t('askPrice');
  return (
    <Glass style={[styles.pkg, it.popular && styles.pkgPopular]} accent={it.popular ? 'rgba(255,140,50,0.6)' : null}>
      {it.popular ? (
        <View style={styles.badge}><Ionicons name="flame" size={12} color="#fff" /><Text style={styles.badgeText}>{t('popular').toUpperCase()}</Text></View>
      ) : null}
      <View style={styles.pkgMedia}><Pixel name={it.art} color={it.color} size={it.art === 'crown' ? 8 : 7} /></View>
      <Text style={styles.pkgName}>{it.name}</Text>
      {it.tag ? <Text style={[styles.pkgTag, { color: it.color }]}>{it.tag}</Text> : null}
      <View style={styles.pkgPrice}>
        <Text style={[styles.pkgPriceMain, !it.price && { color: C.muted, fontSize: 15 }]}>{price}</Text>
        {it.per ? <Text style={styles.pkgPer}>{t(it.per)}</Text> : null}
      </View>
      <Text style={[styles.body, { textAlign: 'center', marginTop: 6 }]}>{t(it.desc)}</Text>
      <Animated.View style={{ overflow: 'hidden', maxHeight: h.interpolate({ inputRange: [0, 1], outputRange: [0, 260] }), opacity: h, alignSelf: 'stretch' }}>
        <View style={styles.perks}>
          {it.perks.map((p) => (
            <View key={p} style={{ flexDirection: 'row', gap: 10, alignItems: 'center' }}>
              <View style={[styles.perkDot, { backgroundColor: it.color }]} />
              <Text style={styles.perkText}>{p.startsWith('pack5:') ? `${t('kPack5')} ${p.slice(6)}` : t(p)}</Text>
            </View>
          ))}
        </View>
      </Animated.View>
      <View style={styles.pkgActions}>
        <Squish onPress={() => setOpen(!open)} style={styles.infoBtn}>
          <Ionicons name={open ? 'chevron-up' : 'information-circle-outline'} size={22} color={C.soft} />
        </Squish>
        <View style={{ flex: 1 }}>
          <Btn small icon="chatbubble" label={t(it.claim ? 'claim' : 'buy')} onPress={() => Linking.openURL(DISCORD)} />
        </View>
      </View>
    </Glass>
  );
}

function StoreScreen() {
  const { t, desk } = useApp();
  const [cat, setCat] = useState('ranks');
  const data = cat === 'ranks' ? RANKS : cat === 'keys' ? KEYS : EXTRAS;
  const desc = cat === 'ranks' ? t('ranksDesc') : cat === 'keys' ? t('keysDesc') : t('extrasDesc');
  return (
    <View>
      <PageHead title={t('storeTitle')} intro={t('storeIntro')} icon="cart" />
      <Segmented items={[{ id: 'ranks', label: t('catRanks') }, { id: 'keys', label: t('catKeys') }, { id: 'extras', label: t('catExtras') }]} value={cat} onChange={setCat} />
      <Text style={[styles.body, { textAlign: 'center', marginVertical: 14 }]}>{desc}</Text>
      <View style={desk ? styles.dGrid : { gap: 14 }}>
        {data.map((it) => <View key={it.name} style={desk ? (data.length === 4 ? styles.dGrid4 : styles.dGrid3) : null}><PackageCard it={it} /></View>)}
      </View>
      <Glass style={{ padding: 20, marginTop: 16 }}>
        <View style={[styles.tab, { backgroundColor: C.blue }]} />
        <Text style={[styles.h2, { textAlign: 'center' }]}>{t('howTitle')}</Text>
        <Steps items={[t('h1'), t('h2'), t('h3'), t('h4')]} />
      </Glass>
    </View>
  );
}

function CommunityScreen({ go }) {
  const { t, live, desk } = useApp();
  const d = live.discord;
  const ticketCard = (
    <Squish onPress={() => go('tickets')} style={{ marginBottom: 14 }}>
      <Glass style={styles.card} accent="rgba(59,123,255,0.55)">
        <View style={[styles.cardStripe, { backgroundColor: C.blue }]} />
        <View style={[styles.cardIcon, { backgroundColor: 'rgba(59,123,255,0.22)' }]}>
          <Ionicons name="chatbubble-ellipses" size={26} color={C.sky} />
        </View>
        <View style={{ flex: 1 }}>
          <Text style={styles.cardTitle}>{t('tkCard').toUpperCase()}</Text>
          <Text style={[styles.cardSub, { color: C.sky }]}>{t('tkCardSub')}</Text>
        </View>
        <Ionicons name="chevron-forward" size={20} color={C.muted} />
      </Glass>
    </Squish>
  );
  const discordCard = (
    <Glass style={{ padding: 22, alignItems: 'center' }} accent="rgba(88,101,242,0.55)">
      <View style={[styles.cardIcon, { backgroundColor: 'rgba(88,101,242,0.25)', marginBottom: 10 }]}>
        <Ionicons name="logo-discord" size={28} color="#fff" />
      </View>
      <Text style={styles.h2}>{t('discordTitle')}</Text>
      <Text style={[styles.body, { textAlign: 'center' }]}>{t('discordText')}</Text>
      <View style={{ flexDirection: 'row', gap: 22, marginVertical: 14 }}>
        <Count value={d.members} label={t('members')} />
        <Count value={d.online} label={t('onlineNow')} dot />
      </View>
      <Btn kind="discord" icon="logo-discord" label={t('joinDiscord')} onPress={() => Linking.openURL(DISCORD)} />
    </Glass>
  );
  const rules = (
    <View style={{ gap: 10 }}>
      {RULES.map((r, i) => (
        <Glass key={r} style={styles.rule}>
          <View style={styles.ruleNum}><Text style={styles.ruleNumText}>{i + 1}</Text></View>
          <View style={{ flex: 1 }}>
            <Text style={styles.ruleTitle}>{t(r)}</Text>
            <Text style={styles.ruleText}>{t(r + 'p')}</Text>
          </View>
        </Glass>
      ))}
    </View>
  );
  const team = (
    <View style={styles.teamGrid}>
      {TEAM.map((m) => (
        <Glass key={m.name} style={[styles.member, desk && { width: TEAM.length >= 4 ? '23.5%' : '32%' }]}>
          <Image source={{ uri: `https://mc-heads.net/avatar/${m.name}/96` }} style={[styles.avatar, { shadowColor: m.color }]} />
          <Text style={styles.memberName} numberOfLines={1} adjustsFontSizeToFit>{m.name}</Text>
          <View style={[styles.role, { backgroundColor: m.color + '2e' }]}>
            <Text style={[styles.roleText, { color: m.color }]}>{(m.roleKey ? t(m.roleKey) : m.role).toUpperCase()}</Text>
          </View>
          <Text style={styles.memberText}>{t(m.text)}</Text>
        </Glass>
      ))}
    </View>
  );
  if (desk) {
    return (
      <View>
        <PageHead title={t('tabCommunity')} intro={t('discordText')} icon="people" />
        <View style={[styles.dRow, { alignItems: 'flex-start' }]}>
          <View style={{ flex: 1 }}>
            {ticketCard}
            {discordCard}
          </View>
          <View style={{ flex: 1.3 }}>
            <Text style={[styles.dSection, { marginTop: 0 }]}>{t('rulesTitle')}</Text>
            <Text style={[styles.body, { marginBottom: 14 }]}>{t('rulesIntro')}</Text>
            {rules}
            <Text style={styles.note}>{t('rulesNote')}</Text>
          </View>
        </View>
        <Text style={styles.dSection}>{t('teamTitle')}</Text>
        {team}
      </View>
    );
  }
  return (
    <View>
      <PageHead title={t('tabCommunity')} intro={t('discordText')} icon="people" />
      <Squish onPress={() => go('tickets')} style={{ marginBottom: 14 }}>
        <Glass style={styles.card} accent="rgba(59,123,255,0.55)">
          <View style={[styles.cardStripe, { backgroundColor: C.blue }]} />
          <View style={[styles.cardIcon, { backgroundColor: 'rgba(59,123,255,0.22)' }]}>
            <Ionicons name="chatbubble-ellipses" size={26} color={C.sky} />
          </View>
          <View style={{ flex: 1 }}>
            <Text style={styles.cardTitle}>{t('tkCard').toUpperCase()}</Text>
            <Text style={[styles.cardSub, { color: C.sky }]}>{t('tkCardSub')}</Text>
          </View>
          <Ionicons name="chevron-forward" size={20} color={C.muted} />
        </Glass>
      </Squish>
      <Glass style={{ padding: 22, alignItems: 'center' }} accent="rgba(88,101,242,0.55)">
        <View style={[styles.cardIcon, { backgroundColor: 'rgba(88,101,242,0.25)', marginBottom: 10 }]}>
          <Ionicons name="logo-discord" size={28} color="#fff" />
        </View>
        <Text style={styles.h2}>{t('discordTitle')}</Text>
        <Text style={[styles.body, { textAlign: 'center' }]}>{t('discordText')}</Text>
        <View style={{ flexDirection: 'row', gap: 22, marginVertical: 14 }}>
          <Count value={d.members} label={t('members')} />
          <Count value={d.online} label={t('onlineNow')} dot />
        </View>
        <Btn kind="discord" icon="logo-discord" label={t('joinDiscord')} onPress={() => Linking.openURL(DISCORD)} />
      </Glass>

      <SectionHead title={t('rulesTitle')} intro={t('rulesIntro')} />
      <View style={{ gap: 10 }}>
        {RULES.map((r, i) => (
          <Glass key={r} style={styles.rule}>
            <View style={styles.ruleNum}><Text style={styles.ruleNumText}>{i + 1}</Text></View>
            <View style={{ flex: 1 }}>
              <Text style={styles.ruleTitle}>{t(r)}</Text>
              <Text style={styles.ruleText}>{t(r + 'p')}</Text>
            </View>
          </Glass>
        ))}
      </View>
      <Text style={[styles.note]}>{t('rulesNote')}</Text>

      <SectionHead title={t('teamTitle')} />
      <View style={[styles.teamGrid, { marginTop: 0 }]}>
        {TEAM.map((m) => (
          <Glass key={m.name} style={styles.member}>
            <Image source={{ uri: `https://mc-heads.net/avatar/${m.name}/96` }} style={[styles.avatar, { shadowColor: m.color }]} />
            <Text style={styles.memberName} numberOfLines={1} adjustsFontSizeToFit>{m.name}</Text>
            <View style={[styles.role, { backgroundColor: m.color + '2e' }]}>
              <Text style={[styles.roleText, { color: m.color }]}>{(m.roleKey ? t(m.roleKey) : m.role).toUpperCase()}</Text>
            </View>
            <Text style={styles.memberText}>{t(m.text)}</Text>
          </Glass>
        ))}
      </View>

      <Pressable onPress={() => Linking.openURL(WEBSITE)} style={{ alignItems: 'center', marginTop: 22 }}>
        <Text style={{ color: C.sky, fontFamily: F.b }}>store.chickensmp.net</Text>
      </Pressable>
      <Text style={[styles.note, { textAlign: 'center' }]}>© {new Date().getFullYear()} ChickenSMP · {t('disclaimer')}</Text>
    </View>
  );
}

function Count({ value, label, dot }) {
  return (
    <View style={{ alignItems: 'center' }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
        {dot ? <View style={[styles.statusDot, { backgroundColor: C.green }]} /> : null}
        <Text style={{ color: '#fff', fontFamily: F.x, fontSize: 22 }}>{value ?? '–'}</Text>
      </View>
      <Text style={styles.chipLabel}>{label.toUpperCase()}</Text>
    </View>
  );
}

/* ---------------- shell ---------------- */
const TABS = [
  { id: 'home', icon: 'home', label: 'tabHome' },
  { id: 'join', icon: 'game-controller', label: 'tabJoin' },
  { id: 'store', icon: 'cart', label: 'tabStore' },
  { id: 'community', icon: 'people', label: 'tabCommunity' },
  { id: 'profile', icon: 'person-circle', label: 'tabProfile' },
];

function TabBar({ tab, setTab }) {
  const { t } = useApp();
  const insets = useSafeAreaInsets();
  const [w, setW] = useState(0);
  const idx = Math.max(0, TABS.findIndex((x) => x.id === (tab === 'tickets' ? 'community' : tab)));
  const pos = useRef(new Animated.Value(idx)).current;
  const sx = useRef(new Animated.Value(1)).current;
  const sy = useRef(new Animated.Value(1)).current;
  useEffect(() => {
    Animated.parallel([
      Animated.spring(pos, { toValue: idx, useNativeDriver: true, speed: 12, bounciness: 10 }),
      Animated.sequence([
        Animated.parallel([
          Animated.timing(sx, { toValue: 1.45, duration: 120, easing: Easing.out(Easing.quad), useNativeDriver: true }),
          Animated.timing(sy, { toValue: 0.78, duration: 120, easing: Easing.out(Easing.quad), useNativeDriver: true }),
        ]),
        Animated.parallel([
          Animated.spring(sx, { toValue: 1, useNativeDriver: true, speed: 10, bounciness: 16 }),
          Animated.spring(sy, { toValue: 1, useNativeDriver: true, speed: 10, bounciness: 16 }),
        ]),
      ]),
    ]).start();
  }, [idx, pos, sx, sy]);
  const seg = w / TABS.length;
  return (
    <View style={[styles.tabWrap, { paddingBottom: Math.max(insets.bottom, 10) }]} pointerEvents="box-none">
      <Glass style={styles.tabBar} strong>
        <View style={{ flexDirection: 'row' }} onLayout={(e) => setW(e.nativeEvent.layout.width)}>
          {w ? (
            <Animated.View
              style={[styles.tabBlob, { width: seg - 8, transform: [{ translateX: Animated.add(Animated.multiply(pos, seg), 4) }, { scaleX: sx }, { scaleY: sy }] }]}
            />
          ) : null}
          {TABS.map((x) => {
            const on = x.id === (tab === 'tickets' ? 'community' : tab);
            return (
              <Pressable key={x.id} style={styles.tabItem} onPress={() => setTab(x.id)}>
                <Ionicons name={on ? x.icon : x.icon + '-outline'} size={22} color={on ? '#fff' : C.muted} />
                <Text style={[styles.tabLabel, on && { color: '#fff' }]} numberOfLines={1}>{t(x.label)}</Text>
              </Pressable>
            );
          })}
        </View>
      </Glass>
    </View>
  );
}

function Header({ lang, setLang }) {
  const { live, t } = useApp();
  return (
    <View style={styles.header}>
      <Image source={require('./assets/logo.png')} style={styles.logo} resizeMode="contain" />
      <View style={{ flex: 1 }} />
      <View style={[styles.statusPill, { marginTop: 0, marginRight: 8 }]}>
        <View style={[styles.statusDot, { backgroundColor: live.status.state === 'online' ? C.green : live.status.state === 'maintenance' ? C.gold : live.status.state === 'offline' ? C.red : C.muted }]} />
        <Text style={styles.statusText}>{live.status.state === 'online' ? live.status.players : live.status.state === 'maintenance' ? t('maintShort') : '–'}</Text>
      </View>
      <Glass style={styles.lang} strong>
        {['de', 'en'].map((l) => (
          <Pressable key={l} onPress={() => setLang(l)} style={[styles.langBtn, lang === l && { backgroundColor: C.blue }]}>
            <Text style={[styles.langText, lang === l && { color: '#fff' }]}>{l.toUpperCase()}</Text>
          </Pressable>
        ))}
      </Glass>
    </View>
  );
}

function DeskHeader({ lang, setLang, tab, go }) {
  const { t, live } = useApp();
  const cur = tab === 'tickets' ? 'community' : tab;
  return (
    <View style={styles.dHeader}>
      <Pressable onPress={() => go('home')}>
        <Image source={require('./assets/logo.png')} style={{ width: 150, height: 46 }} resizeMode="contain" />
      </Pressable>
      <View style={styles.dNav}>
        {TABS.map((x) => {
          const on = x.id === cur;
          return (
            <Pressable key={x.id} onPress={() => go(x.id)} style={[styles.dNavItem, on && styles.dNavOn]}>
              <Ionicons name={on ? x.icon : x.icon + '-outline'} size={17} color={on ? '#fff' : C.muted} />
              <Text style={[styles.dNavText, on && { color: '#fff' }]}>{t(x.label)}</Text>
            </Pressable>
          );
        })}
      </View>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
        <View style={[styles.statusPill, { marginTop: 0 }]}>
          <View style={[styles.statusDot, { backgroundColor: live.status.state === 'online' ? C.green : live.status.state === 'maintenance' ? C.gold : live.status.state === 'offline' ? C.red : C.muted }]} />
          <Text style={styles.statusText}>{live.status.state === 'online' ? `${live.status.players} ${t('online')}` : live.status.state === 'maintenance' ? t('serverMaint') : '–'}</Text>
        </View>
        <CopyBtn value={IP} label={IP} small />
        <Glass style={styles.lang} strong>
          {['de', 'en'].map((l) => (
            <Pressable key={l} onPress={() => setLang(l)} style={[styles.langBtn, lang === l && { backgroundColor: C.blue }]}>
              <Text style={[styles.langText, lang === l && { color: '#fff' }]}>{l.toUpperCase()}</Text>
            </Pressable>
          ))}
        </Glass>
      </View>
    </View>
  );
}

function DeskFooter({ go }) {
  const { t } = useApp();
  return (
    <View style={styles.dFooter}>
      <View style={{ flex: 1.4 }}>
        <Image source={require('./assets/logo.png')} style={{ width: 130, height: 40 }} resizeMode="contain" />
        <Text style={[styles.note, { maxWidth: 380 }]}>© {new Date().getFullYear()} ChickenSMP · {t('disclaimer')}</Text>
      </View>
      <View style={{ flex: 1, gap: 8 }}>
        {TABS.map((x) => (
          <Pressable key={x.id} onPress={() => go(x.id)}><Text style={styles.dFootLink}>{t(x.label)}</Text></Pressable>
        ))}
      </View>
      <View style={{ flex: 1, gap: 8 }}>
        <Pressable onPress={() => Linking.openURL(DISCORD)}><Text style={styles.dFootLink}>Discord</Text></Pressable>
        <Pressable onPress={() => go('tickets')}><Text style={styles.dFootLink}>{t('tkCard')}</Text></Pressable>
        <Text style={[styles.dFootLink, { color: C.muted }]}>{IP}</Text>
      </View>
    </View>
  );
}

// Web: every tab has its own URL (/join, /store, ...) so search engines can list them.
const ROUTES = ['home', 'join', 'store', 'community', 'profile', 'tickets'];
const pathTab = () => {
  if (!WEB || typeof window === 'undefined') return 'home';
  const seg = window.location.pathname.replace(/^\/+|\/+$/g, '').split('/')[0];
  return ROUTES.includes(seg) ? seg : 'home';
};
const PAGE_TITLES = {
  home: `ChickenSMP – Minecraft Survival Server (Java & Bedrock) | IP ${IP}`,
  join: `How to join ChickenSMP – Server IP ${IP}`,
  store: 'ChickenSMP Store – Ranks and Crate Keys',
  community: 'ChickenSMP Community – Rules, Team and Discord',
};

function Shell() {
  const insets = useSafeAreaInsets();
  const { width } = useWindowDimensions();
  const desk = WEB && width >= 900;
  const [lang, setLangState] = useState('en');
  const [tab, setTab] = useState(pathTab);
  const [toastMsg, setToastMsg] = useState(null);
  const [refreshing, setRefreshing] = useState(false);
  const [headerH, setHeaderH] = useState(desk ? 78 : 64);
  const toastAnim = useRef(new Animated.Value(0)).current;
  const fade = useRef(new Animated.Value(1)).current;
  const scrollY = useRef(new Animated.Value(0)).current;
  const scrollRef = useRef(null);
  const heroH = useRef(0);
  const live = useLiveData();

  useEffect(() => {
    AsyncStorage.getItem('csmp-lang').then((v) => { if (v === 'de' || v === 'en') setLangState(v); }).catch(() => {});
  }, []);
  const setLang = (l) => { setLangState(l); AsyncStorage.setItem('csmp-lang', l).catch(() => {}); };
  const t = useCallback((k) => (STRINGS[lang] && STRINGS[lang][k]) || STRINGS.en[k] || k, [lang]);

  const toast = useCallback((msg) => {
    setToastMsg(msg);
    toastAnim.setValue(0);
    Animated.sequence([
      Animated.spring(toastAnim, { toValue: 1, useNativeDriver: ND, speed: 18, bounciness: 10 }),
      Animated.delay(1300),
      Animated.timing(toastAnim, { toValue: 0, duration: 200, useNativeDriver: ND }),
    ]).start();
  }, [toastAnim]);

  useEffect(() => {
    if (!WEB) return undefined;
    const onPop = () => { setTab(pathTab()); scrollRef.current?.scrollTo({ y: 0, animated: false }); scrollY.setValue(0); };
    window.addEventListener('popstate', onPop);
    return () => window.removeEventListener('popstate', onPop);
  }, [scrollY]);
  useEffect(() => {
    if (!WEB || typeof document === 'undefined') return;
    const own = { profile: t('profileTitle'), tickets: t('tkTitle') };
    document.title = PAGE_TITLES[tab] || `${own[tab] || 'ChickenSMP'} – ChickenSMP`;
  }, [tab, t]);

  const go = (id) => {
    if (id === tab) return;
    if (WEB) {
      const url = id === 'home' ? '/' : `/${id}`;
      if (window.location.pathname !== url) window.history.pushState({ tab: id }, '', url);
    }
    Animated.timing(fade, { toValue: 0, duration: 140, easing: Easing.in(Easing.quad), useNativeDriver: ND }).start(() => {
      setTab(id);
      scrollRef.current?.scrollTo({ y: 0, animated: false });
      scrollY.setValue(0);
      Animated.timing(fade, { toValue: 1, duration: 420, easing: Easing.out(Easing.cubic), useNativeDriver: ND }).start();
    });
  };

  const onRefresh = async () => { setRefreshing(true); await live.reload(); setRefreshing(false); };
  // Scroll to a spot on the home page (y inside the page, under the hero).
  const jump = useCallback((y) => { scrollRef.current?.scrollTo({ y: Math.max(0, heroH.current + y - headerH - 12), animated: true }); }, [headerH]);
  const ctx = useMemo(() => ({ t, lang, toast, live, desk, jump }), [t, lang, toast, live, desk, jump]);
  const home = tab === 'home';
  // The top bar is clear over the home render and turns into frosted glass once you scroll.
  const barOpacity = home ? scrollY.interpolate({ inputRange: [0, 120], outputRange: [0, 1], extrapolate: 'clamp' }) : 1;
  const pageFade = { opacity: fade, transform: [{ translateY: fade.interpolate({ inputRange: [0, 1], outputRange: [16, 0] }) }] };

  return (
    <Ctx.Provider value={ctx}>
      <View style={{ flex: 1, backgroundColor: C.bg, overflow: 'hidden' }}>
        <StatusBar style="light" />
        <LiquidBackground />
        <Animated.ScrollView
          ref={scrollRef}
          style={{ flex: 1, zIndex: 0 }}
          scrollEventThrottle={16}
          onScroll={Animated.event([{ nativeEvent: { contentOffset: { y: scrollY } } }], { useNativeDriver: ND })}
          contentContainerStyle={{ paddingBottom: desk ? 40 : 120 + insets.bottom }}
          refreshControl={<RefreshControl refreshing={refreshing} onRefresh={onRefresh} tintColor="#fff" colors={[C.blue]} progressBackgroundColor={C.surface} progressViewOffset={headerH} />}
        >
          {home ? (
            <Animated.View style={{ opacity: fade }} onLayout={(e) => { heroH.current = e.nativeEvent.layout.height; }}><PortalHero headerH={headerH} /></Animated.View>
          ) : <View style={{ height: headerH + (desk ? 28 : 10) }} />}
          <View style={[styles.page, desk && styles.pageDesk]}>
            <Animated.View style={pageFade}>
              {tab === 'home' && <HomeScreen go={go} />}
              {tab === 'join' && <JoinScreen />}
              {tab === 'store' && <StoreScreen />}
              {tab === 'community' && <CommunityScreen go={go} />}
              {tab === 'profile' && <ProfileScreen ui={{ t, lang, toast, Glass, Btn, Segmented, PageHead, go, desk }} />}
              {tab === 'tickets' && <TicketScreen ui={{ t, lang, toast, Glass, Btn, PageHead, desk }} go={go} />}
            </Animated.View>
            {desk ? <DeskFooter go={go} /> : null}
          </View>
        </Animated.ScrollView>

        <View style={styles.topBar} pointerEvents="box-none" onLayout={(e) => setHeaderH(Math.round(e.nativeEvent.layout.height))}>
          <Animated.View pointerEvents="none" dataSet={{ glassbar: '1' }} style={[StyleSheet.absoluteFill, styles.topBarBg, { opacity: barOpacity }]} />
          <View style={[styles.topBarInner, desk && { maxWidth: 1264 }, { paddingTop: insets.top }]}>
            {desk ? <DeskHeader lang={lang} setLang={setLang} tab={tab} go={go} /> : <Header lang={lang} setLang={setLang} />}
          </View>
        </View>

        {desk ? null : <TabBar tab={tab} setTab={go} />}
        <Updater t={t} Btn={Btn} />
        <OtaUpdate t={t} />
        {toastMsg ? (
          <Animated.View
            pointerEvents="none"
            style={[styles.toast, { bottom: desk ? 32 : 104 + insets.bottom, opacity: toastAnim, transform: [{ scale: toastAnim.interpolate({ inputRange: [0, 1], outputRange: [0.7, 1] }) }] }]}
          >
            <Ionicons name="checkmark-circle" size={18} color="#06210f" />
            <Text style={styles.toastText}>{toastMsg}</Text>
          </Animated.View>
        ) : null}
      </View>
    </Ctx.Provider>
  );
}

export default function App() {
  const [loaded] = useFonts({ Poppins_400Regular, Poppins_500Medium, Poppins_600SemiBold, Poppins_700Bold, Poppins_800ExtraBold, PixelifySans: require('./assets/fonts/PixelifySans_400Regular.ttf'), LilitaOne: require('./assets/fonts/LilitaOne_400Regular.ttf') });
  if (!loaded) return <View style={{ flex: 1, backgroundColor: C.bg }} />;
  return (
    <SafeAreaProvider>
      <Shell />
    </SafeAreaProvider>
  );
}

/* ---------------- styles ---------------- */
const styles = StyleSheet.create({
  frame: { flex: 1, width: '100%', maxWidth: 560, alignSelf: 'center' },
  page: { width: '100%', maxWidth: 560, alignSelf: 'center', paddingHorizontal: 16 },
  pageDesk: { maxWidth: 1264, paddingHorizontal: 32 },
  topBar: { position: 'absolute', top: 0, left: 0, right: 0, zIndex: 30, elevation: 30 },
  topBarBg: { backgroundColor: WEB ? 'transparent' : 'rgba(7,12,24,0.94)', borderBottomWidth: WEB ? 0 : 1, borderBottomColor: 'rgba(255,255,255,0.06)' },
  topBarInner: { width: '100%', maxWidth: 560, alignSelf: 'center' },
  dHeader: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingHorizontal: 32, paddingVertical: 14 },
  dNav: { flexDirection: 'row', gap: 2, padding: 4, borderRadius: 999, backgroundColor: 'rgba(255,255,255,0.06)', borderWidth: 1, borderColor: 'rgba(255,255,255,0.12)', overflow: 'hidden' },

  heroOuter: { position: 'absolute', left: 0, right: 0, alignItems: 'center' },
  heroInner: { width: '100%', maxWidth: 560, paddingHorizontal: 20 },
  heroInnerDesk: { maxWidth: 1264, paddingHorizontal: 32 },
  heroStatus: { alignSelf: 'flex-start', flexDirection: 'row', alignItems: 'center', gap: 10, paddingHorizontal: 14, paddingVertical: 8, borderRadius: 999, backgroundColor: 'rgba(7,12,24,0.42)', borderWidth: 1, borderColor: 'rgba(255,255,255,0.14)', marginBottom: 14 },
  heroStatusText: { color: '#fff', fontFamily: F.s, fontSize: 13.5 },
  heroWord: { color: '#fff', fontFamily: F.x, fontSize: 52, lineHeight: 60, letterSpacing: -1.5, textShadowColor: 'rgba(0,0,0,0.35)', textShadowRadius: 24, textShadowOffset: { width: 0, height: 6 } },
  heroWordDesk: { fontSize: 84, lineHeight: 92, letterSpacing: -2.8 },
  heroLead: { color: C.soft, fontFamily: F.r, fontSize: 16, lineHeight: 25, marginTop: 10, maxWidth: 520 },
  heroLeadDesk: { fontSize: 20, lineHeight: 31, marginTop: 14, maxWidth: 560 },
  heroActions: { flexDirection: 'row', flexWrap: 'wrap', gap: 12, marginTop: 24 },
  heroMeta: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginTop: 18 },
  metaChip: { flexDirection: 'row', alignItems: 'center', gap: 7, paddingHorizontal: 12, paddingVertical: 7, borderRadius: 999, backgroundColor: 'rgba(7,12,24,0.38)', borderWidth: 1, borderColor: 'rgba(255,255,255,0.12)' },
  metaText: { color: C.soft, fontFamily: F.m, fontSize: 12.5 },

  banner: { height: 230, borderRadius: 26, overflow: 'hidden', marginBottom: 18, backgroundColor: '#0c1630' },
  bannerDesk: { height: 340, borderRadius: 32, marginBottom: 26 },
  bannerGlow: { position: 'absolute', right: -60, top: -40, width: 320, height: 320, borderRadius: 400, backgroundColor: WEB ? 'transparent' : 'rgba(59,123,255,0.16)' },
  bannerIcon: { position: 'absolute', right: 10, top: 6 },
  bannerIconDesk: { right: 90, top: 40 },

  heroHead: { color: '#fff', fontFamily: F.d, fontSize: 30, lineHeight: 35, textAlign: 'center', letterSpacing: 0.4, textShadowColor: 'rgba(0,0,0,0.65)', textShadowRadius: 18 },
  heroHeadDesk: { fontSize: 50, lineHeight: 56 },
  heroSub: { color: '#e4ecfb', fontFamily: F.m, fontSize: 15, lineHeight: 23, textAlign: 'center', marginTop: 8, maxWidth: 520, textShadowColor: 'rgba(0,0,0,0.7)', textShadowRadius: 12 },
  heroSubDesk: { fontSize: 18, lineHeight: 28, marginTop: 10, maxWidth: 600 },
  heroRow: { flexDirection: 'row', alignItems: 'center', width: '100%', maxWidth: 1200, gap: 28 },
  side: { flexDirection: 'row', alignItems: 'center', gap: 16, paddingVertical: 10, paddingHorizontal: 12, borderRadius: 22 },
  sideMob: { gap: 10, paddingVertical: 10, paddingHorizontal: 10, backgroundColor: 'rgba(15,24,48,0.6)', borderWidth: 1, borderColor: 'rgba(255,255,255,0.12)', borderRadius: 18 },
  sideBtn: { width: 60, height: 60, borderRadius: 999, alignItems: 'center', justifyContent: 'center' },
  sideBadge: { position: 'absolute', top: -6, right: -8, minWidth: 24, height: 20, paddingHorizontal: 6, borderRadius: 999, backgroundColor: C.green, alignItems: 'center', justifyContent: 'center', borderWidth: 2, borderColor: C.bg },
  sideBadgeText: { color: '#06210f', fontFamily: F.x, fontSize: 11 },
  sideTitle: { color: '#fff', fontFamily: F.d, fontSize: 22, lineHeight: 26, letterSpacing: 0.3, textShadowColor: 'rgba(0,0,0,0.6)', textShadowRadius: 12 },
  sideLine: { color: '#fff', fontFamily: F.b, fontSize: 15, marginTop: 1, textShadowColor: 'rgba(0,0,0,0.6)', textShadowRadius: 10 },
  sideHint: { color: '#c9d5ea', fontFamily: F.m, fontSize: 12.5, marginTop: 2, textShadowColor: 'rgba(0,0,0,0.6)', textShadowRadius: 8 },
  bentoRow: { flexDirection: 'row', gap: 18 },
  tile: { flex: 1, padding: 0, borderRadius: 28, overflow: 'hidden' },
  tileHead: { position: 'absolute', top: 0, left: 0, right: 0, paddingTop: 18, paddingHorizontal: 20 },
  tileHeadTitle: { color: '#fff', fontFamily: F.d, fontSize: 22, lineHeight: 27, letterSpacing: 0.3, textShadowColor: 'rgba(0,0,0,0.55)', textShadowRadius: 10 },
  tileHeadSub: { color: C.soft, fontFamily: F.m, fontSize: 13, marginTop: 2, maxWidth: 420 },
  tipTag: { position: 'absolute', top: 16, right: 16, flexDirection: 'row', alignItems: 'center', gap: 3, paddingLeft: 12, paddingRight: 8, paddingVertical: 6, borderRadius: 999, backgroundColor: '#e8f2ff' },
  tipText: { color: '#0b1426', fontFamily: F.b, fontSize: 12 },
  tileArt: { flex: 1, alignItems: 'center', justifyContent: 'center', paddingTop: 78, paddingBottom: 22, paddingHorizontal: 16 },
  artGlow: { position: 'absolute', width: '80%', height: '70%', top: '22%', borderRadius: 999 },
  crownName: { fontFamily: F.b, fontSize: 12, marginTop: 6 },
  crownPrice: { color: C.soft, fontFamily: F.m, fontSize: 11.5, marginTop: 1 },
  miniBlock: { alignSelf: 'stretch', marginTop: 6, borderTopLeftRadius: 10, borderTopRightRadius: 10, borderWidth: 1, borderBottomWidth: 0, backgroundColor: 'rgba(255,255,255,0.06)', alignItems: 'center', justifyContent: 'center' },
  miniPlace: { fontFamily: F.x, fontSize: 15 },
  teamHead: { width: 64, height: 64, borderRadius: 16, borderWidth: 2 },
  liveNum: { color: '#fff', fontFamily: F.d, fontSize: 60, lineHeight: 66, letterSpacing: 0.5 },
  liveLabel: { color: C.soft, fontFamily: F.m, fontSize: 14, marginTop: 2 },
  liveFacts: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginTop: 16 },
  liveFact: { flexDirection: 'row', alignItems: 'center', gap: 6, paddingHorizontal: 10, paddingVertical: 6, borderRadius: 999, backgroundColor: 'rgba(7,12,24,0.45)', borderWidth: 1, borderColor: 'rgba(255,255,255,0.1)' },
  liveFactNum: { color: '#fff', fontFamily: F.b, fontSize: 12.5 },
  liveFactText: { color: C.muted, fontFamily: F.m, fontSize: 12 },
  mcScreen: { flex: 1, alignItems: 'center', justifyContent: 'center', backgroundColor: '#121827', paddingHorizontal: 20, paddingBottom: 22 },
  mcForm: { width: '100%', maxWidth: 400, paddingTop: 70 },
  mcLabel: { color: '#a0a0a0', fontFamily: F.p, marginBottom: 5 },
  mcBox: { height: 40, backgroundColor: '#000', borderWidth: 2, borderColor: '#a0a0a0', justifyContent: 'center', paddingHorizontal: 9 },
  mcInput: { color: '#e0e0e0', fontFamily: F.p },
  mcBtn: { height: 40, alignItems: 'center', justifyContent: 'center', backgroundColor: '#3b4664', borderWidth: 2, borderColor: '#05070d', borderTopColor: '#7d8bb0', borderLeftColor: '#7d8bb0' },
  mcBtnText: { color: '#fff', fontFamily: F.p, textShadowColor: '#1b1f2b', textShadowOffset: { width: 2, height: 2 }, textShadowRadius: 0 },
  logoHero: { alignItems: 'center', justifyContent: 'center', paddingHorizontal: 20, paddingBottom: 40, overflow: 'hidden' },
  logoGlow: { position: 'absolute', alignSelf: 'center', top: '18%', borderRadius: 999, backgroundColor: WEB ? 'transparent' : 'rgba(59,123,255,0.12)' },

  statsRow: { flexDirection: 'row', gap: 10 },
  statCard: { flex: 1, padding: 14, gap: 2 },
  statNum: { color: '#fff', fontFamily: F.x, fontSize: 26, lineHeight: 32, marginTop: 6, letterSpacing: -0.5 },
  statLabel: { color: C.muted, fontFamily: F.m, fontSize: 12 },
  podium: { flexDirection: 'row', alignItems: 'flex-end', gap: 10, marginTop: 18 },
  podiumCol: { flex: 1, alignItems: 'center' },
  podiumName: { color: '#fff', fontFamily: F.b, fontSize: 13.5, marginTop: 6, maxWidth: '100%' },
  podiumVal: { fontFamily: F.s, fontSize: 12.5, marginBottom: 8 },
  podiumBlock: { width: '100%', borderTopLeftRadius: 18, borderTopRightRadius: 18, borderWidth: 1, borderBottomWidth: 0, alignItems: 'center', paddingTop: 10, backgroundColor: 'rgba(255,255,255,0.06)', overflow: 'hidden' },
  podiumPlace: { fontFamily: F.d, fontSize: 34 },
  lbRow: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  lbPos: { width: 22, color: C.muted, fontFamily: F.b, fontSize: 14, textAlign: 'center' },
  lbHead: { width: 34, height: 34, borderRadius: 8 },
  lbName: { color: '#fff', fontFamily: F.s, fontSize: 14, flex: 1 },
  lbVal: { color: C.soft, fontFamily: F.m, fontSize: 13 },
  lbTrack: { height: 6, borderRadius: 3, backgroundColor: 'rgba(255,255,255,0.08)', marginTop: 6, overflow: 'hidden' },
  lbFill: { height: 6, borderRadius: 3, backgroundColor: C.blue },
  bannerEdge: { ...StyleSheet.absoluteFillObject, borderRadius: 26, borderWidth: 1, borderColor: 'rgba(255,255,255,0.12)' },
  bannerText: { position: 'absolute', left: 20, right: 20, bottom: 18 },
  bannerTitle: { color: '#fff', fontFamily: F.d, fontSize: 38, lineHeight: 44, letterSpacing: 0.3 },
  bannerTitleDesk: { fontSize: 60, lineHeight: 64, letterSpacing: -2 },
  bannerIntro: { color: C.soft, fontFamily: F.r, fontSize: 14.5, lineHeight: 22, marginTop: 4, maxWidth: 560 },

  secTitle: { color: '#fff', fontFamily: F.d, fontSize: 32, lineHeight: 38, letterSpacing: 0.3 },
  secTitleDesk: { fontSize: 46, lineHeight: 52, letterSpacing: -1.6 },
  secIntro: { color: C.muted, fontFamily: F.r, fontSize: 15, lineHeight: 23, marginTop: 4, maxWidth: 600 },
  shot: { borderRadius: 26, overflow: 'hidden', backgroundColor: C.surface },
  shotEdge: { ...StyleSheet.absoluteFillObject, borderRadius: 26, borderWidth: 1, borderColor: 'rgba(255,255,255,0.12)' },
  shotCap: { position: 'absolute', left: 18, right: 18, bottom: 16, color: '#fff', fontFamily: F.s, fontSize: 16 },
  tileTitle: { color: '#fff', fontFamily: F.b, fontSize: 18 },
  tileSub: { color: C.muted, fontFamily: F.m, fontSize: 13.5, marginTop: 2 },
  dNavItem: { flexDirection: 'row', alignItems: 'center', gap: 7, paddingVertical: 9, paddingHorizontal: 16, borderRadius: 999, cursor: 'pointer' },
  dNavOn: { backgroundColor: C.blue },
  dNavText: { color: C.muted, fontFamily: F.b, fontSize: 14 },
  dHero: { flexDirection: 'row', alignItems: 'center', paddingVertical: 24, marginBottom: 12 },
  dHeroTitle: { color: '#fff', fontFamily: F.x, fontSize: 64, lineHeight: 70 },
  dShowcase: { padding: 32, alignItems: 'center', minHeight: 420, justifyContent: 'center' },
  dRow: { flexDirection: 'row', gap: 22 },
  dTile: { padding: 24, height: 210, borderRadius: 28 },
  dGrid: { flexDirection: 'row', flexWrap: 'wrap', gap: 20 },
  dGrid3: { width: '31.8%' },
  dGrid4: { width: '23.4%' },
  dSection: { color: '#fff', fontFamily: F.d, fontSize: 44, lineHeight: 50, letterSpacing: 0.3, marginTop: 48, marginBottom: 14 },
  dFooter: { flexDirection: 'row', gap: 32, marginTop: 56, paddingTop: 28, borderTopWidth: 1, borderTopColor: 'rgba(255,255,255,0.08)' },
  dFootLink: { color: C.soft, fontFamily: F.m, fontSize: 14 },
  glass: {
    backgroundColor: GLASS, borderRadius: 24, borderWidth: 1, borderColor: EDGE, overflow: 'hidden',
  },
  glassShine: {
    position: 'absolute', top: 0, left: 18, right: 18, height: 1, backgroundColor: SHINE,
  },
  btn: {
    minHeight: 52, paddingHorizontal: 22, borderRadius: 16, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 10,
  },
  btnSm: { minHeight: 42, paddingHorizontal: 14, borderRadius: 12, gap: 7 },
  btnGlow: { shadowOpacity: 0.6, shadowRadius: 18, shadowOffset: { width: 0, height: 10 }, elevation: 6 },
  btnText: { color: '#fff', fontFamily: F.b, fontSize: 16 },

  header: { flexDirection: 'row', alignItems: 'center', paddingHorizontal: 16, paddingVertical: 10 },
  logo: { width: 112, height: 48 },
  lang: { flexDirection: 'row', padding: 4, borderRadius: 14 },
  langBtn: { paddingHorizontal: 10, paddingVertical: 5, borderRadius: 10 },
  langText: { color: C.muted, fontFamily: F.b, fontSize: 12 },

  eyebrow: {
    alignSelf: 'flex-start', flexDirection: 'row', alignItems: 'center', gap: 8, paddingHorizontal: 12, paddingVertical: 5,
    borderRadius: 999, borderWidth: 1, borderColor: 'rgba(79,182,255,0.4)', backgroundColor: 'rgba(7,12,24,0.45)', marginBottom: 10,
  },
  eyebrowDot: { width: 8, height: 8, borderRadius: 4, backgroundColor: C.green },
  eyebrowText: { color: C.sky, fontFamily: F.b, fontSize: 11, letterSpacing: 0.8, textTransform: 'uppercase' },
  heroTitle: { color: '#fff', fontFamily: F.x, fontSize: 40, lineHeight: 44 },
  heroText: { color: C.soft, fontFamily: F.r, fontSize: 16, lineHeight: 24, marginTop: 12 },

  chips: { flexDirection: 'row', gap: 10, marginTop: 18 },
  chipCard: { flex: 1, alignItems: 'center', paddingVertical: 12, paddingHorizontal: 6, borderRadius: 16 },
  chipIcon: { width: 36, height: 36, borderRadius: 11, alignItems: 'center', justifyContent: 'center', marginBottom: 6 },
  chipValue: { color: '#fff', fontFamily: F.x, fontSize: 14 },
  chipLabel: { color: C.muted, fontFamily: F.b, fontSize: 10, letterSpacing: 0.4, marginTop: 1 },

  season: { marginTop: 18, padding: 20, paddingBottom: 26, alignItems: 'center' },
  seasonTag: { backgroundColor: C.green, paddingHorizontal: 18, paddingVertical: 8, borderRadius: 12, marginBottom: 12 },
  seasonTagText: { color: '#06210f', fontFamily: F.x, fontSize: 17 },
  seasonTitle: { color: '#fff', fontFamily: F.x, fontSize: 20, textAlign: 'center' },
  seasonSub: { color: C.muted, fontFamily: F.s, fontSize: 13, textAlign: 'center', marginTop: 2 },
  seasonBar: { position: 'absolute', bottom: 0, alignSelf: 'center', width: 80, height: 6, borderTopLeftRadius: 6, borderTopRightRadius: 6, backgroundColor: C.green },
  statusPill: {
    flexDirection: 'row', alignItems: 'center', gap: 8, marginTop: 14, paddingHorizontal: 12, paddingVertical: 6,
    borderRadius: 999, backgroundColor: 'rgba(7,12,24,0.45)', borderWidth: 1, borderColor: 'rgba(255,255,255,0.1)',
  },
  statusDot: { width: 9, height: 9, borderRadius: 5 },
  statusText: { color: '#fff', fontFamily: F.s, fontSize: 13 },

  card: { flexDirection: 'row', alignItems: 'center', gap: 14, paddingVertical: 20, paddingLeft: 24, paddingRight: 16 },
  cardStripe: { position: 'absolute', left: 0, top: '28%', bottom: '28%', width: 6, borderTopRightRadius: 4, borderBottomRightRadius: 4 },
  cardIcon: { width: 52, height: 52, borderRadius: 16, alignItems: 'center', justifyContent: 'center' },
  cardTitle: { color: '#fff', fontFamily: F.d, fontSize: 23, letterSpacing: 0.3 },
  cardSub: { fontFamily: F.b, fontSize: 13 },

  pageTitle: { color: '#fff', fontFamily: F.x, fontSize: 34, textAlign: 'center', marginTop: 4 },
  pageIntro: { color: C.soft, fontFamily: F.r, fontSize: 15, lineHeight: 22, textAlign: 'center', marginTop: 6, maxWidth: 420 },
  h2: { color: '#fff', fontFamily: F.x, fontSize: 19, marginBottom: 4 },
  body: { color: C.soft, fontFamily: F.r, fontSize: 14, lineHeight: 21 },
  note: { color: C.muted, fontFamily: F.r, fontSize: 13, lineHeight: 19, marginTop: 14 },

  segment: { padding: 4, borderRadius: 16 },
  segmentPill: {
    position: 'absolute', top: 0, bottom: 0, left: 0, borderRadius: 12, backgroundColor: C.blue,
    shadowColor: C.blue, shadowOpacity: 0.7, shadowRadius: 14, shadowOffset: { width: 0, height: 6 }, elevation: 4,
  },
  segmentItem: { flex: 1, alignItems: 'center', paddingVertical: 11 },
  segmentText: { color: C.muted, fontFamily: F.b, fontSize: 14, textTransform: 'uppercase' },

  joinHead: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 14, gap: 8 },
  chip: { paddingHorizontal: 10, paddingVertical: 4, borderRadius: 999, backgroundColor: 'rgba(59,123,255,0.18)' },
  chipText: { color: C.sky, fontFamily: F.b, fontSize: 11 },
  field: {
    flexDirection: 'row', alignItems: 'center', gap: 10, padding: 12, paddingLeft: 16, borderRadius: 14,
    borderWidth: 1, borderColor: C.border, backgroundColor: 'rgba(7,12,24,0.5)',
  },
  fieldLabel: { color: C.muted, fontFamily: F.b, fontSize: 10.5, letterSpacing: 0.8 },
  fieldValue: { color: '#fff', fontFamily: F.b, fontSize: 18 },
  stepNum: { width: 28, height: 28, borderRadius: 9, backgroundColor: 'rgba(255,255,255,0.1)', alignItems: 'center', justifyContent: 'center' },
  stepNumText: { color: '#fff', fontFamily: F.x, fontSize: 13 },
  stepText: { flex: 1, color: C.soft, fontFamily: F.r, fontSize: 15, lineHeight: 22, paddingTop: 2 },

  pkg: { alignItems: 'center', paddingTop: 26, paddingHorizontal: 18, paddingBottom: 16 },
  pkgPopular: { backgroundColor: 'rgba(255,140,50,0.08)' },
  badge: {
    position: 'absolute', top: 14, right: 14, flexDirection: 'row', alignItems: 'center', gap: 4,
    paddingHorizontal: 9, paddingVertical: 4, borderRadius: 9, backgroundColor: '#ff6a24',
  },
  badgeText: { color: '#fff', fontFamily: F.x, fontSize: 10.5, letterSpacing: 0.5 },
  pkgMedia: { height: 96, alignItems: 'center', justifyContent: 'center', marginBottom: 10 },
  pkgName: { color: '#fff', fontFamily: F.d, fontSize: 25, letterSpacing: 0.3 },
  pkgTag: { fontFamily: F.x, fontSize: 12, letterSpacing: 0.6, marginTop: 2 },
  pkgPrice: { flexDirection: 'row', alignItems: 'baseline', gap: 6, marginTop: 6 },
  pkgPriceMain: { color: C.sky, fontFamily: F.x, fontSize: 20 },
  pkgPer: { color: C.muted, fontFamily: F.s, fontSize: 13 },
  perks: { gap: 8, marginTop: 14, padding: 14, borderRadius: 14, backgroundColor: 'rgba(7,12,24,0.42)', borderWidth: 1, borderColor: C.border },
  perkDot: { width: 8, height: 8, borderRadius: 2 },
  perkText: { color: C.soft, fontFamily: F.m, fontSize: 14 },
  pkgActions: { flexDirection: 'row', gap: 10, marginTop: 16, alignSelf: 'stretch' },
  infoBtn: { width: 46, height: 42, borderRadius: 12, borderWidth: 1, borderColor: EDGE, backgroundColor: GLASS, alignItems: 'center', justifyContent: 'center' },
  tab: { position: 'absolute', top: 0, alignSelf: 'center', width: 64, height: 5, borderBottomLeftRadius: 5, borderBottomRightRadius: 5 },

  rule: { flexDirection: 'row', gap: 12, padding: 14, borderRadius: 16, alignItems: 'flex-start' },
  ruleNum: { width: 30, height: 30, borderRadius: 9, backgroundColor: 'rgba(79,182,255,0.18)', alignItems: 'center', justifyContent: 'center' },
  ruleNumText: { color: C.sky, fontFamily: F.x, fontSize: 13 },
  ruleTitle: { color: '#fff', fontFamily: F.b, fontSize: 15 },
  ruleText: { color: C.soft, fontFamily: F.r, fontSize: 13.5, lineHeight: 20 },

  teamGrid: { flexDirection: 'row', flexWrap: 'wrap', gap: 12, marginTop: -6 },
  member: { width: '47.5%', alignItems: 'center', paddingVertical: 18, paddingHorizontal: 10 },
  avatar: { width: 72, height: 72, borderRadius: 14, marginBottom: 10 },
  memberName: { color: '#fff', fontFamily: F.x, fontSize: 15 },
  role: { paddingHorizontal: 10, paddingVertical: 3, borderRadius: 999, marginTop: 6 },
  roleText: { fontFamily: F.x, fontSize: 10.5 },
  memberText: { color: C.soft, fontFamily: F.r, fontSize: 12.5, textAlign: 'center', marginTop: 8, lineHeight: 18 },

  tabWrap: { position: 'absolute', left: 0, right: 0, bottom: 0, paddingHorizontal: 14, zIndex: 20, elevation: 20 },
  tabBar: { padding: 4, borderRadius: 28, backgroundColor: WEB ? 'rgba(10,17,34,0.74)' : 'rgba(14,22,42,0.96)' },
  tabBlob: {
    position: 'absolute', top: 0, bottom: 0, left: 0, borderRadius: 22, backgroundColor: 'rgba(59,123,255,0.9)',
    shadowColor: C.blue, shadowOpacity: 0.8, shadowRadius: 16, shadowOffset: { width: 0, height: 4 }, elevation: 6,
  },
  tabItem: { flex: 1, alignItems: 'center', paddingVertical: 9, gap: 2 },
  tabLabel: { color: C.muted, fontFamily: F.b, fontSize: 10 },

  toast: {
    position: 'absolute', alignSelf: 'center', flexDirection: 'row', alignItems: 'center', gap: 8,
    paddingHorizontal: 18, paddingVertical: 11, borderRadius: 14, backgroundColor: C.green,
  },
  toastText: { color: '#06210f', fontFamily: F.b, fontSize: 14 },
});
