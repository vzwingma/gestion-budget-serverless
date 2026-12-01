# Phase 2 — Tests de non-régression

**Plan :** `.claude/plans/007_nettoyage_mutiny_cible.plan.md`
**Agent :** 🟢 QALvin
**Date :** 2026-12-01
**Statut :** ✅ COMPLÉTÉE — validation 👤 en attente

## Cadre et périmètre

Gate #2 GO est consigné dans le plan. Tâche exécutée : T2.1 uniquement.
Les modifications permanentes se limitent à un test et au présent rapport. Aucune
modification permanente de la production ou de la documentation applicative.

## T2.1 — Vérifier les comportements conservés

**Statut :** ✅ Complétée

### Fichier de test modifié

- `parametrages/src/test/java/io/github/vzwingma/finances/budget/serverless/business/ParametragesServiceTest.java`
  — ajout de `testGetCategorieById_correspondanceSousCategorieUlterieureRemplaceCategorie`.

Le scénario fournit d'abord une catégorie dont l'identifiant vaut `id-commun`, puis une
catégorie ultérieure qui contient une sous-catégorie portant ce même identifiant. Il vérifie
que le résultat est cette sous-catégorie, avec le libellé et l'identifiant/libellé du parent
ultérieur. Les deux catégories et leurs sous-catégories sont actives et les catégories ont
une sous-catégorie, afin d'emprunter le chemin réellement retourné par `getCategories()`.

Les autres cas demandés sont déjà couverts : compte actif et absent/inactif dans
`ComptesDatabaseAdaptatorTest`, catégorie et sous-catégorie trouvées, et identifiant inconnu
dans `ParametragesServiceTest`. Aucun autre test n'a été ajouté ni désactivé.

## Exécution et preuves

Commande exécutée depuis `gestion-budget-serverless/` après nettoyage des artefacts ciblés :

```text
mvn -pl comptes,parametrages -am clean "-Pci-sans-mongo,sonar" "-Dtest=ComptesDatabaseAdaptatorTest,ParametragesServiceTest" "-Dsurefire.failIfNoSpecifiedTests=false" verify
```

Résultat : `BUILD SUCCESS`, 4 modules construits avec succès.
- `ComptesDatabaseAdaptatorTest` : 7 tests, 0 échec, 0 erreur, 0 ignoré.
- `ParametragesServiceTest` : 7 tests, 0 échec, 0 erreur, 0 ignoré.
- Total : 14 tests exécutés, tous verts.

Couverture mesurée dans les rapports JaCoCo produits après `clean`, isolée à cette
exécution :
- `ComptesDatabaseAdaptator.isCompteActif` : 7/7 lignes couvertes ; aucun compteur de
  branche dans cette méthode. Les deux lambdas associées couvrent chacune 1/1 ligne.
- `ParametragesService.getCategorieById` : 2/2 lignes dans l'entrée de méthode ; son corps
  lambda (`lambda$getCategorieById$0`) couvre 14/14 lignes et 10/10 branches.
- Rapports : `comptes/target/jacoco-report/jacoco.xml` et
  `parametrages/target/jacoco-report/jacoco.xml`.

Aucun seuil artificiel n'est appliqué à la suppression de la garde `ifNull()` triviale.
Aucun linter dédié n'est déclaré pour ces modules.

## Détection de régression

La sensibilité du nouveau test a été vérifiée par une mutation temporaire de production :
le code a été modifié provisoirement pour retourner immédiatement la première catégorie
correspondante. Le test ciblé a alors échoué comme prévu à `assertInstanceOf` (ligne 112) :
il attendait `SsCategorieOperations`, mais recevait `CategorieOperations`.

La mutation a été retirée. Le `clean verify` complet des deux modules a ensuite réussi avec
les 14 tests. Aucun changement de production ne reste de cette vérification.

## Résultats et limites

- Tests ajoutés : 1.
- Tests ciblés : 14 exécutés, 0 échec, 0 erreur, 0 ignoré.
- Couverture des méthodes modifiées : `isCompteActif` 7/7 lignes ; `getCategorieById` et son
  lambda 16/16 lignes, avec 10/10 branches couvertes dans le lambda.
- Régression : le test a échoué sur la mutation de sélection prématurée, puis la suite est
  repassée verte après restauration.
- Aucun défaut de production établi.
- Une évaluation documentaire préliminaire en lecture seule a été demandée à DOCly lors
  de la poursuite autonome ; la phase documentaire formelle attend la décision Gate #3.

## Synthèse de phase

**Tâches complétées :** 1/1.

- ✅ Collision catégorie puis sous-catégorie ultérieure couverte.
- ✅ Compilation et tests ciblés passent après `clean verify`.
- ✅ Couverture mesurée dans des rapports JaCoCo isolés.
- ✅ Détection de mutation démontrée et production restaurée.

**Bloqueur :** aucun.
**Questions pour 👤 :** aucune question fonctionnelle.
**Gate #3 :** ✅ GO, 2026-12-01.
**Suite :** Phase 3 — évaluation documentaire formelle par DOCly ; Gate #4 reste requis
pour clôturer le plan.
