#!/usr/bin/env bash
# Lance Maven et le relance uniquement si l'échec vient d'une limitation de débit (HTTP 429)
# de Maven Central. Tout autre échec (compilation, tests…) est rendu tel quel, sans relance.
# Usage : .github/scripts/mvn-retry.sh <arguments mvn…>
# Réglages : MVN_RETRY_MAX (tentatives, défaut 3), MVN_RETRY_DELAI (secondes, défaut 60, multiplié par la tentative).
set -uo pipefail

max="${MVN_RETRY_MAX:-3}"
delai="${MVN_RETRY_DELAI:-60}"
journal="${RUNNER_TEMP:-/tmp}/mvn-retry.log"
code=1

for tentative in $(seq 1 "$max"); do
  mvn "$@" 2>&1 | tee "$journal"
  code=${PIPESTATUS[0]}
  if [ "$code" -eq 0 ]; then
    exit 0
  fi
  if ! grep -qE 'status code: 429|Too Many Requests' "$journal"; then
    exit "$code"
  fi
  if [ "$tentative" -lt "$max" ]; then
    attente=$((delai * tentative))
    echo "::warning::Maven Central a répondu 429 (tentative ${tentative}/${max}) : relance dans ${attente}s" >&2
    sleep "$attente"
  fi
done

echo "::error::Échec Maven après ${max} tentatives : Maven Central limite le débit (429)" >&2
exit "$code"
