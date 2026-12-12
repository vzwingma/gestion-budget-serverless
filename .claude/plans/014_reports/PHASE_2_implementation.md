# Plan 014 — Phase 2 : implémentation (partielle)

**Date :** 2026-12-12

## Livré (non compilé : JDK 25 absent de l'env cloud, github.com/adoptium et api.adoptium.net refusés par le proxy)
- T2.1 : `@Schema` ajoutés sur `Info`, `ProjectionBudgetSoldes`, `LibelleCategorieOperation`, `LibelleAvantApres` (description + `requiredMode = REQUIRED` sur champs toujours présents) et `CompteBancaire.proprietaires`.
- T2.2 : `quarkus.smallrye-openapi.store-schema-directory=target/openapi` dans `communs/.../microprofile-config.properties` (export au build, par service).

## Complément (2e passe)
- `LigneOperation` : `requiredMode` sur libelle/typeOperation/etat/valeur ; noms de composants stables `LigneOperationCategorie`, `LigneOperationSsCategorie`, `LigneOperationInfos`, `LigneOperationMensualite`, `LigneOperationReserve`.
- `BudgetMensuel` : `requiredMode` sur mois/annee/actif/idCompteBancaire/listeOperations/soldes ; `Soldes` → composant `BudgetSoldes`.

## Reste à faire
- **Build à valider par la CI** (compilation + export `target/openapi/`) — aucune exécution locale.
- T2.1 : `requiredMode` sur `LigneOperation`, `BudgetMensuel`, `CompteBancaire`, `CategorieOperations` (champs toujours présents) ; `@Schema(name=…)` sur classes internes (`Reserve`, `AddInfos`, `Mensualite`, `Soldes`) ; `Utilisateur` non exposé (entité), pas d'annotation.
- T2.3 publication du schéma ; T2.4 job CI de dérive — reportés tant que l'export n'est pas confirmé en CI.
- T1.2 point 1 (format réel des dates) à trancher sur le schéma généré.

## T2.3 (ajouté)
- `build-on-master.yml` : artefact `openapi-<module>` (`<module>/target/openapi/`) à chaque build µS ; `if-no-files-found: warn` tant que l'export n'est pas confirmé (passer à `error` ensuite).
