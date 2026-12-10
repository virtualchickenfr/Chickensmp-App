import { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, Image, Linking, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { Ionicons } from '@expo/vector-icons';
import { C, DISCORD, EXTRAS, RANKS } from './content';
import DailyReward from './Daily';

export const API = 'https://store.chickensmp.net/api/app';
const LOGIN_API = 'https://store.chickensmp.net/api/login';
const TOKEN_KEY = 'csmp-token';

const F = { r: 'Poppins_400Regular', m: 'Poppins_500Medium', b: 'Poppins_700Bold', x: 'Poppins_800ExtraBold' };

function fmtHours(ticks) {
  const h = (ticks || 0) / 20 / 3600;
  return h >= 10 ? `${Math.round(h)} h` : `${h.toFixed(1)} h`;
}
const fmtNum = (n) => (n == null ? '–' : Math.round(n).toLocaleString('de-DE'));
const fmtDate = (ms, lang) => (ms ? new Date(ms).toLocaleDateString(lang === 'de' ? 'de-DE' : 'en-GB', { day: 'numeric', month: 'short', year: 'numeric' }) : '–');

function ago(ms, t) {
  if (!ms) return '–';
  const m = Math.round((Date.now() - ms) / 60000);
  if (m < 2) return t('justNow');
  if (m < 60) return `${m} min`;
  const h = Math.round(m / 60);
  if (h < 48) return `${h} h`;
  return `${Math.round(h / 24)} d`;
}

function badgesFor(s) {
  const h = (s.playtime || 0) / 72000;
  const km = (s.walkCm || 0) / 100000;
  const supporter = /^(plus|core|supreme|booster|media)$/i.test(s.rank || '');
  return [
    { id: 'first', icon: 'footsteps', color: C.green, cur: s.joins || 0, goal: 1 },
    { id: 'regular', icon: 'time', color: C.sky, cur: h, goal: 10 },
    { id: 'veteran', icon: 'shield', color: C.purple, cur: h, goal: 50 },
    { id: 'legend', icon: 'trophy', color: C.gold, cur: h, goal: 200 },
    { id: 'fighter', icon: 'flash', color: C.red, cur: s.playerKills || 0, goal: 10 },
    { id: 'hunter', icon: 'bug', color: C.green, cur: s.mobKills || 0, goal: 500 },
    { id: 'walker', icon: 'walk', color: C.gold, cur: km, goal: 100 },
    { id: 'jumper', icon: 'arrow-up-circle', color: C.sky, cur: s.jumps || 0, goal: 10000 },
    { id: 'survivor', icon: 'heart', color: C.pink, cur: s.deaths === 0 ? h : 0, goal: 5 },
    { id: 'supporter', icon: 'star', color: C.gold, cur: supporter ? 1 : 0, goal: 1 },
  ].map((b) => ({ ...b, done: b.cur >= b.goal, pct: Math.min(1, b.cur / b.goal) }));
}

function rankInfo(rank) {
  const r = String(rank || '').toLowerCase();
  return [...RANKS, ...EXTRAS].find((x) => x.name.toLowerCase() === r) || null;
}

export default function ProfileScreen({ ui }) {
  const { t, lang, toast, Glass, Btn, Segmented, PageHead, go, desk } = ui;
  const [token, setToken] = useState(null);
  const [ready, setReady] = useState(false);
  const [me, setMe] = useState(null);
  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [step, setStep] = useState('name'); // name -> code; 'app' = code from /app (staff)
  const [sentTo, setSentTo] = useState('');
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState('');
  const [board, setBoard] = useState(null);
  const [boardKey, setBoardKey] = useState('playtime');

  const loadMe = useCallback(async (tok) => {
    try {
      const r = await fetch(`${API}?action=me`, { headers: { Authorization: `Bearer ${tok}` } });
      if (r.status === 401) { await AsyncStorage.removeItem(TOKEN_KEY); setToken(null); setMe(null); return; }
      setMe(await r.json());
    } catch (e) { /* offline: keep old */ }
  }, []);

  useEffect(() => {
    AsyncStorage.getItem(TOKEN_KEY).then((tok) => {
      if (tok) { setToken(tok); loadMe(tok); }
      setReady(true);
    }).catch(() => setReady(true));
    fetch(`${API}?action=leaderboard`).then((r) => r.json()).then(setBoard).catch(() => {});
  }, [loadMe]);

  const sendCode = async () => {
    const n = name.trim();
    if (!/^\.?[A-Za-z0-9_]{2,16}$/.test(n)) { setErr(t('nameBad')); return; }
    setBusy(true); setErr('');
    try {
      const r = await fetch(`${LOGIN_API}?action=start`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ name: n }) });
      const d = await r.json().catch(() => ({}));
      if (!r.ok) {
        setErr(t({ staff: 'nameStaff', unknown: 'nameUnknown', wait: 'nameWait' }[d.error] || 'nameBad'));
        if (d.error === 'staff') setStep('app');
      } else { setSentTo(d.name || n); setStep('code'); setCode(''); }
    } catch (e) { setErr(t('noConnection')); }
    setBusy(false);
  };

  const login = async () => {
    const c = code.toUpperCase().replace(/[^A-Z0-9]/g, '');
    if (c.length < (step === 'app' ? 8 : 6)) { setErr(t(step === 'app' ? 'codeShort' : 'codeShort6')); return; }
    setBusy(true); setErr('');
    try {
      const r = await fetch(`${LOGIN_API}?action=code`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(step === 'app' ? { code: c } : { code: c, name: sentTo }) });
      const d = await r.json();
      if (!r.ok || !d.token) { setErr(t('codeInvalid')); setBusy(false); return; }
      await AsyncStorage.setItem(TOKEN_KEY, d.token);
      setToken(d.token); setCode('');
      await loadMe(d.token);
      toast(t('loggedIn'));
    } catch (e) {
      setErr(t('noConnection'));
    }
    setBusy(false);
  };

  const logout = async () => {
    const tok = token;
    await AsyncStorage.removeItem(TOKEN_KEY);
    setToken(null); setMe(null);
    toast(t('loggedOut'));
    fetch(`${API}?action=logout`, { method: 'POST', headers: { Authorization: `Bearer ${tok}` } }).catch(() => {});
  };

  if (!ready) return <ActivityIndicator color="#fff" style={{ marginTop: 40 }} />;

  const s = me && me.stats;
  const kd = s ? (s.deaths ? (s.playerKills / s.deaths).toFixed(2) : String(s.playerKills || 0)) : '–';
  const items = s ? [
    { icon: 'time', color: C.sky, value: fmtHours(s.playtime), label: t('stPlaytime') },
    { icon: 'flash', color: C.red, value: fmtNum(s.playerKills), label: t('stKills') },
    { icon: 'bug', color: C.green, value: fmtNum(s.mobKills), label: t('stMobKills') },
    { icon: 'skull', color: C.muted, value: fmtNum(s.deaths), label: t('stDeaths') },
    { icon: 'stats-chart', color: C.purple, value: kd, label: 'K/D' },
    { icon: 'walk', color: C.gold, value: `${fmtNum((s.walkCm || 0) / 100000)} km`, label: t('stDistance') },
    { icon: 'arrow-up-circle', color: C.sky, value: fmtNum(s.jumps), label: t('stJumps') },
    { icon: 'log-in', color: C.green, value: fmtNum(s.joins), label: t('stJoins') },
    ...(s.balance != null ? [{ icon: 'cash', color: C.gold, value: fmtNum(s.balance), label: t('stBalance') }] : []),
  ] : [];

  const list = board && board[boardKey] ? board[boardKey] : [];
  const fmtBoard = (v) => (boardKey === 'playtime' ? fmtHours(v) : fmtNum(v));

  return (
    <View style={desk ? st.dWrap : null}>
     <View style={desk ? st.dLeft : null}>
      {!token ? (
        <>
          <PageHead title={t('profileTitle')} intro={t('profileIntro')} />
          <Glass style={{ padding: 20 }}>
            <View style={{ gap: 12 }}>
              {(step === 'app' ? [t('l1'), t('l2'), t('l3')] : [t('n1'), t('n2'), t('n3')]).map((x, i) => (
                <View key={i} style={{ flexDirection: 'row', gap: 12, alignItems: 'center' }}>
                  <View style={st.num}><Text style={st.numText}>{i + 1}</Text></View>
                  <Text style={st.step}>{x}</Text>
                </View>
              ))}
            </View>
            {step === 'name' ? (
              <TextInput
                value={name}
                onChangeText={(v) => { setName(v); setErr(''); }}
                placeholder={t('namePh')}
                placeholderTextColor="rgba(255,255,255,0.3)"
                autoCapitalize="none"
                autoCorrect={false}
                maxLength={17}
                style={[st.input, { fontSize: 18, letterSpacing: 0, fontFamily: F.b }, err ? { borderColor: C.red } : null]}
                onSubmitEditing={sendCode}
                returnKeyType="send"
              />
            ) : (
            <>
            {step === 'code' ? <Text style={st.hint}>{t('codeSentTo').replace('{name}', sentTo)}</Text> : null}
            <TextInput
              value={code}
              onChangeText={(v) => { setCode(v.toUpperCase()); setErr(''); }}
              placeholder={step === 'app' ? 'XXXX-XXXX' : 'XXXXXX'}
              placeholderTextColor="rgba(255,255,255,0.3)"
              autoCapitalize="characters"
              autoCorrect={false}
              maxLength={9}
              style={[st.input, err ? { borderColor: C.red } : null]}
              onSubmitEditing={login}
              returnKeyType="go"
            />
            </>
            )}
            {err ? <Text style={st.err}>{err}</Text> : null}
            {step === 'name'
              ? <Btn icon={busy ? null : 'paper-plane'} label={busy ? '…' : t('sendCode')} onPress={sendCode} />
              : <Btn icon={busy ? null : 'log-in'} label={busy ? '…' : t('login')} onPress={login} />}
            <Text style={st.hint}>{t('loginHint')}</Text>
            <Pressable onPress={() => { setErr(''); setCode(''); setStep(step === 'name' ? 'app' : 'name'); }}>
              <Text style={{ color: C.sky, fontFamily: F.b, fontSize: 13, marginTop: 10 }}>{step === 'name' ? t('useAppCode') : t('useName')}</Text>
            </Pressable>
          </Glass>
        </>
      ) : (
        <>
          <Glass style={{ padding: 20, alignItems: 'center' }}>
            <Image source={{ uri: `https://mc-heads.net/body/${me ? me.uuid : 'MHF_Steve'}/140` }} style={st.body} resizeMode="contain" />
            <Text style={st.name}>{me ? me.name : '…'}</Text>
            <View style={{ flexDirection: 'row', gap: 8, marginTop: 8, flexWrap: 'wrap', justifyContent: 'center' }}>
              {s && s.rank ? <View style={[st.pill, { backgroundColor: 'rgba(245,184,46,0.18)' }]}><Text style={[st.pillText, { color: C.gold }]}>{s.rank.toUpperCase()}</Text></View> : null}
              {s && s.bedrock ? <View style={[st.pill, { backgroundColor: 'rgba(61,220,132,0.15)' }]}><Text style={[st.pillText, { color: C.green }]}>BEDROCK</Text></View> : null}
              <View style={[st.pill, { backgroundColor: s && s.online ? 'rgba(61,220,132,0.15)' : 'rgba(255,255,255,0.08)' }]}>
                <Text style={[st.pillText, { color: s && s.online ? C.green : C.muted }]}>
                  {s && s.online ? t('onlineNowCap') : `${t('lastSeen')} ${ago(s && s.lastSeen, t)}`}
                </Text>
              </View>
            </View>
            {s ? <Text style={st.since}>{t('memberSince')} {fmtDate(s.firstPlayed, lang)}</Text> : null}
          </Glass>

          <DailyReward ui={ui} go={go} compact />

          {s ? (() => {
            const info = rankInfo(s.rank);
            const color = info ? info.color : C.muted;
            const others = (s.groups || []).filter((g) => g.toLowerCase() !== String(s.rank || '').toLowerCase() && g.toLowerCase() !== 'default');
            return (
              <Glass style={{ padding: 18, marginTop: 14 }} accent={info ? color + '99' : null}>
                <View style={{ flexDirection: 'row', alignItems: 'center', gap: 14 }}>
                  <View style={[st.rankIcon, { backgroundColor: color + '2a' }]}><Ionicons name={info ? 'diamond' : 'person'} size={26} color={color} /></View>
                  <View style={{ flex: 1 }}>
                    <Text style={st.label}>{t('yourRank')}</Text>
                    <Text style={[st.rankName, { color: info ? color : '#fff' }]}>{info ? info.tag : (s.rank && s.rank.toLowerCase() !== 'default' ? s.rank.toUpperCase() : t('rankPlayer').toUpperCase())}</Text>
                    {s.prefix ? <Text style={st.prefix}>{t('prefix')}: {s.prefix}</Text> : null}
                  </View>
                </View>
                {others.length ? (
                  <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 6, marginTop: 12 }}>
                    {others.map((g) => <View key={g} style={[st.pill, { backgroundColor: 'rgba(255,255,255,0.08)' }]}><Text style={[st.pillText, { color: C.soft }]}>{g.toUpperCase()}</Text></View>)}
                  </View>
                ) : null}
                {info ? (
                  <View style={st.perkBox}>
                    <Text style={st.label}>{t('perks')}</Text>
                    {info.perks.map((p) => (
                      <View key={p} style={{ flexDirection: 'row', gap: 10, alignItems: 'center', marginTop: 4 }}>
                        <Ionicons name="checkmark-circle" size={16} color={color} />
                        <Text style={st.perk}>{t(p)}</Text>
                      </View>
                    ))}
                  </View>
                ) : (
                  <View style={{ marginTop: 14 }}>
                    <Text style={[st.hint, { marginTop: 0, marginBottom: 12 }]}>{t('rankUpsell')}</Text>
                    <Btn small icon="cart" label={t('seeRanks')} onPress={() => go && go('store')} />
                  </View>
                )}
              </Glass>
            );
          })() : null}
        </>
      )}
      {desk ? (
        <>
      {token ? (
        <View style={{ marginTop: 18, gap: 10 }}>
          <Btn icon="chatbubble-ellipses" label={t('tkMyTickets')} onPress={() => go && go('tickets')} />
          <Btn kind="ghost" icon="log-out-outline" label={t('logout')} onPress={logout} />
        </View>
      ) : (
        <Pressable onPress={() => Linking.openURL(DISCORD)} style={{ marginTop: 16, alignItems: 'center' }}>
          <Text style={{ color: C.sky, fontFamily: F.b, fontSize: 13 }}>{t('loginHelp')}</Text>
        </Pressable>
      )}
        </>
      ) : null}
     </View>
     <View style={desk ? st.dRight : null}>
      {token ? (
        <>
          {s ? (
            <>
              <Text style={st.section}>{t('badges')}</Text>
              <View style={st.grid}>
                {badgesFor(s).map((b) => (
                  <Glass key={b.id} style={[st.stat, !b.done && { opacity: 0.55 }]}>
                    <View style={[st.statIcon, { backgroundColor: b.done ? b.color + '30' : 'rgba(255,255,255,0.06)' }]}>
                      <Ionicons name={b.done ? b.icon : 'lock-closed'} size={18} color={b.done ? b.color : C.muted} />
                    </View>
                    <Text style={st.badgeName} numberOfLines={1} adjustsFontSizeToFit>{t('bd_' + b.id)}</Text>
                    <View style={st.bar}><View style={[st.barFill, { width: `${Math.round(b.pct * 100)}%`, backgroundColor: b.color }]} /></View>
                  </Glass>
                ))}
              </View>
              <Text style={st.section}>{t('statsTitle')}</Text>
            </>
          ) : null}

          {s ? (
            <View style={[st.grid, { marginTop: 0 }]}>
              {items.map((it) => (
                <Glass key={it.label} style={st.stat}>
                  <View style={[st.statIcon, { backgroundColor: it.color + '26' }]}><Ionicons name={it.icon} size={18} color={it.color} /></View>
                  <Text style={st.statValue} numberOfLines={1} adjustsFontSizeToFit>{it.value}</Text>
                  <Text style={st.statLabel} numberOfLines={1}>{it.label}</Text>
                </Glass>
              ))}
            </View>
          ) : (
            <Glass style={{ padding: 18, marginTop: 14 }}><Text style={st.hint}>{t('noStatsYet')}</Text></Glass>
          )}
        </>
      ) : null}
      <Text style={st.section}>{t('leaderboard')}</Text>
      <Segmented
        items={[{ id: 'playtime', label: t('stPlaytime') }, { id: 'playerKills', label: t('stKills') }, { id: 'mobKills', label: t('stMobs') }]}
        value={boardKey}
        onChange={setBoardKey}
      />
      <Glass style={{ marginTop: 12, paddingVertical: 6 }}>
        {!board ? <ActivityIndicator color="#fff" style={{ margin: 18 }} /> : list.length === 0 ? (
          <Text style={[st.hint, { margin: 16 }]}>{t('boardEmpty')}</Text>
        ) : list.map((p, i) => (
          <View key={p.uuid} style={[st.row, me && me.uuid === p.uuid && { backgroundColor: 'rgba(0,164,252,0.16)' }]}>
            <Text style={[st.rank, i < 3 && { color: [C.gold, '#d0d0d0', '#cd7f32'][i] }]}>{i + 1}</Text>
            <Image source={{ uri: `https://mc-heads.net/avatar/${p.uuid}/40` }} style={st.head} />
            <Text style={st.rowName} numberOfLines={1}>{p.name}</Text>
            <Text style={st.rowValue}>{fmtBoard(p.value)}</Text>
          </View>
        ))}
      </Glass>
      {!desk ? (
        <>
      {token ? (
        <View style={{ marginTop: 18, gap: 10 }}>
          <Btn icon="chatbubble-ellipses" label={t('tkMyTickets')} onPress={() => go && go('tickets')} />
          <Btn kind="ghost" icon="log-out-outline" label={t('logout')} onPress={logout} />
        </View>
      ) : (
        <Pressable onPress={() => Linking.openURL(DISCORD)} style={{ marginTop: 16, alignItems: 'center' }}>
          <Text style={{ color: C.sky, fontFamily: F.b, fontSize: 13 }}>{t('loginHelp')}</Text>
        </Pressable>
      )}
        </>
      ) : null}
     </View>
    </View>
  );
}

