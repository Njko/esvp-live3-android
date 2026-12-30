// Parcours réel : l'app, sur un émulateur, face au site en ligne ouvert dans Chromium. Mêmes relais, même WebRTC
// qu'un atelier. Pour chaque outil, l'app anime puis participe. Captures dans captures/.
// ESVP_NAVIGATEUR=chrome : le Chrome de la machine, si celui de Playwright n’est pas installé.
// ATTENTION : efface les données de l'app sur l'appareil visé.
import assert from "node:assert/strict";
import { chromium } from "playwright";
import { adb, APP, attendre, capturer, ecran, langue, lancer, LIAISON_MS, ouvrirLien, pause, retour, saisir, SITE, toucher, voir } from "./telephone.mjs";

const navigateur = await chromium.launch({ channel: process.env.ESVP_NAVIGATEUR });
const onglet = async () => (await navigateur.newContext({ locale: "fr-FR" })).newPage();
const contient = (page, zone, motif) => page.waitForFunction(([z, m]) => new RegExp(m).test(document.querySelector(z)?.textContent ?? ""), [zone, motif], { timeout: LIAISON_MS });
const tourner = (n) => adb("shell", `settings put system accelerometer_rotation 0; settings put system user_rotation ${n}`);

const OUTILS = {
  esvp: { nom: "ESVP Live", route: "esvp", un: "EXPLORER", deux: "SHOPPER", lu: /Acheteur.*\b1\b/, csv: /Acheteur,1/, a: /^Explorateur/, b: /^Prisonnier/ },
  humeur: { nom: "Mood Swing", route: "mood-swing", un: "4", deux: "8", lu: /\b8\b.*\b1\b/, csv: /8,1/, a: /^3$|^Note 3/, b: /^9$|^Note 9/ },
};

let etape = "";
const faire = async (nom, action) => {
  etape = nom;
  const t = Date.now();
  await action();
  console.log(`✓ ${nom} (${Date.now() - t} ms)`);
};

/** Sur un téléphone, les résultats ont leur onglet ; plus grand, ils sont à côté de l'invitation. */
async function resultats() {
  const onglet = ecran().find((e) => /^RÉSULTATS$/i.test(e.texte));
  if (onglet) await toucher(/^RÉSULTATS$/i);
  await toucher(/^MONTRER LES RÉSULTATS$/i);
}

async function appAnime(cle) {
  const o = OUTILS[cle];
  const site = await onglet();
  let code;
  await faire(`${o.nom} : création dans l'app`, async () => {
    await toucher(new RegExp(`^${o.nom}`));
    await voir(/^CRÉER LA SESSION$/i);
    if (cle === "esvp") {
      await toucher(/^CRÉER LA SESSION$/i);
      await voir(/^Donnez un nom/);
    }
    saisir(`Atelier ${cle}`);
    capturer(`${cle}-1-creation`);
    await toucher(/^CRÉER LA SESSION$/i);
    code = (await voir(/^[A-HJ-NP-Z2-9]{6}$/)).texte;
    capturer(`${cle}-2-invitation`);
  });
  await faire(`${o.nom} : le site vote, l'app compte`, async () => {
    await site.goto(`${SITE}#/rejoindre/${code}`);
    await site.click(`[data-choix="${o.un}"]`, { timeout: LIAISON_MS });
    await contient(site, "#etat-vote", "pris en compte");
    await voir(/^1 vote\b/i);
  });
  await faire(`${o.nom} : résultats montrés, vote changé`, async () => {
    await resultats();
    await site.click(`[data-choix="${o.deux}"]`);
    await contient(site, "#etat-vote", "pris en compte");
    await voir(o.lu);
    capturer(`${cle}-3-resultats`);
  });
  await faire(`${o.nom} : rotation, puis passage en arrière-plan`, async () => {
    tourner(1);
    await voir(o.lu);
    await pause(1000);
    capturer(`${cle}-4-tourne`);
    tourner(0);
    // En arrière-plan, Android coupe le réseau de l'app au bout de quelques secondes : le vote attend son retour.
    adb("shell", "input keyevent HOME");
    await pause(8000);
    await site.click(`[data-choix="${o.un}"]`);
    lancer();
    await contient(site, "#etat-vote", "pris en compte");
    await site.click(`[data-choix="${o.deux}"]`);
    await voir(o.lu);
  });
  await faire(`${o.nom} : app arrêtée puis relancée, le vote est gardé et la liaison revient`, async () => {
    adb("shell", `am force-stop ${APP}`);
    await site.click(`[data-choix="${o.un}"]`); // voté sans animateur : doit partir à son retour
    await contient(site, "#etat-vote", "pas joignable|Envoi");
    lancer();
    await toucher(new RegExp(`Reprendre|Atelier ${cle}`));
    await voir(/^1 vote\b/i);
    await contient(site, "#etat-vote", "pris en compte");
    await site.click(`[data-choix="${o.deux}"]`);
    await resultats();
    await voir(o.lu);
  });
  await faire(`${o.nom} : export CSV`, async () => {
    adb("shell", "rm -f /sdcard/Download/esvp_*.csv /sdcard/Download/*Atelier*.csv");
    await toucher(/^Autres actions$/);
    await toucher(/^EXPORTER EN CSV$/i);
    await toucher(/^(save|enregistrer)$/i);
    const csv = await attendre("le fichier CSV", () => {
      try { return adb("shell", "cat /sdcard/Download/*.csv 2>/dev/null"); } catch { return null; }
    });
    assert.match(csv, /^\ufeffSession,Date/);
    assert.match(csv, o.csv);
  });
  await faire(`${o.nom} : retour confirmé, puis suppression`, async () => {
    await voir(/^Autres actions$/);
    await pause(800);
    retour();
    await toucher(/^RESTER$/i);
    await pause(500);
    await toucher(/^Autres actions$/);
    await toucher(/^SUPPRIMER LA SESSION$/i);
    await voir(/^Supprimer la session\s\?$/);
    await pause(500);
    capturer(`${cle}-5-supprimer`);
    await toucher(/^SUPPRIMER LA SESSION$/);
    await voir(/^SCANNER LE QR CODE$/i);
    await contient(site, "h1", "terminée");
  });
  await site.context().close();
}

