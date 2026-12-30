#!/usr/bin/env bash
# Assemble le site du dépôt (GitHub Pages) : pages/, plus le design system déjà embarqué dans l'app.
# Usage : outils/assembler-pages.sh [dossier de sortie, _site par défaut]
set -euo pipefail
cd "$(dirname "$0")/.."
sortie="${1:-_site}"
mkdir -p "$sortie"
cp -r pages/. "$sortie/"
mkdir -p "$sortie/css"
cp app/src/main/assets/site/css/rouage.css "$sortie/css/"
cp -r app/src/main/assets/site/fonts app/src/main/assets/site/icons "$sortie/"
