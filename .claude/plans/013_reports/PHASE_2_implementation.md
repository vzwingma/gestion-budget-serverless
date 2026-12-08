# Plan 013 — Rapport Phase 2 (implémentation backend, DEVon) — Gate #2

**Date :** 2026-12-08 · **Branche :** `claude/project-thread-2jjtqc` · **Statut :** en attente de Gate #2

## Livré
| Tâche | Fichier(s) | Résumé |
|---|---|---|
| T2.1 | `LigneOperation` (+ `Reserve`), `ReserveAlerteEnum` | Sous-objet optionnel `reserve` (`restant`, `alerte`), champ absent = opération normale (rétrocompatible, pas de migration) |
| T2.2 / T2.3 | `utils/ReserveUtils`, `OperationsService.calculSoldes` | `restant = max(0, réserve − Σ(réalisées + prévues de la sous-catégorie, hors réserve))` ; la valeur prise en compte dans soldes, totaux par catégorie / sous-catégorie / type = restant (signe de la réserve) |
| T2.4 | `BudgetDataUtils.cloneOperationToMoisSuivant`, `BudgetService` (init budget) | Réserve reconduite chaque mois à l'identique, état prévue, jamais traitée comme périodique ni reportée |
| T2.5 | `BudgetService.validerReserve` / `verifierUniciteReserve` | Refus (BadParameters) si état ≠ prévue, sous-catégorie absente ou non autorisée ; conflit si 2e réserve sur la même sous-catégorie du mois ; dépassement jamais bloquant |
| T2.6 | `communs` `SsCategorieOperations.reserveAutorisee` | Autorisation **en base uniquement** (champ des sous-catégories de paramétrage), aucun écran |
| T2.7 | `ReserveAlerteEnum` | `AUCUNE` / `PRE_ALERTE` (consommation ≥ 80 %) / `DEPASSEMENT` (> montant) |

## Preuves
- Environnement : JDK 25 (Temurin) installé localement ; Mongo absent.
- `mvn clean test -pl operations` : **459 tests, 0 échec, 2 erreurs** `*MongoTest` (connexion Mongo refusée, environnement, hors périmètre).
- Ciblés : `ReserveUtilsTest` (6, exemples chiffrés : 0 € → 300 ; 120 € → 180 ; 350 € → 0 + dépassement ; pré-alerte 80 %), `OperationsServiceTest` (21), `BudgetDataUtilsTest` (24) : verts.
- `communs` : 17 erreurs `Migration*` pré-existantes (Mongo absent), non liées.

## Action 👤 (données)
Valoriser `reserveAutorisee: true` sur les sous-catégories de la collection de paramétrage : « Supermarché / Epicerie » (Alimentation & Restau), « Carburant » et « Recharge » (Transport). Non exécuté ici (règle : aucune écriture BDD).

## Points d'attention / reste pour Phase 3
- Tests à écrire (QALvin) : validation (état, sous-catégorie non autorisée, doublon), reconduction mois suivant, contrat JSON, concurrence ADR-011.
- ⚠️ Nouveau champ `LigneOperation.reserve` : ajouté au clonage (`cloneOperationToMoisSuivant`) — à mentionner dans CLAUDE.md (Phase 4).
- Le montant de la réserve = `valeur` de la ligne (dépense : négatif) ; le restant est recalculé à chaque `recalculSoldes`.
- Revue sécurité : pas de nouvelle entrée non validée ; `SecurityUtils` inchangé pour le libellé (déjà couvert par le flux existant).
