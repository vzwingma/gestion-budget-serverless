# Plan d'Action 010 — CI backend : cache Maven par job et relances sur 429 Maven Central

**Date création :** 2026-12-06
**Statut :** 🚧 En cours — PR ouverte, attente gate de validation groupé 👤 (merge par le 👤)
**Porteur :** ⚫ MAINa
**Origine :** depuis le 2026-12-05, échecs répétés du CI (`Build µS Comptes`…) sur `429 Too Many Requests` de Maven Central ; un relancement manuel suffit à chaque fois. Hors plan 009 (e2e), traité en parallèle sur une branche séparée.
**ADR :** aucun (correctif d'outillage CI, sans décision d'architecture applicative).

---

## Diagnostic

- Job `145853622930` (run `47577026570`) : `Cache hit` sur `Linux-m2-<hash>` puis `maven-failsafe-plugin:pom:3.6.1 … status code: 429` après ~30 s (3 relances par défaut du resolver, 5 s × 1, 2, 3).
- **Cause du cache inefficace** : une clé unique `Linux-m2-<hash(pom, communs/src)>` partagée par tous les jobs. Une clé `actions/cache` est immuable : le premier job qui la sauvegarde (souvent `Build Communs`, sans profil natif) fige son contenu. Les 4 jobs natifs (failsafe, extensions natives…) retrouvent un cache « hit » incomplet et retéléchargent à chaque run depuis Maven Central, en parallèle → 429.
- Doublon : `setup-java` `cache: 'maven'` restaurait aussi `~/.m2/repository` (autre clé, même défaut).
- La clé incluait `communs/src/**` : cache invalidé à chaque modification de `communs`.

## Corrections (T1 → T3)

| # | Tâche | Fichiers |
|---|---|---|
| T1 | Un seul cache Maven par job : `~/.m2/repository` (artefacts du projet `io/github/vzwingma` exclus), clé `<os>-maven-<job>[-<module>]-<hash(pom.xml)>`, repli `<os>-maven-<job>-` puis `<os>-maven-`. `cache: 'maven'` de `setup-java` retiré | `build-on-all.yml`, `build-on-master.yml`, `build-on-tags.yml` |
| T2 | Relances HTTP du resolver Maven : 6 essais, intervalle initial 15 s (×1…6, `Retry-After` respecté), pour tout `mvn` du dépôt | `.mvn/maven.config` |
| T3 | Relance de l'étape Maven **uniquement** si le journal contient un 429 (3 tentatives, attente 60 s × n) ; tout autre échec (tests, compilation) rendu sans relance | `.github/scripts/mvn-retry.sh`, appelé par les étapes `mvn` (sauf `help:evaluate`, dont la sortie est capturée) |

## Preuves

- `mvn-retry.sh` testé avec un `mvn` simulé : 429 puis succès → 3 appels, code 0 ; échec de test → 1 appel, code 1 ; 429 persistant → 3 appels, code 1.
- `.mvn/maven.config` pris en compte depuis la racine et depuis `comptes/` (`help:evaluate` → `6`).
- YAML des 3 workflows valide. Validation réelle : run CI de la PR (premier run = amorçage des nouveaux caches).

## Hors périmètre

- Échec `TestBudgetDateTimeUtils.testDates` vu sur les runs du 2026-12-05 (`Scan Sonar`, `build-communs`) : sans lien avec le 429, non traité ici.

## Journal des gates

| Gate | Date | Décision |
|---|---|---|
| Validation groupée (code CI + doc) | — | En attente 👤 |
