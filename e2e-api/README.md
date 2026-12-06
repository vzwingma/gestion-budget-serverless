# Tests d'API Playwright — QUA (AP 009)

Tests exécutés sur l'API Gateway **QUA réelle**, bloquants pour la mise en PROD. Volet backend de l'option C
(plan maître : `gestion-budget-ihm` AP 014). Projet Node autonome, hors build Maven.

| Spec | Vérifie |
|---|---|
| `01-infos-et-securite` | `/_info` public des 4 services (+ version attendue en CI), 401 sans jeton / jeton invalide |
| `02-lectures` | préférences (droits), dernière connexion, catégories, budget du mois courant (ouvert), soldes, intervalles, libellés |
| `03-operation-crud` | création → modification → suppression d'une opération `[E2E-API] <run id>` |

## Authentification

Compte Google dédié aux tests : refresh token (obtenu une fois, voir `gestion-budget-ihm` → `npm run e2e:refresh-token`)
échangé en `id_token` par `support/global-setup.ts`, envoyé en `Authorization: Bearer` avec `X-Api-Key`.
Aucune modification du code Java ni de la configuration OIDC.

## Variables

| Variable | Rôle | CI (environnement GitHub `QUA`) |
|---|---|---|
| `E2E_API_URL` | URL de base de l'API Gateway QUA (préfixe des `/<service>/v2`) | variable (valeur de `CONFIG_URL_BACKENDS` côté IHM) |
| `E2E_API_KEY` | clé API Gateway | secret |
| `E2E_OIDC_CLIENT_ID` / `E2E_OIDC_CLIENT_SECRET` | client OAuth Google de l'IHM | secrets |
| `E2E_GOOGLE_REFRESH_TOKEN` | refresh token du compte de test | secret |
| `E2E_COMPTE_LIBELLE` | compte bancaire de test (défaut `Compte E2E`) | variable |
| `E2E_VERSION_ATTENDUE` | version QUA attendue sur `/_info` (renseignée par le workflow) | — |
| `E2E_ID_TOKEN` | développement local : `id_token` fourni directement | — |

## Lancer

```bash
cd e2e-api
npm ci
npm run e2e        # rapport : e2e-api/playwright-report/
npm run typecheck
```

En cas d'`invalid_grant` : renouveler le refresh token (procédure dans `gestion-budget-ihm/e2e/README.md`) et mettre à jour le secret dans les deux dépôts.

## Dans la CI

- `e2e-api-qua.yml` : après chaque déploiement QUA de `master`, et rappelé par le bouton Release (`release.yml`) et le tag manuel (`build-on-tags.yml`). Un échec bloque la PROD.
- Artefact : `playwright-report-api` (rapport HTML).
- Dernier rapport (runs `master`, Release et tags `v*`, réussis ou en échec) publié sur GitHub Pages : <https://vzwingma.github.io/gestion-budget-serverless/playwright/>. Chaque publication écrase la précédente (et l'ancien site Pages du dépôt). Les traces (`*.zip`, en-têtes `Authorization`/`X-Api-Key` en clair) sont retirées et le site est contrôlé (aucun jeton JWT ni valeur de secret, sinon pas de publication) par `.github/scripts/preparer-rapport-pages.py`. Les runs de PR ne publient pas. Un échec de publication ne bloque pas la release.
- Prérequis Pages : Settings → Pages → Source = « GitHub Actions » ; environnement `github-pages` autorisant `master` et les tags `v*`.
- Prérequis GitHub : environnement `QUA` (secrets `E2E_API_KEY`, `E2E_OIDC_CLIENT_ID`/`SECRET`, `E2E_GOOGLE_REFRESH_TOKEN`, `OIDC_JWT_ID_APPUSERCONTENT` **sans** suffixe `.apps.googleusercontent.com`) ; environnement `PROD-VALIDATION` avec relecteur obligatoire.
