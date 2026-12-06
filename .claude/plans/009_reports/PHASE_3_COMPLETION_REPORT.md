# AP 009 — Rapport Phase 3 : tests de la chaîne (🟢 QALvin)

**Date :** 2026-12-06 · **Statut :** ✅ terminée — attente **Gate #3**

## Critères et preuves

| Critère | Résultat | Preuve |
|---|---|---|
| 3 exécutions consécutives vertes | ✅ 3/3 (API 10/10) | run master 47621279251 (tentatives 2–4) |
| Échec provoqué → ni tag ni PROD | ✅ (deux cas réels) : QUA exécutant un build de PR Renovate → `Vérification QUA = HEAD master` KO, ni tag ni PROD (release 47631903334) ; échec e2e démontré côté IHM (même chaîne, plan 014) | release 47631903334 |
| Release nominale (bouton) | ✅ v26.2.1 : vérif QUA → tests d'API → tag → approbation 👤 → build → Lambdas PROD | release 47635841998 |
| Tag manuel (D7) | ⚠️ non rejoué côté backend (mécanique identique, démontrée sur l'IHM v27.2.3) — à confirmer au Gate #3 | — |

## Défauts trouvés et corrigés

| Défaut | Correctif |
|---|---|
| Bouton Release : `startup_failure` (job appelé demande `actions: read`) | PR #263 : `actions: read` sur le job `prod` |
| Build/deploy PROD ignorés après le bouton Release (« skipped » propagé) | PR #263 : `if: !failure() && !cancelled()` sur build/deploy |
| `TestBudgetDateTimeUtils` KO entre minuit Paris et minuit UTC | PR #262 : comparaison en Europe/Paris |
| Contrôle `DROIT_CREATE_OPERATION` (n'existe que côté IHM) | PR #262 |

## Instabilités constatées (à traiter hors plan)

- **Rate-limit Maven Central** (429 / plugin introuvable) : 4 occurrences (builds µS), dont la release v26.2.1 (relance des jobs en échec). Piste : cache `~/.m2` complet + relances Maven (`-Dmaven.wagon.http.retryHandler.count`) ou miroir.
- Test `ServicesDistantsTimeoutsReelsQuarkusTest.parametrages_403_sansRetry_puis504_unRetry` : 1 échec isolé, vert à la relance.
- Job préexistant `Clean packages` exécuté avant l'approbation PROD (nettoie même si la release est refusée).

## Relais

→ **Gate #3** (👤) puis Phase 4 (🟣 DOCly) et Phase 5 (rapport GitHub Pages).
