# Plan d'Action 009 — Gate tests d'API Playwright en QUA avant release PROD

**Document :** `.claude/plans/009_gate_e2e_api_qua_release.plan.md`
**Date de création :** 2026-12-05
**Statut :** 🏁 Clôturé (2026-12-06) — Gates #0 à #5 ✅ GO 👤. Tests d'API QUA bloquants avant PROD, bouton Release, rapport Playwright publié sur <https://vzwingma.github.io/gestion-budget-serverless/playwright/>
**Plan maître :** `gestion-budget-ihm` [`014_gate_e2e_qua_release.plan.md`](https://github.com/vzwingma/gestion-budget-ihm/blob/master/.claude/plans/014_gate_e2e_qua_release.plan.md) (décisions D1–D9, questions Q1–Q3, conception de l'authentification, risques)
**ADR associé :** [ADR-012 — Gate tests d'API en QUA avant release PROD](../../docs/adr/012-gate-tests-api-qua-avant-release-prod.md) (`Acceptée`)

---

## Objectif

Volet backend de l'option C : suite de tests d'API **Playwright (TypeScript)** exécutée sur la QUA après chaque déploiement `master`, relancée par un bouton Release qui calcule la version, crée le tag et appelle le déploiement PROD (approbation manuelle). Aucune modification du code Java.

## Prérequis 👤

Communs avec le plan IHM 014 (P1 à P4) : compte Google de test, utilisateur + compte bancaire E2E en base QUA, secrets environnement `QUA` (`E2E_GOOGLE_REFRESH_TOKEN`, `E2E_COMPTE_ID`) et variable `E2E_API_URL_*` (ou réutilisation de `APP_CONFIG_URL_BACKENDS`), *required reviewers* sur un environnement dédié `PROD-VALIDATION` (approbation unique, voir rapport). Secrets backend : `E2E_OIDC_CLIENT_ID`, `E2E_OIDC_CLIENT_SECRET`, `E2E_API_KEY`.

## Phase 1 — Suite d'API — 🔵 DEVon

- **T1.1** Projet `e2e-api/` autonome (`package.json`, `playwright.config.ts`, `.nvmrc`) hors build Maven ; exclusions Sonar.
- **T1.2** `global-setup` : refresh token → `id_token` Google, en-têtes `Authorization: Bearer` (+ `X-Api-Key` si exigée par API Gateway).
- **T1.3** Scénarios (`APIRequestContext`) :
  1. `/_info` public des 4 services (200, version = version QUA attendue).
  2. Sécurité : sans jeton / jeton invalide → 401.
  3. Comptes : liste contenant le compte E2E.
  4. Budget du mois courant du compte E2E : lecture.
  5. Opération : création → modification → suppression sur le budget E2E (libellé `[E2E] <run id>`).
  6. Paramétrages : catégories non vides ; utilisateurs : préférences / date d'accès.
- **Acceptation :** `npm run e2e` vert contre la QUA ; `mvn clean test` inchangé.

## Phase 2 — CI/CD — 🔵 DEVon

- **T2.1** `.github/workflows/e2e-api-qua.yml` réutilisable (`workflow_call` + `workflow_dispatch`), rapport en artefact.
- **T2.2** `build-on-master.yml` : job après `deploy-lambdas-apps` (push `master` uniquement).
- **T2.3** `release.yml` (`workflow_dispatch`, input `increment`) : contrôle HEAD = dernier déploiement QUA vert → e2e → version calculée → tag → appel PROD.
- **T2.4** `build-on-tags.yml` : `workflow_call` (input `version`, remplace la lecture de `GITHUB_REF`) ; `push: tags` conservé mais précédé du contrôle de commit QUA et des tests d'API (D7, bloquants) ; jobs de déploiement sous `environment: PROD`.
- Revue auto code + sécurité → **Gate #2**.

## Phase 3 — Tests de la chaîne — 🟢 QALvin

Stabilité (3 runs verts), échec provoqué bloquant, release nominale, tag manuel bloqué si tests KO → **Gate #3**.

## Phase 4 — Documentation — 🟣 DOCly

README, `docs/ARCHITECTURE.md` (CI/CD), ADR-012 `Acceptée`, index → **Gate #4**.

## Phase 5 — Publication du rapport Playwright (GitHub Pages) — 🔵 DEVon puis 🟢 QALvin

> Ajout 👤 (2026-12-06) : dernier rapport consultable en ligne, sans historique (chaque publication écrase la précédente). Mécanique commune avec le plan IHM 014 (Phase 5).

- **T5.1** Job `publier-rapport` dans `e2e-api-qua.yml` (`if: always()`) : `upload-pages-artifact` (site = `playwright/` ← `e2e-api/playwright-report/`, + `index.html` racine redirigeant vers `playwright/`) + `deploy-pages`, `permissions: pages: write, id-token: write`, environnement `github-pages`, `concurrency: pages-e2e-api`.
- **T5.2** Publication sur `master`, bouton Release et tag uniquement (décision 👤 Q5.2, 2026-12-06 ; rapport public accepté Q5.1).
- **T5.3** Retrait des traces avant publication (en-têtes `Authorization` + `X-Api-Key` en clair) ; contrôle automatique `Bearer`/`X-Api-Key` dans l'artefact Pages.
- **T5.4** Lien dans `$GITHUB_STEP_SUMMARY` et `e2e-api/README.md`. URL : `https://vzwingma.github.io/gestion-budget-serverless/playwright/`.
- ⚠️ **Prérequis 👤** : GitHub Pages est **déjà actif** sur ce dépôt (aucun workflow Pages dans `.github/workflows/`) ; un déploiement par Actions **remplace tout le site existant**. Pas de branche `gh-pages` : site probablement généré par Jekyll depuis `master` (README/docs). Contenu inconnu du 👤 (2026-12-06) → vérifier l'URL avant bascule Source = « GitHub Actions ».
- **Acceptation** : rapport publié après un run master, écrasé au suivant, sans secret → **Gate #5**.
- **Réalisation (2026-12-06)** : même mécanique que l'IHM (plan 014) : préparation dans le job `e2e-api-qua` (environnement QUA, secrets accessibles pour le contrôle) via `.github/scripts/preparer-rapport-pages.py` (copie sans `*.zip` ni viewer `trace/`, redirection racine, contrôle jetons JWT + valeurs de `E2E_API_KEY`, `E2E_OIDC_CLIENT_SECRET`, `E2E_GOOGLE_REFRESH_TOKEN`, y compris dans le rapport embarqué en base64) puis `upload-pages-artifact` ; job `publier-rapport` (`deploy-pages`, `continue-on-error`). Contrôle par **valeurs** plutôt que par noms d'en-têtes (`Bearer`/`X-Api-Key` figurent dans le code des specs). Appelants : `pages: write` + `id-token: write` (y compris `release.yml` → `build-on-tags.yml`).

## Journal des gates

| Gate | Date | Décision | Commentaire |
|---|---|---|---|
| #0 | 2026-12-05 | ✅ GO | Option C, tests d'API en Playwright TS |
| #1 | 2026-12-05 | ✅ GO | Q1–Q3 tranchées (plan IHM 014) ; ADR-012 `Acceptée` |
| #2 | 2026-12-05 | ✅ GO | Suite API 10/10 verte sur QUA après PR #262 (droit DROIT_CREATE_OPERATION côté IHM uniquement ; test de dates en fuseau Paris) |
| #3 | 2026-12-06 | ✅ GO | Phase 3 : 3/3 verts, blocage QUA démontré, release v26.2.1 en PROD ; correctifs #262/#263 ; tag manuel backend non rejoué |
| #4 | 2026-12-06 | ✅ GO | Phase 4 : README (Release), `docs/ARCHITECTURE.md` (gate tests d'API, tableau CI, ADR-012), `e2e-api/README.md` (CI, prérequis) — PR #266 |
| #5 | 2026-12-06 | ✅ GO | Phase 5 : rapport publié depuis `master` (PR #267, correctif Sonar traversée de chemin) ; Source Pages = « GitHub Actions » réglée 👤 (l'ancien site Jekyll est remplacé). Clôture du plan |

## Clôture (2026-12-06)

- Livré : suite `e2e-api` (10 tests) bloquante sur `master`, bouton Release et tag manuel ; approbation PROD-VALIDATION ; rapport publié sur GitHub Pages (`/playwright`, sans traces, contrôle anti-fuite).
- Suivis hors plan : `changeset OBSOLETE` quand des déploiements QUA (PR / `master`) se chevauchent ; rate-limit Maven Central (plan 010) ; test Opérations `parametrages_403_sansRetry_puis504_unRetry` instable ; script `preparer-rapport-pages.py` dupliqué avec l'IHM.
