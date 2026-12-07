# Plan d'Action 011 — Les runs PR n'annulent plus les e2e / déploiements QUA de master

**Date création :** 2026-12-06
**Statut :** 🚧 En cours — PR ouverte, attente validation 👤 (merge par le 👤)
**Porteur :** ⚫ MAINa
**Origine :** suivi de la clôture du plan 009 (e2e QUA). Plan jumeau : IHM 015.
**ADR :** aucun (correctif d'outillage CI, sans décision d'architecture applicative).

## Diagnostic

- GitHub ne conserve qu'**un run en attente par groupe de concurrence** : un nouveau run en attente annule le précédent, même avec `cancel-in-progress: false`. Le groupe e2e étant partagé, un run de PR (ex. Renovate #806/#807) remplaçait l'e2e de master en attente → gate release non joué.
- Le workflow `build-on-master.yml` (déclenché aussi par `pull_request`) avait `cancel-in-progress: true` : un second push sur master annulait le run master en cours, y compris en plein déploiement / e2e.
- Le job de déploiement QUA n'avait aucun groupe : des PR concurrentes déployaient en parallèle sur la même QUA (stack CloudFormation en cours de mise à jour → changeset OBSOLETE, PR backend #264–#267).

## Corrections (T1 → T3)

| # | Tâche | Fichier |
|---|---|---|
| T1 | `cancel-in-progress` conditionnel : `true` uniquement pour `pull_request` (master reste en file) ; `false` pour `build-on-tags.yml` | `build-on-master.yml`, `build-on-tags.yml` |
| T2 | Job `deploy-lambdas-apps` : `concurrency` `deploy-qua-serverless` / `deploy-qua-serverless-pr`, `cancel-in-progress: false` (file d'attente, jamais d'annulation) | `build-on-master.yml` |
| T3 | Job e2e : groupe `e2e-api-qua-serverless` (master, Release, tags) distinct du groupe `e2e-api-qua-serverless-pr` (PR) | `e2e-api-qua.yml` |

## Limites connues (risque résiduel accepté)

- Les groupes PR et protégé sont distincts : un run PR peut encore s'exécuter en même temps qu'un run master (données du compte de test, QUA partagée). Une exclusion mutuelle totale imposerait un groupe unique, donc de nouveau le remplacement de master en attente par une PR.
- Un run PR annulé par un nouveau push en plein déploiement laisse le déploiement QUA se terminer côté AWS ; piste suivante : ne pas déployer les PR en QUA, ou verrou explicite.
- Un run PR en attente peut être remplacé par une autre PR (limite GitHub) ; relancer.

## Journal des gates

| Gate | Date | Décision | Commentaire |
|---|---|---|---|
| #1/#2 | 2026-12-06 | ✅ GO implicite | 👤 : « oui » au correctif proposé ; validation du code = revue de la PR |
