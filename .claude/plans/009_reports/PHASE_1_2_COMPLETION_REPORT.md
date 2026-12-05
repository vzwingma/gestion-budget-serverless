# AP 009 — Rapport Phases 1 et 2 (tests d'API + CI/CD) — Gate #2

**Date :** 2026-12-05 · **Agent :** 🔵 DEVon · **Branche :** `claude/project-thread-pn3cff`
Rapport détaillé commun (écarts, prérequis 👤) : `gestion-budget-ihm` → `.claude/plans/014_reports/PHASE_1_2_COMPLETION_REPORT.md`.

## Livré

| Élément | Fichiers |
|---|---|
| Projet Node autonome hors Maven (`@playwright/test` ^1.65.2, TypeScript) | `e2e-api/{package.json,package-lock.json,tsconfig.json,.nvmrc,.gitignore,playwright.config.ts,README.md}` |
| Auth compte de test (refresh token → `id_token`), contexte `Bearer` + `X-Api-Key`, contexte anonyme | `e2e-api/support/*.ts` |
| Specs : `/_info` ×4 (+ version attendue), 401 sans jeton / jeton invalide, lectures (droits, catégories, budget du mois ouvert, soldes, intervalles, libellés), CRUD opération `[E2E-API] <run id>` | `e2e-api/specs/0[1-3]-*.spec.ts` |
| Workflow réutilisable (env `QUA`, concurrence unique, rapport en artefact) | `.github/workflows/e2e-api-qua.yml` |
| `master` : job `E2E API QUA` après `Deploy Lambda on QUA`, version attendue = version QUA calculée | `.github/workflows/build-on-master.yml` |
| Bouton Release + scripts partagés | `.github/workflows/release.yml`, `.github/scripts/*.sh` |
| PROD : `workflow_call`, tag manuel = contrôle QUA + tests bloquants, approbation unique `PROD-VALIDATION` | `.github/workflows/build-on-tags.yml` |

## Preuves

- `npm run typecheck` ✅ ; **10/10 tests verts** contre une API simulée locale (jeton factice). ⚠️ Pas encore exécutés contre la vraie QUA (prérequis 👤).
- YAML des 4 workflows valide (parse). Aucun changement Java : `mvn` non relancé (code inchangé).
