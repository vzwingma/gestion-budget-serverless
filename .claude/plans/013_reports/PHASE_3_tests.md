# Plan 013 — Rapport Phase 3 (tests backend, QALvin) — Gate #3

**Date :** 2026-12-08 · **Statut :** en attente de Gate #3

## Tests ajoutés (18)
| Classe | Tests | Couvre |
|---|---|---|
| `ReserveUtilsTest` | 6 | exemples chiffrés (0 → 300 ; 120 → 180 ; 350 → 0 + dépassement), pré-alerte 80 %, consommation égale au montant, ops annulées et autres sous-catégories ignorées, liste nulle |
| `BudgetServiceReservesTest` | 9 | création nominale + soldes (fin de mois, à date, total sous-catégorie), sous-catégorie non autorisée / inconnue / absente (400), changement d'état refusé (réalisée, reportée, annulée), unicité (conflit) et modification de la même réserve, dépassement non bloquant, clonage mois suivant, opération normale inchangée |
| `LigneOperationReserveJsonTest` | 3 | contrat JSON : champ `reserve` optionnel, ancien JSON sans `reserve`, `reserve` vide |

## Résultats
- `mvn clean test -pl operations` : **477 tests, 0 échec, 2 erreurs** (`BudgetRestVersionMongoTest`, `OperationDatabaseAdaptorMongoTest` : Mongo absent dans cet environnement, identiques avant mes changements).
- Aucune régression détectée sur les 459 tests existants.

## Limites
- Couverture chiffrée non mesurée ici (JaCoCo/Sonar lancés par la CI).
- La reconduction à l'initialisation d'un nouveau budget est couverte au niveau du clonage ; le filtre dans `BudgetService` (nouveau budget à partir du précédent) n'a pas de test dédié.
- Concurrence (ADR-011) : non spécifique aux réserves (même chemin d'écriture `sauvegardeBudget`), non retestée.
- Tests `*MongoTest` à relancer par la CI.
