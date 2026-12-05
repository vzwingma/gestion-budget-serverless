#!/usr/bin/env bash
# Vérifie que la QUA exécute bien le commit à mettre en PROD (AP e2e QUA → PROD).
# Le commit doit être celui du DERNIER déploiement QUA réussi, issu d'un push sur master
# (les pull requests déploient aussi en QUA : la QUA peut contenir un autre build).
#
# Usage : verifier-commit-qua.sh <fichier-workflow-master> <nom-du-job-de-deploiement-QUA> <sha>
# Requiert : gh (GH_TOKEN, permission actions: read), GITHUB_REPOSITORY.
set -euo pipefail

WORKFLOW="$1"
JOB_DEPLOIEMENT="$2"
SHA="$3"

runs=$(gh api "repos/${GITHUB_REPOSITORY}/actions/workflows/${WORKFLOW}/runs?status=completed&per_page=30" \
  --jq '.workflow_runs[] | [.id, .head_sha, .event, .head_branch] | @tsv')

while IFS=$'\t' read -r run_id head_sha event branche; do
  [ -z "$run_id" ] && continue
  deploye=$(gh api "repos/${GITHUB_REPOSITORY}/actions/runs/${run_id}/jobs?per_page=100" \
    --jq "[.jobs[] | select(.name == \"${JOB_DEPLOIEMENT}\" and .conclusion == \"success\")] | length")
  if [ "$deploye" -gt 0 ]; then
    echo "Dernier déploiement QUA réussi : run ${run_id}, ${event} sur ${branche}, commit ${head_sha}"
    if [ "$head_sha" = "$SHA" ] && [ "$event" = "push" ] && [ "$branche" = "master" ]; then
      echo "OK : la QUA exécute le commit ${SHA}."
      exit 0
    fi
    echo "::error::La QUA n'exécute pas le commit ${SHA} (dernier déploiement : ${event} sur ${branche}, ${head_sha}). Relancer le workflow master sur ce commit (Re-run), puis la release."
    exit 1
  fi
done <<< "$runs"

echo "::error::Aucun déploiement QUA réussi trouvé parmi les 30 dernières exécutions de ${WORKFLOW}."
exit 1
