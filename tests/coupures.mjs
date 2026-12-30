// Mode avion au milieu d'une séance, avec le site en ligne en face.
// Appareil visé : ESVP_APPAREIL (par défaut emulator-5580). Installer avant avec « adb -s <appareil> install » : l'APK de l'app et celui des tests (installDebug vise tous les appareils branchés).
import { spawn } from "node:child_process";
import { chromium } from "playwright";

const ADB = process.env.ADB ?? "adb";
const APPAREIL = process.env.ESVP_APPAREIL ?? "emulator-5580";
const SITE = "https://njko.github.io/esvp-live3/";
const T = 40_000;

function telephone(options, suivre = () => {}) {
  const args = ["-s", APPAREIL, "shell", "am", "instrument", "-w", "-r", "-e", "class", "fr.nicolaslinard.esvplive.CoupureTest"];
  for (const [k, v] of Object.entries(options)) args.push("-e", k, v);
  args.push("fr.nicolaslinard.esvplive.test/androidx.test.runner.AndroidJUnitRunner");
  const p = spawn(ADB, args);
  let sortie = "";
  p.stdout.on("data", (d) => {
    sortie += d;
    for (const l of String(d).split("\n")) if (l.includes("esvp=")) { console.log("   app :", l.split("esvp=")[1].trim()); Promise.resolve(suivre(l)).catch((e) => console.log(e.message)); }
  });
  return new Promise((ok, ko) => p.on("close", () => (/FINI/.test(sortie) && /OK \(1 test\)/.test(sortie) ? ok() : ko(new Error(sortie.slice(-2500))))));
}

// ESVP_NAVIGATEUR=chrome : le Chrome de la machine, si celui de Playwright n’est pas installé.
const navigateur = await chromium.launch({ channel: process.env.ESVP_NAVIGATEUR });
const contient = (page, zone, motif) => page.waitForFunction(([z, m]) => new RegExp(m).test(document.querySelector(z)?.textContent ?? ""), [zone, motif], { timeout: T });
const ouvrir = async () => (await navigateur.newContext({ locale: "fr-FR" })).newPage();
const code = () => Array.from({ length: 6 }, () => "ABCDEFGHJKMNPQRSTUVWXYZ23456789"[Math.floor(Math.random() * 31)]).join("");

const essais = {
  async "app animatrice coupée du réseau, le vote changé entre-temps arrive"() {
    const c = code();
    const page = await ouvrir();
    const app = telephone({ role: "animateur", code: c }, async (l) => {
      if (l.includes("COUPE")) { await page.waitForTimeout(3000); await page.click('[data-choix="SHOPPER"]'); }
    });
    app.catch(() => {});
    await page.goto(`${SITE}#/rejoindre/${c}`);
    await page.click('[data-choix="EXPLORER"]', { timeout: T });
    await app;
  },
  async "app participante coupée du réseau, le vote fait hors ligne part au retour"() {
    const page = await ouvrir();
    await page.goto(`${SITE}#/esvp`);
    await page.fill("#nom", "Atelier du site");
    await page.click("#btn-creer");
    const app = telephone({ role: "participant", code: (await page.textContent(".code")).trim() });
    await app;
    await contient(page, "#total", "^1 vote\\.");
    console.log("   site :", (await page.textContent("#total")).trim());
  },
};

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
