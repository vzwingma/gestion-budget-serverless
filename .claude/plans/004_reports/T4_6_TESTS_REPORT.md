# T4.6b — Rapport de tests : `ParametragesService` (QALvin)

**Statut :** DONE, en attente Gate #3 · **Branche :** `test/ap004-t46` · **Code prod modifié :** non (mutations temporaires restaurées, md5 identique)

## Tests ajoutés (12) — `ParametragesServiceTest` : 7 -> 19 tests ; module `parametrages` : 83 -> 95

| Catégorie | Test | Vérifie |
|---|---|---|
| Limite | `testGetCategoriesActiveAvecListeSsCategoriesNull` | catégorie active, liste `null` -> filtrée, pas de NPE (branche l.57) |
| Limite | `testGetCategoriesDepotVide` | dépôt vide -> liste vide |
| Limite | `testGetCategorieByIdDepotVideDataNotFound` | dépôt vide -> `DataNotFoundException` |
| Limite | `testGetCategoriesToutesSsCategoriesInactivesRetourneCategorieAvecListeVide` | comportement actuel figé : catégorie retournée, liste vide |
| Limite | `testGetCategorieByIdNullDataNotFound` | id `null` -> `DataNotFoundException` (pas de NPE), figé |
| Nominal | `testGetCategoriesPlusieursCategoriesActives` | 2 actives retournées, 1 inactive écartée, ordre conservé |
| Nominal | `testGetCategoriesMelangeSsCategoriesActivesInactives` | seules actives clonées, parent réinjecté (id + libellé) |
| Nominal | `testGetCategorieByIdSousCategorieAvecParent` | sous-catégorie + parent |
| Nominal | `testGetCategorieByIdSousCategorieInactiveNonTrouvee` | ss-catégorie inactive introuvable |
| Nominal | `testGetCategoriesCopieDefensive` | modifier le résultat ne touche pas la source ; parent non injecté dans la source |
| Erreur | `testGetCategoriesErreurRepositoryPropagee` | `MongoException` propagée telle quelle (`assertSame`) |
| Erreur | `testGetCategorieByIdErreurRepositoryPropageeSansDataNotFound` | idem via `getCategorieById`, pas de `DataNotFoundException` |

Existants déjà couverts : `getCategorieById` catégorie, sous-catégorie, id inconnu. Aucun `@Disabled`, aucune dépendance ajoutée.

## Résultats

- `mvn -B -Psonar,ci-sans-mongo clean verify -pl parametrages -am` : BUILD SUCCESS ; parametrages **95 tests, 0 échec, 0 ignoré** (avant : 83).
- Couverture `ParametragesService` (`parametrages/target/jacoco-report/jacoco.xml`) :

| Compteur | Avant | Après |
|---|---|---|
| BRANCH | 15/18 (apres retrait gardes mortes) | **16/18 = 88,9 %** (seuil 80 % atteint) |
| LINE | — | **50/50 = 100 %** |
| METHOD | 11/11 | 11/11 |

  2 branches restantes = ternaires de log l.62-63 (`"X"`), inatteignables (conservés volontairement).
- `mvn -B -Pci-sans-mongo clean install` (racine) : BUILD SUCCESS. Tests : communs 289 (1 ignoré, préexistant), parametrages 95, utilisateurs 93, comptes 170, operations 394 ; 0 échec.

## Détection de régression (mutations temporaires)

| # | Mutation | Résultat | Tests rouges |
|---|---|---|---|
| 1 | Retrait de `.filter(CategorieOperations::isActif)` (getCategories) | 2 échecs / 19 | `testGetCategoriesAvecCategorieInactive` (`expected: <true> but was: <false>`), `testGetCategoriesPlusieursCategoriesActives` (`expected: <2> but was: <3>`) |
| 2 | Retrait de `.filter(SsCategorieOperations::isActif)` (cloneCategorie, l.113) | 5 échecs / 19 | dont `testGetCategoriesToutesSsCategoriesInactives...`, `testGetCategoriesMelangeSsCategoriesActivesInactives`, `testGetListeCategories`, `testGetCategorieByIdSousCategorieInactiveNonTrouvee` |

Restauration : copie de sauvegarde du fichier original ; `md5sum -c` -> OK (`ca4a63cc127d29fc72a8432850e5ac4c`) après chaque mutation ; build complet final vert sur le fichier restauré.

## Commandes

```
mvn -B -Psonar,ci-sans-mongo clean verify -pl parametrages -am
mvn -B -Pci-sans-mongo test -pl parametrages -Dtest=ParametragesServiceTest   # mutations
mvn -B -Pci-sans-mongo clean install                                           # racine
```