async function siteAnime(cle) {
  const o = OUTILS[cle];
  const site = await onglet();
  await site.goto(`${SITE}#/${o.route}`);
  await site.fill("#nom", "Atelier du site");
  await site.click("#btn-creer");
  const code = (await site.textContent(".code")).trim();
  await faire(`${o.nom} : l'app rejoint par ${cle === "esvp" ? "code" : "lien"} et vote`, async () => {
    if (cle === "esvp") {
      await toucher(/^Code de la session$/);
      saisir(code);
    } else ouvrirLien(`${SITE}#/rejoindre/${code}`);
    await toucher(o.a, LIAISON_MS);
    await voir(/pris en compte à \d\d:\d\d/i);
    await contient(site, "#total", "^1 vote\\.");
    await pause(800);
    capturer(`${cle}-6-vote`);
  });
  await faire(`${o.nom} : vote changé, écran tourné, un seul votant`, async () => {
    tourner(1);
    await pause(1500);
    await toucher(o.b);
    await voir(/pris en compte à \d\d:\d\d/i);
    capturer(`${cle}-7-vote-tourne`);
    tourner(0);
    await contient(site, "#total", "^1 vote\\.");
  });
  await faire(`${o.nom} : app arrêtée puis revenue, toujours un seul votant`, async () => {
    adb("shell", `am force-stop ${APP}`);
    ouvrirLien(`${SITE}#/rejoindre/${code}`);
    await toucher(o.a, LIAISON_MS);
    await voir(/pris en compte à \d\d:\d\d/i, LIAISON_MS); // le site compte encore un instant l'app arrêtée
    await contient(site, "#total", "^1 vote\\. 1 participant relié");
  });
  await faire(`${o.nom} : fin de session annoncée dans l'app`, async () => {
    await site.click("#supprimer");
    await site.click("#confirmer");
    await voir(/^La session est terminée$/i, LIAISON_MS);
    capturer(`${cle}-8-terminee`);
    await toucher(/^RETOUR À L’ACCUEIL$/i);
    await voir(/^SCANNER LE QR CODE$/i);
  });
  await site.context().close();
}

try {
  adb("shell", `pm clear ${APP}`);
  langue("fr");
  tourner(0);
  lancer();
  await voir(/^SCANNER LE QR CODE$/i, 60_000);
  capturer("0-accueil");
  for (const cle of (process.env.ESVP_OUTIL ?? "esvp,humeur").split(",")) {
    await appAnime(cle);
    await siteAnime(cle);
  }
} catch (e) {
  process.exitCode = 1;
  capturer("echec");
  console.error(`✗ ${etape}\n`, e);
} finally {
  tourner(0);
  await navigateur.close();
}
