// Pilotage de l'app comme le ferait une personne : lire l'écran, toucher, saisir, tourner. Utilisé par les essais réels.
// ADB : chemin d'adb. ESVP_APPAREIL : appareil visé (par défaut le seul branché).
import { execFileSync } from "node:child_process";
import { mkdirSync, writeFileSync } from "node:fs";

export const SITE = "https://njko.github.io/esvp-live3/";
export const APP = "fr.nicolaslinard.esvplive";
export const LIAISON_MS = 60_000;
export const pause = (ms) => new Promise((ok) => setTimeout(ok, ms));

const cible = process.env.ESVP_APPAREIL ? ["-s", process.env.ESVP_APPAREIL] : [];
const executer = (args, options) => execFileSync(process.env.ADB ?? "adb", [...cible, ...args], { maxBuffer: 64 * 1024 * 1024, stdio: ["ignore", "pipe", "ignore"], ...options });
export const adb = (...args) => executer(args, { encoding: "utf8" });

export async function attendre(quoi, essai, delai = 20_000) {
  const fin = Date.now() + delai;
  for (;;) {
    const resultat = await essai();
    if (resultat) return resultat;
    if (Date.now() > fin) throw new Error(`Délai dépassé : ${quoi}`);
    await pause(300);
  }
}

const net = (s) => s.replace(/&#10;/g, "\n").replace(/&apos;/g, "'").replace(/&quot;/g, '"').replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&amp;/g, "&");

/** Éléments à l'écran : { texte, coche, x, y, l, h }. Vide si Android n'a pas pu lire l'écran cette fois. */
export function ecran() {
  try {
    adb("shell", "uiautomator dump /sdcard/ecran.xml");
    return adb("shell", "cat /sdcard/ecran.xml").split("<node").slice(1).map((n) => {
      const a = (nom) => net(n.match(new RegExp(` ${nom}="([^"]*)"`))?.[1] ?? "");
      const [x1, y1, x2, y2] = n.match(/bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"/).slice(1).map(Number);
      return { texte: a("text") || a("content-desc"), coche: a("checked") === "true" || a("selected") === "true", action: a("clickable") === "true", x: (x1 + x2) >> 1, y: (y1 + y2) >> 1, l: x2 - x1, h: y2 - y1 };
    });
  } catch {
    return [];
  }
}

export const voir = (motif, delai) => attendre(`${motif} à l'écran`, () => ecran().find((e) => motif.test(e.texte)), delai);
export async function toucher(motif, delai) {
  const e = await voir(motif, delai);
  adb("shell", `input tap ${e.x} ${e.y}`);
}
export const saisir = (texte) => adb("shell", `input text '${texte.replace(/ /g, "%s")}'`);
export const retour = () => adb("shell", "input keyevent BACK");
export const lancer = () => adb("shell", `am start -W -n ${APP}/.MainActivity`);
export const ouvrirLien = (lien) => adb("shell", `am start -W -a android.intent.action.VIEW -d '${lien}' -n ${APP}/.MainActivity`);
export const langue = (l) => adb("shell", `cmd locale set-app-locales ${APP} --locales ${l}`);

mkdirSync("captures", { recursive: true });
/** Un appareil pliable a plusieurs écrans : sans numéro, screencap glisse un avertissement dans l'image. */
export function capturerEcran(nom, id) {
  adb("shell", `screencap -p ${id ? `-d ${id}` : ""} /sdcard/capture.png`);
  writeFileSync(`captures/${nom}.png`, executer(["exec-out", "cat /sdcard/capture.png"]));
}
export function capturer(nom) {
  // L'écran allumé d'un pliable change avec le pli : c'est celui de l'affichage 0.
  const actif = adb("shell", "dumpsys display").match(/mCurrentLayerStack=0[\s\S]*?mPhysicalDisplayId=(\d+)|mPhysicalDisplayId=(\d+)[\s\S]{0,4000}?mCurrentLayerStack=0/);
  capturerEcran(nom, actif?.[1] ?? actif?.[2] ?? adb("shell", "dumpsys SurfaceFlinger --display-id").match(/Display (\d+)/)?.[1]);
}
