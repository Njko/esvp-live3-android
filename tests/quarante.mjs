// Un groupe complet : l'app anime, 41 participants du site se présentent. Les 40 premiers votent, le dernier est refusé.
// Chaque participant est une vraie instance du site (iframe avec sa propre mémoire), donc une vraie liaison WebRTC.
// Efface les données de l'app sur l'appareil visé. Charge les relais publics : à lancer rarement.
import { chromium } from "playwright";
import { adb, APP, capturer, ecran, langue, lancer, pause, saisir, SITE, toucher, voir } from "./telephone.mjs";

// Chrome masque son adresse locale par un nom que l'émulateur ne sait pas lire : les liaisons passeraient toutes par la
// box et Internet. Adresse visible, elles sont directes, comme dans une salle où tout le monde est sur le même Wi-Fi.
const navigateur = await chromium.launch({ channel: process.env.ESVP_NAVIGATEUR, args: ["--disable-features=WebRtcHideLocalIpsWithMdns"] });
const page = await (await navigateur.newContext({ locale: "fr-FR", bypassCSP: true, serviceWorkers: "block" })).newPage();
await page.addInitScript(() => {
  const m = new Map();
  const faux = { getItem: (k) => m.get(k) ?? null, setItem: (k, v) => m.set(k, String(v)), removeItem: (k) => m.delete(k), key: (i) => [...m.keys()][i] ?? null, get length() { return m.size; }, clear: () => m.clear() };
  Object.defineProperty(window, "localStorage", { value: faux });
});
const etat = () => {
  const vues = page.frames().slice(1);
  return Promise.all(vues.map((f) => f.evaluate(() => (document.querySelector("#etat-vote") ?? document.querySelector("h1"))?.textContent ?? "").catch(() => "")));
};
try {
  adb("shell", `pm clear ${APP}`);
  langue("fr");
  lancer();
  await toucher(/^ESVP Live, |^ESVP Live$/, 60_000);
  await voir(/^CRÉER LA SESSION$/i);
  saisir("Grand groupe");
  await toucher(/^CRÉER LA SESSION$/i);
  const code = (await voir(/^[A-HJ-NP-Z2-9]{6}$/)).texte;
  await page.goto(SITE);
  const t = Date.now();
  await page.evaluate(() => document.body.replaceChildren());
  for (let i = 0; i < 41; i++) {
    await page.evaluate((src) => { const f = document.createElement("iframe"); f.src = src; document.body.append(f); }, `${SITE}?p=${i}#/rejoindre/${code}`);
    await pause(400);
  }
  const profils = ["EXPLORER", "SHOPPER", "VACATIONER", "PRISONER"];
  const faits = new Set();
  const fin = Date.now() + 240_000;
  let dernier = "";
  for (;;) {
    for (const [i, f] of page.frames().slice(1).entries()) {
      if (faits.has(i)) continue;
      if (await f.evaluate((p) => { const b = document.querySelector(`[data-choix="${p}"]`); b?.click(); return Boolean(b); }, profils[i % 4]).catch(() => false)) faits.add(i);
    }
    const e = await etat();
    const pris = e.filter((x) => /pris en compte/.test(x)).length, pleins = e.filter((x) => /complète/.test(x)).length;
    const ligne = `${pris} votes pris en compte, ${pleins} refusé(s)`;
    if (ligne !== dernier) console.log(`${Date.now() - t} ms : ${(dernier = ligne)}`);
    if (pris === 40 && pleins === 1) break;
    if (Date.now() > fin) throw new Error(`Seulement ${ligne} ; ${[...new Set(e)].join(" | ")}`);
    await pause(500);
  }
  await voir(/^40 votes\b/i);
  await voir(/complète/i);
  capturer("quarante-1");
  await toucher(/^MONTRER LES RÉSULTATS$|^RÉSULTATS$/i);
  await pause(1500);
  const montrer = ecran().find((e) => /^MONTRER LES RÉSULTATS$/i.test(e.texte));
  if (montrer) await toucher(/^MONTRER LES RÉSULTATS$/i);
  await pause(1500);
  capturer("quarante-2");
  console.log("✓ 40 votes comptés, le 41e participant refusé");
} catch (e) {
  process.exitCode = 1;
  capturer("echec");
  console.error(e);
} finally {
  await navigateur.close();
}
