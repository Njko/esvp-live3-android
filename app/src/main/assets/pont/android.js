// Ajouté par l'app à la page du site (SiteEmbarque.kt) : boutons propres à l'app, et relais vers Android
// pour ce qu'un WebView ne sait pas faire (téléchargement, presse-papiers, partage).
// Les sélecteurs viennent des écrans du site ; tests/bout-en-bout.mjs vérifie qu'ils existent toujours.

import { langueActuelle } from "./i18n.js";

const android = window.EsvpAndroid;

const TEXTES = {
  fr: { scanner: "Scanner le QR code", partager: "Partager", confidentialite: "Confidentialité", invitation: "Rejoignez la session ESVP Live :" },
  en: { scanner: "Scan the QR code", partager: "Share", confidentialite: "Privacy", invitation: "Join the ESVP Live session:" },
};
const CONFIDENTIALITE = "https://github.com/Njko/esvp-live3-android/blob/HEAD/PRIVACY.md";
const texte = (cle) => TEXTES[langueActuelle()][cle];

function bouton(id, cle, action) {
  const b = Object.assign(document.createElement("button"), { type: "button", className: "btn", id, textContent: texte(cle) });
  b.addEventListener("click", action);
  return b;
}

/** Complète l'écran affiché. Rappelée à chaque changement du site : ne fait rien si c'est déjà fait. */
function completer() {
  android.langue(langueActuelle());
  const rejoindre = document.querySelector("#rejoindre .ligne");
  if (rejoindre && !document.getElementById("scanner")) rejoindre.after(bouton("scanner", "scanner", () => android.scanner()));

  const copier = document.getElementById("copier");
  if (copier && !document.getElementById("partager")) {
    const adresse = location.href.replace("#/animer/", "#/rejoindre/");
    const actions = Object.assign(document.createElement("div"), { className: "actions" });
    copier.replaceWith(actions);
    actions.append(copier, bouton("partager", "partager", () => android.partager(`${texte("invitation")} ${adresse}`)));
  }

  const pied = document.querySelector(".pied");
  if (pied && !document.getElementById("confidentialite")) {
    pied.append(" ", Object.assign(document.createElement("a"), { id: "confidentialite", href: CONFIDENTIALITE, textContent: texte("confidentialite") }));
  }
}

new MutationObserver(completer).observe(document.getElementById("app"), { childList: true, subtree: true });
completer();

Object.defineProperty(navigator, "clipboard", { value: { writeText: async (contenu) => android.copier(contenu) } });

// Export CSV : le site clique un lien « download » vers un blob, qu'un WebView ignore.
const blobs = new Map();
const creerUrl = URL.createObjectURL.bind(URL);
const oublierUrl = URL.revokeObjectURL.bind(URL);
URL.createObjectURL = (blob) => {
  const url = creerUrl(blob);
  blobs.set(url, blob);
  return url;
};
URL.revokeObjectURL = (url) => {
  blobs.delete(url);
  oublierUrl(url);
};
const cliquer = HTMLAnchorElement.prototype.click;
HTMLAnchorElement.prototype.click = function () {
  const blob = this.download && blobs.get(this.href);
  if (!blob) return cliquer.call(this);
  const lecteur = new FileReader();
  lecteur.onload = () => android.enregistrer(this.download, lecteur.result.split(",")[1]);
  lecteur.readAsDataURL(blob);
};
