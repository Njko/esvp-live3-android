// Relais en panne : l'app passe par un proxy de ce PC, qui lui refuse les relais choisis. Une liaison WebRTC déjà
// ouverte n'a plus besoin d'eux. Modifie le réglage « proxy » de l'émulateur visé, puis le remet à zéro.
import assert from "node:assert/strict";
import { createServer } from "node:http";
import { connect } from "node:net";
import { chromium } from "playwright";
import { adb, APP, capturer, ecran, langue, lancer, LIAISON_MS, pause, saisir, SITE, toucher, voir } from "./telephone.mjs";

if (!/^emulator-/.test(process.env.ESVP_APPAREIL ?? "")) throw new Error("ESVP_APPAREIL doit désigner un émulateur");
const RELAIS = /primal|nostr|snort|wellorder|ditto/;
let refuse = () => false;
const tunnels = new Map(), vus = new Set();
const proxy = createServer((_, r) => r.writeHead(502).end()).on("connect", (q, client) => {
  const [hote, port] = q.url.split(":");
  client.on("error", () => {});
  if (RELAIS.test(hote)) vus.add(hote);
  if (refuse(hote)) return client.end("HTTP/1.1 502 Panne simulee\r\n\r\n");
  const serveur = connect(+port, hote, () => { client.write("HTTP/1.1 200 OK\r\n\r\n"); serveur.pipe(client).pipe(serveur); });
  serveur.on("error", () => client.destroy());
  tunnels.set(client, { hote, serveur });
  client.on("close", () => { tunnels.delete(client); serveur.destroy(); });
});
/** Refuse ces relais, et coupe les connexions déjà ouvertes vers eux. */
const panne = (condition) => {
  refuse = condition;
  for (const [client, { hote, serveur }] of tunnels) if (condition(hote)) { client.destroy(); serveur.destroy(); }
};
await new Promise((ok) => proxy.listen(0, "127.0.0.1", ok));

const navigateur = await chromium.launch({ channel: process.env.ESVP_NAVIGATEUR });
const participant = async (code) => {
  const page = await (await navigateur.newContext({ locale: "fr-FR" })).newPage();
  await page.goto(`${SITE}#/rejoindre/${code}`);
  return { page, voter: (c, delai = LIAISON_MS) => page.click(`[data-choix="${c}"]`, { timeout: delai }), pris: (delai = LIAISON_MS) => page.waitForFunction(() => /pris en compte/.test(document.querySelector("#etat-vote")?.textContent ?? ""), null, { timeout: delai }) };
};
try {
  adb("shell", `settings put global http_proxy 10.0.2.2:${proxy.address().port}`);
  adb("shell", `pm clear ${APP}`);
  langue("fr");
  await pause(1500);

  panne((h) => RELAIS.test(h) && !/primal/.test(h));
  lancer();
  await toucher(/^ESVP Live, |^ESVP Live$/, 60_000);
  await voir(/^CRÉER LA SESSION$/i);
  saisir("Relais");
  await toucher(/^CRÉER LA SESSION$/i);
  const code = (await voir(/^[A-HJ-NP-Z2-9]{6}$/)).texte;
  const a = await participant(code);
  await a.voter("EXPLORER");
  await a.pris();
  await voir(/^1 vote\b/i);
  assert.equal(vus.size, 5, `L'app n'est pas passée par le proxy : ${[...vus]}`);
  console.log("✓ quatre relais sur cinq en panne : le vote passe");

  panne((h) => RELAIS.test(h));
  await pause(3000);
  await a.voter("SHOPPER");
  await a.pris(10_000);
  console.log("✓ tous les relais en panne : un participant déjà relié vote encore");

  const b = await participant(code);
  await b.page.waitForFunction(() => /répond pas/.test(document.querySelector("h1")?.textContent ?? ""), null, { timeout: 60_000 });
  console.log("✓ tous les relais en panne : un nouveau venu apprend que la session ne répond pas. App :", ecran().map((e) => e.texte).filter(Boolean).join(" | "));
  capturer("relais-1-panne");

  const t = Date.now();
  panne(() => false);
  await b.voter("PRISONER", 120_000);
  await b.pris();
  await voir(/^2 votes\b/i);
  console.log(`✓ relais revenus : il est relié et vote sans rien faire (${Date.now() - t} ms)`);
} catch (e) {
  process.exitCode = 1;
  capturer("echec");
  console.error(e);
} finally {
  adb("shell", "settings put global http_proxy :0");
  await navigateur.close();
  proxy.closeAllConnections();
  proxy.close();
  for (const [client] of tunnels) client.destroy();
}
