# Plan 014 — Phase 1 : audit des DTO exposés (T1.1 / T1.2)

**Date :** 2026-12-12 · **Méthode :** analyse statique des sources (JDK 25 absent de l'env cloud : schéma non généré ici).

## T1.1 — Couverture `@Schema` (annotations / champs)
| DTO | @Schema | Champs | Verdict |
|---|---|---|---|
| `LigneOperation` (+ classes internes `Reserve`, `Mensualite`, `AddInfos`…) | 28 | ~30 | proche complet ; vérifier classes internes |
| `BudgetMensuel` | 15 | 14 | complet |
| `SsCategorieOperations` | 9 | 9 | complet |
| `CompteBancaire` | 5 | 10 | **partiel** |
| `CategorieOperations` | 4 | 5 | partiel |
| `TotauxCategorie` | 4 | 4 | complet |
| `UtilisateurPrefsAPIObject` | 4 | 2 | complet |
| `Utilisateur` | 0 | 4 | **absent** |
| `ProjectionBudgetSoldes` | 0 | 5 | **absent** |
| `LibelleCategorieOperation` | 0 | 4 | **absent** |
| `LibelleAvantApres`, `Info` | 0 | 2 / 1 | **absent** |

Enums exposés (types opération, état, statut, périodicité, alerte réserve, droits/préfs utilisateur) : schéma généré automatiquement par valeurs ; pas d'`@Schema` requis.

## T1.2 — Risques d'écart schéma ↔ JSON réel
1. **Dates** : `LocalDateTime` sérialisé par `LocalDateTimeSerializer` explicite (LigneOperation, BudgetMensuel) → vérifier format réel (tableau vs chaîne ISO) vs `format: date-time` annoncé.
2. **Nombres** : montants `Double` → `number` (OK), pas de `BigDecimal`.
3. **Nullabilité** : peu/pas de `required` : types TS générés tout optionnels → à renseigner (`@Schema(required = true)` / `requiredMode`).
4. **Classes internes** (`Reserve`, `AddInfos`, `Mensualite`) : noms de composants OpenAPI à fixer (`name`) pour éviter des noms instables.
5. **Doublon de schéma** : `CategorieOperations`/`SsCategorieOperations` (communs) vs `SsCategorie`/`Categorie` internes de `LigneOperation` (cf. note CLAUDE.md) → deux formes de la même notion.

## Recommandations Phase 2
- Annoter les 6 DTO absents/partiels ; `requiredMode` sur champs toujours présents ; `@Schema(name=…)` sur classes internes.
- Test T3.1 : sérialiser Jackson des DTO clés et valider contre le schéma exporté (dates incluses).
- Export statique : `quarkus.smallrye-openapi.store-schema-directory` (à valider en build avec JDK 25 côté CI).
