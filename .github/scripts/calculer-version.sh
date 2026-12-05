#!/usr/bin/env bash
# Calcule la prochaine version de release à partir du dernier tag vX.Y.Z (AP e2e QUA → PROD).
# Usage : calculer-version.sh <majeure|mineure|correctif>
# Sorties ($GITHUB_OUTPUT) : version=X.Y.Z, tag=vX.Y.Z. Requiert un checkout avec les tags (fetch-depth: 0).
set -euo pipefail

INCREMENT="$1"
dernier=$(git tag -l 'v*' | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -n 1 || true)
dernier=${dernier:-v0.0.0}
IFS=. read -r majeure mineure correctif <<< "${dernier#v}"

case "$INCREMENT" in
  majeure)   majeure=$((majeure + 1)); mineure=0; correctif=0 ;;
  mineure)   mineure=$((mineure + 1)); correctif=0 ;;
  correctif) correctif=$((correctif + 1)) ;;
  *) echo "::error::Incrément inconnu : ${INCREMENT} (majeure|mineure|correctif)"; exit 1 ;;
esac

version="${majeure}.${mineure}.${correctif}"
if git rev-parse -q --verify "refs/tags/v${version}" > /dev/null; then
  echo "::error::Le tag v${version} existe déjà."
  exit 1
fi
echo "Dernier tag : ${dernier} → nouvelle version : v${version} (${INCREMENT})"
echo "version=${version}" >> "$GITHUB_OUTPUT"
echo "tag=v${version}" >> "$GITHUB_OUTPUT"
