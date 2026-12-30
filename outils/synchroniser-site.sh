#!/usr/bin/env bash
# Copie dans l'app le site d'un clone d'esvp-live3, sans le modifier.
# Usage : outils/synchroniser-site.sh ../esvp-live3
set -euo pipefail
source="${1:?Indiquez le dossier du dépôt esvp-live3}"
source="$(cd "$source" && pwd)"
cd "$(dirname "$0")/.."
cible=app/src/main/assets/site
if [ -n "$(git -C "$source" status --porcelain -- site)" ]; then
  echo "Le dossier site/ de $source a des modifications non enregistrées." >&2
  exit 1
fi
rm -rf "$cible"
cp -r "$source/site" "$cible"
rm "$cible/sw.js" # sans objet dans l'app : ses fichiers sont embarqués
git -C "$source" rev-parse HEAD > app/src/main/assets/site-version.txt
echo "Site copié depuis $(cat app/src/main/assets/site-version.txt)"
