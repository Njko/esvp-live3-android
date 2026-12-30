// Vecteurs de test du module trystero/, produits par Trystero 0.27.0 (la version embarquée par le site).
// Usage : npm ci && node outils/vecteurs-trystero.mjs > trystero/src/test/resources/vecteurs.json
// Les modules internes du paquet ne sont pas exportés : ils sont lus par leur chemin.

const racine = new URL("../node_modules/@trystero-p2p/", import.meta.url);
const interne = (chemin) => import(new URL(chemin, racine).href);
const { encrypt, genKey, hashTopic } = await interne("core/dist/crypto.mjs");
const { createEndpointIdentity, createUserIdentity, jwkToCompactPub } = await interne("core/dist/identity.mjs");
const { createIdentityHandshake } = await interne("core/dist/handshake.mjs");
const { createActionManager } = await interne("core/dist/actions.mjs");
const { createEvent, createSigner, topicToKind } = await interne("nostr/dist/protocol.mjs");

const appId = "njko.github.io/esvp-live";
const code = "K7PX4M";
const salle = `${code}-accueil`;
const hex = (octets) => Buffer.from(octets).toString("hex");

const pairs = await Promise.all([0, 1].map(async () => ({ point: await createEndpointIdentity(), user: await createUserIdentity() })));
pairs.sort((a, b) => (a.point.peerId < b.point.peerId ? -1 : 1)); // le plus petit identifiant ouvre la vérification
const [un, deux] = pairs;

const racineSujet = JSON.stringify(["Trystero", appId, salle]);
const sujet = await hashTopic(racineSujet);
const sujetPair = await hashTopic(JSON.stringify([racineSujet, un.point.peerId]));

const offerId = "AbCdEf012345";
const clair = "v=0\r\no=- 1 2 IN IP4 127.0.0.1\r\né\r\n";
const chiffre = await encrypt(genKey(code, appId, salle), clair, `offer|${un.point.peerId}|${offerId}`);

// Vérification d'identité complète entre deux pairs de Trystero, messages relevés au passage.
const sdp = { un: "a=fingerprint:sha-256 AA:BB:01\r\n", deux: "a=fingerprint:sha-256 CC:DD:02\r\n" };
const boites = { un: [], deux: [] };
const attentes = { un: [], deux: [] };
const messages = [];
const envoyer = (dest) => async (data) => {
  messages.push(data);
  const suivant = attentes[dest].shift();
  suivant ? suivant({ data }) : boites[dest].push({ data });
};
const recevoir = (qui) => () => new Promise((ok) => (boites[qui].length ? ok(boites[qui].shift()) : attentes[qui].push(ok)));
const jouer = (moi, qui, autre, nomAutre, initie) =>
  createIdentityHandshake({ endpointIdentityP: Promise.resolve(moi.point), appId, roomId: salle, getUserIdentity: async () => moi.user })
    .run(autre.point.peerId, envoyer(nomAutre), recevoir(qui), initie, { connection: { localDescription: { sdp: sdp[qui] }, remoteDescription: { sdp: sdp[nomAutre] } } });
await Promise.all([jouer(un, "un", deux, "deux", true), jouer(deux, "deux", un, "un", false)]);

const trames = [];
const actions = createActionManager({
  getPeerIds: () => ["p"], canReceiveFromPeer: () => true, onPeerError() {},
  getTransport: () => ({ isOpen: true, bufferedAmount: 0, waitForDrain: () => true, sendFrame: (o) => trames.push(hex(o)) }),
});
await actions.makeAction("etat").send({ hote: "0123456789abcdef01234567", nom: "Rétro d’équipe", outil: "humeur" }, { target: "p" });
await actions.makeInternalAction("hsready", { sendToPending: true, receiveWhilePending: true }).send("", { target: "p" });

console.log(JSON.stringify({
  appId, code, salle, sujet, sujetPair, genre: topicToKind(sujet),
  chiffrement: { pair: un.point.peerId, offerId, clair, chiffre },
  evenement: JSON.parse(await createEvent(sujet, '{"peerId":"é/x"}', createSigner()))[1],
  identites: pairs.map(({ point, user }) => ({ pair: point.peerId, clePair: jwkToCompactPub(point.signPubJwk), user: user.userId, cleUser: jwkToCompactPub(user.signPubJwk) })),
  verification: { empreintes: [["sha-256 aa:bb:01"], ["sha-256 cc:dd:02"]], sdp: [sdp.un, sdp.deux], messages },
  trames,
}, null, 2));
