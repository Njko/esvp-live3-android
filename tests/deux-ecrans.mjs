// Écran branché (simulé par Android) et pli en pleine séance, sur un émulateur pliable, avec un vrai participant sur le site.
// Efface les données de l'app sur l'appareil visé. Options : voir telephone.mjs et bout-en-bout.mjs.
import assert from "node:assert/strict";
import { chromium } from "playwright";
import { adb, APP, attendre, capturer, langue, lancer, LIAISON_MS, pause, saisir, SITE, toucher, voir, capturerEcran, ecran } from "./telephone.mjs";

const branche = (oui) => adb("shell", oui ? "settings put global overlay_display_devices 1920x1080/320" : "settings delete global overlay_display_devices");
const plier = (etat) => adb("shell", `cmd device_state state ${etat}`);
const etats = Object.fromEntries([...adb("shell", "cmd device_state print-states").matchAll(/identifier=(\d+), name='(\w+)'/g)].map((m) => [m[2], m[1]]));
console.log("états du pliable :", etats);

const navigateur = await chromium.launch({ channel: process.env.ESVP_NAVIGATEUR });
const site = await (await navigateur.newContext({ locale: "fr-FR" })).newPage();
const contient = (motif) => site.waitForFunction((m) => new RegExp(m).test(document.querySelector("#etat-vote")?.textContent ?? ""), motif, { timeout: LIAISON_MS });
const dehors = () => [...adb("shell", "dumpsys SurfaceFlinger --display-id").matchAll(/Display (\d+)[^\n]*/g)].find((m) => /virtual|overlay|Overlay/i.test(m[0]))?.[1];
try {
  branche(false);
  adb("shell", `pm clear ${APP}`);
  langue("fr");
  lancer();
  await toucher(/^ESVP Live, |^ESVP Live$/, 60_000);
  await voir(/^CRÉER LA SESSION$/i);
  saisir("Deux ecrans");
  await toucher(/^CRÉER LA SESSION$/i);
  const code = (await voir(/^[A-HJ-NP-Z2-9]{6}$/)).texte;
  await site.goto(`${SITE}#/rejoindre/${code}`);
  await site.click('[data-choix="SHOPPER"]', { timeout: LIAISON_MS });
  await contient("pris en compte");
  assert(!ecran().some((e) => /face au groupe/i.test(e.texte)), "pas de bouton sans deuxième écran");
  console.log("✓ sans deuxième écran, aucun bouton");

  branche(true);
  await voir(/L’écran externe montre l’invitation/i);
  await pause(2000);
  capturer("ecrans-1-animateur");
  capturerEcran("ecrans-1-groupe", dehors());
  console.log("✓ écran branché : l'invitation s'y ouvre seule, sans résultat");
  await toucher(/^RÉVÉLER AU GROUPE$/i);
  await voir(/L’écran externe montre les résultats/i);
  await pause(1500);
  capturer("ecrans-2-animateur");
  capturerEcran("ecrans-2-groupe", dehors());
  assert(ecran().some((e) => /^Masquer au groupe$/i.test(e.texte)));
  console.log("✓ révélation au groupe");
  branche(false);
  await attendre("un seul écran", () => { const e = ecran(); return e.length && !e.some((x) => /écran externe/i.test(x.texte)); });
  console.log("✓ écran débranché : retour à un seul écran");
  branche(true);
  await voir(/L’écran externe montre l’invitation/i);
  console.log("✓ rebranché : l'invitation, pas les résultats d'avant");
  branche(false);

  if (etats.CLOSED) {
    let choix = 0;
    for (const etat of ["CLOSED", "OPENED", "HALF_OPENED", "OPENED"]) {
      plier(etats[etat]);
      await pause(2500);
      if (etat === "CLOSED") adb("shell", "input keyevent WAKEUP; wm dismiss-keyguard");
      await site.click(`[data-choix="${["EXPLORER", "PRISONER"][choix++ % 2]}"]`);
      await contient("pris en compte");
      await attendre("le code, toujours là", () => ecran().some((e) => e.texte === code || /^1 vote\b/i.test(e.texte)));
      capturer(`ecrans-3-${choix}-${etat}`);
      console.log(`✓ ${etat} pendant la séance : vote reçu, même session`);
    }
  }
} catch (e) {
  process.exitCode = 1;
  capturer("echec");
  console.error(e);
} finally {
  branche(false);
  adb("shell", "cmd device_state state reset");
  await navigateur.close();
}
