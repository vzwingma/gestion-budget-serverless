# ADR-012 — Gate tests d'API Playwright en QUA avant release PROD

**Date :** 2026-12-05
**Statut :** Acceptée (Gate #1 GO 👤, 2026-12-05)
**Décideurs :** 🟠 ARCos + 👤 Développeur humain

## Contexte

Un tag poussé à la main reconstruit et déploie les Lambdas en PROD sans vérifier la QUA. Aucun test ne s'exécute contre l'API déployée.

## Décision

**Nous avons décidé de** conditionner la mise en PROD à une suite de tests d'API Playwright (TypeScript, projet `e2e-api/` hors build Maven) exécutée sur la QUA après chaque déploiement `master` et relancée par un bouton Release (calcul de version, tag, appel du déploiement PROD soumis à approbation). Authentification par `id_token` Google d'un compte de test dédié, obtenu en CI depuis un refresh token. Décision commune avec l'IHM (ADR 010 de `gestion-budget-ihm`, option C hybride).

## Alternatives

- **Tests d'API en Java (module Maven, REST-assured)** : cohérent avec la stack mais écarté par 👤 au profit d'un outillage commun Playwright avec l'IHM.
- **Pas de suite backend, e2e IHM seul (option A)** : couple la release backend au dépôt IHM ; écarté.
- **Mode d'authentification de test en QUA** : modifie la sécurité backend ; écarté.

## Conséquences

- Aucun changement du code Java ni de la configuration OIDC.
- Node/Playwright introduits dans le dépôt (CI uniquement) ; Renovate à étendre à `e2e-api/package.json`.
- Secret longue durée à renouveler ; données `[E2E]` résiduelles tolérées en QUA.
- Le push manuel d'un tag reste possible mais exécute aussi les tests d'API QUA avant la PROD.

## Références

- Plan : `.claude/plans/009_gate_e2e_api_qua_release.plan.md`
- IHM : plan 014, ADR 010
