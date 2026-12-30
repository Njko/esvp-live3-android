# Politique de confidentialité d'ESVP Live

Application Android « ESVP Live », publiée par Njko. En vigueur le 30 décembre 2026.

**En bref : pas de compte, pas de nom demandé, pas de publicité, pas de mesure d'audience. Le développeur ne reçoit aucune donnée : ni vos votes, ni votre adresse, ni vos statistiques d'utilisation.**

## Ce qui reste sur votre appareil

- **Si vous animez** : le nom de la session, un identifiant aléatoire par participant, et les votes reçus.
- **Si vous participez** : le code et le nom de la session, votre identifiant aléatoire et votre vote.
- La langue choisie.

Ces données ne sont pas copiées dans une sauvegarde en ligne. L'animateur efface une session avec « Supprimer la session ». Désinstaller l'app, ou effacer ses données dans les réglages d'Android, efface tout.

## Ce qui circule pendant une session

Votre vote est envoyé, chiffré, à l'appareil de l'animateur et à lui seul. Il est accompagné de l'identifiant aléatoire, jamais d'un nom. L'app n'affiche à l'animateur que des totaux. Dans un petit groupe, un total qui change peut toutefois suffire à deviner qui vient de voter.

Pour relier les appareils entre eux, l'app contacte des services techniques. Comme tout service Internet, ils voient l'adresse IP de votre appareil :

| Service | Rôle | Ce qu'il voit |
| --- | --- | --- |
| Relais Nostr publics : relay.primal.net, relay.nostr.net, relay.snort.social, nostr-pub.wellorder.net, relay.ditto.pub | Mettre en relation les appareils d'une même session | Adresse IP, messages de mise en relation chiffrés |
| Serveurs STUN publics de Google (stun.l.google.com) et de Cloudflare (stun.cloudflare.com) | Trouver un chemin direct entre deux appareils | Adresse IP |
| Metered (metered.live) | Relayer la liaison quand le chemin direct est impossible | Adresse IP, échanges chiffrés |

Les appareils d'une même session se relient directement : l'appareil de l'animateur et celui du participant connaissent donc l'adresse IP l'un de l'autre. L'app ne l'affiche pas et ne l'enregistre pas.

Ces échanges servent uniquement à faire fonctionner la session que vous avez choisi de rejoindre ou de créer. Certains de ces services peuvent se trouver hors de l'Union européenne.

## Appareil photo

Il sert seulement à lire un QR code d'invitation, quand vous touchez « Scanner le QR code ». Les images sont lues sur l'appareil : elles ne sont ni enregistrées, ni envoyées. Vous pouvez refuser l'accès et saisir le code à la main.

## Export et partage

L'export CSV et le lien d'invitation ne vont que là où vous choisissez de les enregistrer ou de les envoyer.

## Vos droits

Le Règlement général sur la protection des données vous donne un droit d'accès, de rectification, d'effacement, de limitation et d'opposition. Le développeur ne détient aucune donnée sur vous. Pour un vote, adressez-vous à l'animateur de la session, dont l'appareil le conserve.

Pour toute question, ouvrez un ticket sur <https://github.com/Njko/esvp-live3-android/issues>, sans y mettre d'information personnelle : les tickets sont publics. Vous pouvez aussi écrire à l'adresse indiquée sur la fiche Google Play de l'app, ou adresser une réclamation à la [CNIL](https://www.cnil.fr/fr/plaintes).

## Modifications

Toute modification est publiée sur cette page. Son historique est public.