const st = StyleSheet.create({
  dWrap: { flexDirection: 'row', gap: 24, alignItems: 'flex-start' },
  dLeft: { flex: 1 },
  dRight: { flex: 1.25 },
  num: { width: 28, height: 28, borderRadius: 9, backgroundColor: 'rgba(255,255,255,0.1)', alignItems: 'center', justifyContent: 'center' },
  numText: { color: '#fff', fontFamily: F.x, fontSize: 13 },
  step: { flex: 1, color: C.soft, fontFamily: F.r, fontSize: 15 },
  input: {
    marginTop: 18, marginBottom: 10, height: 60, borderRadius: 16, borderWidth: 1, borderColor: 'rgba(255,255,255,0.16)',
    backgroundColor: 'rgba(17,20,25,0.6)', color: '#fff', fontFamily: F.x, fontSize: 26, letterSpacing: 4, textAlign: 'center',
  },
  err: { color: C.red, fontFamily: F.b, fontSize: 13, textAlign: 'center', marginBottom: 10 },
  hint: { color: C.muted, fontFamily: F.r, fontSize: 13, textAlign: 'center', marginTop: 12, lineHeight: 19 },
  body: { width: 120, height: 190, marginBottom: 8 },
  name: { color: '#fff', fontFamily: F.x, fontSize: 24 },
  pill: { paddingHorizontal: 10, paddingVertical: 4, borderRadius: 999 },
  pillText: { fontFamily: F.x, fontSize: 11, letterSpacing: 0.4 },
  since: { color: C.muted, fontFamily: F.m, fontSize: 12.5, marginTop: 10 },
  grid: { flexDirection: 'row', flexWrap: 'wrap', gap: 10, marginTop: 14 },
  stat: { width: '31.4%', alignItems: 'center', paddingVertical: 14, paddingHorizontal: 6, borderRadius: 16 },
  statIcon: { width: 34, height: 34, borderRadius: 10, alignItems: 'center', justifyContent: 'center', marginBottom: 6 },
  statValue: { color: '#fff', fontFamily: F.x, fontSize: 16 },
  statLabel: { color: C.muted, fontFamily: F.b, fontSize: 9.5, letterSpacing: 0.3, marginTop: 1 },
  section: { color: '#fff', fontFamily: F.x, fontSize: 22, textAlign: 'center', marginTop: 26, marginBottom: 12 },
  rankIcon: { width: 54, height: 54, borderRadius: 16, alignItems: 'center', justifyContent: 'center' },
  label: { color: C.muted, fontFamily: F.b, fontSize: 10.5, letterSpacing: 0 },
  rankName: { fontFamily: F.x, fontSize: 24, marginTop: -2 },
  prefix: { color: C.soft, fontFamily: F.m, fontSize: 12.5 },
  perkBox: { marginTop: 14, padding: 14, borderRadius: 14, backgroundColor: 'rgba(17,20,25,0.45)', borderWidth: 1, borderColor: 'rgba(255,255,255,0.08)' },
  perk: { color: C.soft, fontFamily: F.m, fontSize: 14 },
  badgeName: { color: '#fff', fontFamily: F.b, fontSize: 12 },
  bar: { alignSelf: 'stretch', height: 5, borderRadius: 3, backgroundColor: 'rgba(255,255,255,0.08)', marginTop: 8, marginHorizontal: 6, overflow: 'hidden' },
  barFill: { height: '100%', borderRadius: 3 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 9, paddingHorizontal: 14, borderRadius: 12, marginHorizontal: 6 },
  rank: { width: 22, color: C.muted, fontFamily: F.x, fontSize: 15, textAlign: 'center' },
  head: { width: 30, height: 30, borderRadius: 7, backgroundColor: 'rgba(255,255,255,0.06)' },
  rowName: { flex: 1, color: '#fff', fontFamily: F.b, fontSize: 15 },
  rowValue: { color: C.sky, fontFamily: F.x, fontSize: 14 },
});
