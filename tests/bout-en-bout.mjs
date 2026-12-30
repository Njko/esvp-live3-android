// Essai réel entre l'app, sur un émulateur ou un téléphone branché (adb), et le site en ligne ouvert dans
// Chromium : mêmes relais, même liaison WebRTC qu'un atelier. Captures d'écran dans captures/.
//   1. L'app anime ESVP Live, le site vote.   2. Le site anime Mood Swing, l'app vote.
//   3. Export CSV, bouton retour et site embarqué.

import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { mkdirSync, writeFileSync } from "node:fs";
import { _android, chromium } from "playwright";

const SITE = "https://njko.github.io/esvp-live3/";
const APP = "fr.nicolaslinard.esvplive";
const LIAISON_MS = 90_000;

const adb = (...args) => execFileSync("adb", args, { encoding: "utf8", maxBuffer: 64 * 1024 * 1024 });
const pause = (ms) => new Promise((ok) => setTimeout(ok, ms));
mkdirSync("captures", { recursive: true });
const capturer = (nom) => writeFileSync(`captures/${nom}.png`, execFileSync("adb", ["exec-out", "screencap", "-p"], { maxBuffer: 64 * 1024 * 1024 }));

async function attendre(quoi, essai, delai = 20_000) {
  const fin = Date.now() + delai;
  for (;;) {
    const resultat = await essai();
    if (resultat) return resultat;
    if (Date.now() > fin) throw new Error(`Délai dépassé : ${quoi}`);
    await pause(500);
  }
}

/** Touche un élément de l'écran Android (hors page web) d'après son texte. */
async function toucherAndroid(motif) {
  const [x, y] = await attendre(`« ${motif} » à l'écran`, () => {
    adb("shell", "uiautomator", "dump", "/sdcard/ecran.xml");
    const noeud = adb("shell", "cat", "/sdcard/ecran.xml").split("<node").find((n) => motif.test(n.match(/ text="([^"]*)"/)?.[1] ?? ""));
    const b = noeud?.match(/bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/)?.slice(1).map(Number);
    return b && [(b[0] + b[2]) / 2, (b[1] + b[3]) / 2];
  });
  adb("shell", "input", "tap", String(Math.round(x)), String(Math.round(y)));
}

const ouvrirDansApp = (lien) => adb("shell", `am start -W -a android.intent.action.VIEW -d '${lien}' -n ${APP}/.MainActivity`);
const contient = (page, zone, motif) => page.waitForFunction(([z, m]) => new RegExp(m).test(document.querySelector(z)?.textContent ?? ""), [zone, motif], { timeout: LIAISON_MS });

const navigateur = await chromium.launch({
  // Sur la même machine que l'émulateur, l'adresse locale doit être lisible pour une liaison directe.
  args: ["--disable-features=WebRtcHideLocalIpsWithMdns"],
});
const onglet = await (await navigateur.newContext({ locale: "fr-FR" })).newPage();
let etape = "démarrage";
try {
  adb("shell", "pm", "clear", APP);
  adb("shell", "am", "start", "-W", "-n", `${APP}/.MainActivity`);
  const [appareil] = await _android.devices();
  const app = await (await appareil.webView({ pkg: APP })).page();
  await app.waitForSelector("#scanner");
  if ((await app.getAttribute("html", "lang")) !== "fr") await app.click('[data-langue="fr"]');
  await pause(1500);
  capturer("1-accueil");

  etape = "le site embarqué est servi par l'app, sans service worker";
  assert.equal(await app.evaluate(() => fetch("sw.js").then((r) => r.status)), 404);
  assert.equal(await app.evaluate(() => navigator.serviceWorker.getRegistrations().then((r) => r.length)), 0);

  etape = "lecteur de QR code";
  adb("shell", "pm", "grant", APP, "android.permission.CAMERA");
  await app.click("#scanner");
  await attendre("le lecteur", () => /CaptureActivity/.test(adb("shell", "dumpsys activity activities | grep -i resumed")));
  await pause(2500);
  capturer("lecteur");
  adb("shell", "input", "keyevent", "BACK");
  await attendre("le retour à l'app", () => /MainActivity/.test(adb("shell", "dumpsys activity activities | grep -i resumed")));

  etape = "l'app anime, le site vote";
  await app.evaluate(() => (location.hash = "#/esvp"));
  await app.fill("#nom", "Rétrospective d’équipe");
  await app.click("#btn-creer");
  await app.waitForSelector("#partager");
  const code = (await app.textContent(".code")).trim();
  await onglet.goto(`${SITE}#/rejoindre/${code}`);
  await onglet.click('[data-choix="EXPLORER"]', { timeout: LIAISON_MS });
  await contient(onglet, "#etat-vote", "pris en compte");
  await contient(app, "#total", "^1 vote\\.");
  console.log("✓ vote du site reçu par l'app");
  await onglet.click('[data-choix="SHOPPER"]');
  await onglet.waitForSelector('[data-choix="SHOPPER"][aria-pressed="true"]');
  await contient(onglet, "#etat-vote", "pris en compte");
  capturer("2-animateur");
  await app.evaluate(() => document.querySelector(".resultats").scrollIntoView());
  await pause(500);
  capturer("3-resultats");

  etape = "l'écran reste allumé pendant l'animation";
  assert.match(adb("shell", "dumpsys", "window", "windows"), /KEEP_SCREEN_ON/);

  etape = "export CSV";
  await app.click("#exporter");
  await toucherAndroid(/^(save|enregistrer)$/i);
  const csv = await attendre("le fichier CSV", () => {
    try {
      return adb("shell", "cat /sdcard/Download/esvp_*.csv 2>/dev/null");
    } catch {
      return null;
    }
  });
  assert.match(csv, /^\ufeffSession,Date/);
  assert.match(csv, /Acheteur,1/);
  console.log("✓ export CSV enregistré");

  etape = "retour pendant l'animation";
  await pause(1500);
  adb("shell", "input", "keyevent", "BACK");
  await toucherAndroid(/^(rester|stay)$/i);
  assert.match(app.url(), /#\/animer\//);
  adb("shell", "input", "keyevent", "BACK");
  await toucherAndroid(/^(quitter|leave)$/i);
  await app.waitForFunction(() => !location.hash.startsWith("#/animer/"));
  console.log("✓ retour confirmé avant de quitter l'animation");

  etape = "le site anime, l'app vote";
  await onglet.goto(`${SITE}#/mood-swing`);
  await onglet.fill("#nom", "Atelier produit");
  await onglet.click("#btn-creer");
  const code2 = (await onglet.textContent(".code")).trim();
  ouvrirDansApp(`${SITE}#/rejoindre/${code2}`);
  await app.click('[data-choix="8"]', { timeout: LIAISON_MS });
  await contient(app, "#etat-vote", "pris en compte");
  await contient(onglet, "#total", "^1 vote\\.");
  await pause(1000);
  capturer("4-participant");
  console.log("✓ vote de l'app reçu par le site");
} catch (e) {
  capturer("echec");
  await onglet.screenshot({ path: "captures/echec-site.png" });
  console.error(`✗ ${etape}`);
  console.error(e);
  process.exitCode = 1;
} finally {
  await navigateur.close();
  process.exit();
}
