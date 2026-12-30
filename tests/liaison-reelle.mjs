// Liaison native face au site en ligne, sans les écrans : mêmes relais, même WebRTC qu'un atelier.
// Appareil visé : ESVP_APPAREIL (par défaut emulator-5580). Installer avant avec « adb -s <appareil> install » : l'APK de l'app et celui des tests (installDebug vise tous les appareils branchés).
import { spawn } from "node:child_process";
import { chromium } from "playwright";

const ADB = process.env.ADB ?? "adb";
const APPAREIL = process.env.ESVP_APPAREIL ?? "emulator-5580";
const SITE = "https://njko.github.io/esvp-live3/";
const T = 40_000;

function telephone(options) {
  const args = ["-s", APPAREIL, "shell", "am", "instrument", "-w", "-r", "-e", "class", "fr.nicolaslinard.esvplive.LiaisonReelleTest"];
  for (const [k, v] of Object.entries(options)) args.push("-e", k, v);
  args.push("fr.nicolaslinard.esvplive.test/androidx.test.runner.AndroidJUnitRunner");
  const p = spawn(ADB, args);
  let sortie = "";
  p.stdout.on("data", (d) => {
    sortie += d;
    for (const l of String(d).split("\n")) if (l.includes("esvp=")) console.log("   app :", l.split("esvp=")[1].trim());
  });
  return new Promise((ok, ko) => p.on("close", () => (/FINI/.test(sortie) && /OK \(1 test\)/.test(sortie) ? ok() : ko(new Error(sortie.slice(-2500))))));
}

// ESVP_NAVIGATEUR=chrome : le Chrome de la machine, si celui de Playwright n’est pas installé.
const navigateur = await chromium.launch({ channel: process.env.ESVP_NAVIGATEUR });
const contient = (page, zone, motif) => page.waitForFunction(([z, m]) => new RegExp(m).test(document.querySelector(z)?.textContent ?? ""), [zone, motif], { timeout: T });
const ouvrir = async () => (await navigateur.newContext({ locale: "fr-FR" })).newPage();
const code = () => Array.from({ length: 6 }, () => "ABCDEFGHJKMNPQRSTUVWXYZ23456789"[Math.floor(Math.random() * 31)]).join("");

const essais = {
  async "app animatrice, site participant, ESVP"() {
    const c = code();
    const app = telephone({ role: "animateur", code: c, outil: "esvp", attendu: "SHOPPER" });
    app.catch(() => {});
    const page = await ouvrir();
    await page.goto(`${SITE}#/rejoindre/${c}`);
    await page.click('[data-choix="EXPLORER"]', { timeout: T });
    await contient(page, "#etat-vote", "pris en compte");
    await page.click('[data-choix="SHOPPER"]');
    await app;
  },
  async "app animatrice, site participant, Mood Swing"() {
    const c = code();
    const app = telephone({ role: "animateur", code: c, outil: "humeur", attendu: "7" });
    app.catch(() => {});
    const page = await ouvrir();
    await page.goto(`${SITE}#/rejoindre/${c}`);
    await page.click('[data-choix="7"]', { timeout: T });
    await app;
  },
  async "site animateur, app participante, ESVP"() { await siteAnime("esvp", "EXPLORER,PRISONER"); },
  async "site animateur, app participante, Mood Swing"() { await siteAnime("mood-swing", "4,9"); },
};
async function siteAnime(route, votes) {
  const page = await ouvrir();
  await page.goto(`${SITE}#/${route}`);
  await page.fill("#nom", "Atelier du site");
  await page.click("#btn-creer");
  const c = (await page.textContent(".code")).trim();
  const app = telephone({ role: "participant", code: c, votes });
  app.catch(() => {});
  await contient(page, "#total", "^1 vote\\.");
  await app;
  console.log("   site :", (await page.textContent("#total")).trim());
}

for (const [nom, essai] of Object.entries(essais)) {
  const t = Date.now();
  try {
    await essai();
    console.log(`✓ ${nom} (${Date.now() - t} ms)`);
  } catch (e) {
    process.exitCode = 1;
    console.log(`✗ ${nom} (${Date.now() - t} ms)\n${e.message}`);
  }
}
await navigateur.close();
