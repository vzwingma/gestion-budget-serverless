# Plan d'Action 007 — Nettoyage Mutiny ciblé

**Date de création :** 2026-12-01
**Statut :** ✅ Complété — Gate #4 GO
**Objectif Prioritaire :** LOW
**ADR associé :** aucun — simplifications internes sans décision structurante ni changement de contrat.

## 🎯 Objectif Global

Simplifier deux constructions réactives/impératives identifiées lors de la revue Mutiny du backend, sans modifier les résultats, les erreurs, l'ordre de sélection ni les contrats externes. Le changement de production est limité à deux classes.

### Solution retenue (Gate #0)

Le 2026-12-01, 👤 a choisi l'option B recommandée par ARCos : retirer le test `ifNull()` redondant sur l'`Optional` émis par `singleResultOptional()`, et réécrire en boucles séquentielles la recherche dans `ParametragesService.getCategorieById`, en préservant son parcours et ses règles de sélection. Les autres optimisations de la revue restent hors périmètre.

## 🛠️ Phases

### Phase 1 — Simplifications de production — ✅ Gate #2 GO

**Contexte :** `ComptesDatabaseAdaptator.isCompteActif` traite le résultat de `singleResultOptional()` comme s'il pouvait être null avant de traiter `Optional.empty()`. `ParametragesService.getCategorieById` parcourt les mêmes catégories avec des `forEach` imbriqués et un `AtomicReference`; les correspondances successives peuvent remplacer la précédente. Le remplacement doit préserver l'ordre de parcours et la dernière correspondance retenue.

**Critères de réussite :**
- Seuls les deux fichiers de production explicitement listés sont modifiés.
- La valeur `Optional.empty()` continue de désigner un compte inactif, et les exceptions de lecture gardent leur traitement actuel.
- La résolution des catégories et sous-catégories conserve les mêmes résultats, l'affectation de la catégorie parente, les logs et l'erreur si aucune correspondance n'existe.
- Les tests existants ciblés et la compilation des modules concernés passent.

#### T1.1 — Retirer le test null redondant sur l'Optional

- **Agent :** 🔵 DEVon
- **Fichier :** `comptes/src/main/java/io/github/vzwingma/finances/budget/serverless/services/comptes/spi/ComptesDatabaseAdaptator.java`
- **Couvrir / implémenter :**
  - Supprimer seulement `onItem().ifNull().failWith(...)` après `singleResultOptional()`.
  - Garder le mapping `Optional.empty()` vers `CompteBancaire.getCompteInactif()` et le reste du pipeline.
- **Acceptation :** aucun autre comportement ou fichier de production modifié ; test existant « compte absent/inactif » toujours vert.

#### T1.2 — Simplifier le parcours des catégories sans changer sa sélection

- **Agent :** 🔵 DEVon
- **Fichier :** `parametrages/src/main/java/io/github/vzwingma/finances/budget/serverless/services/parametrages/business/ParametragesService.java`
- **Couvrir / implémenter :**
  - Remplacer l'`AtomicReference` et les `forEach` imbriqués dans `getCategorieById` par des boucles séquentielles.
  - Continuer le parcours après une correspondance : une correspondance ultérieure peut remplacer la précédente.
  - Conserver l'association du parent et le log d'une sous-catégorie, ainsi que l'échec `DataNotFoundException` en absence de résultat.
- **Acceptation :** résultats et effets de bord inchangés pour catégories, sous-catégories, identifiants sans correspondance et correspondances successives.

**Vérification de phase :** `mvn -pl comptes,parametrages -am -Pci-sans-mongo -Dtest=ComptesDatabaseAdaptatorTest,ParametragesServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`. Aucun linter dédié n'est déclaré pour ces modules ; l'absence de commande lint dédiée sera notée au rapport.

### Phase 2 — Tests de non-régression — ✅ Gate #3 GO

**Dépendance :** Phase 1 terminée et Gate #2 GO.
**Responsable :** 🟢 QALvin.

**Critères de réussite :**
- Les tests ciblés passent pour les deux modules, avec le nombre d'exécutions et les éventuels tests ignorés consignés.
- Les cas compte actif, compte absent/inactif, catégorie, sous-catégorie, identifiant inconnu et priorité de la dernière correspondance sont vérifiés.
- Au moins un test ciblé échoue lorsqu'on inverse ou supprime le comportement de sélection préservé, puis repasse avec la production correcte.

#### T2.1 — Vérifier les comportements conservés

- **Agent :** 🟢 QALvin
- **Fichiers candidats :** `comptes/src/test/java/io/github/vzwingma/finances/budget/serverless/services/comptes/spi/ComptesDatabaseAdaptatorTest.java`, `parametrages/src/test/java/io/github/vzwingma/finances/budget/serverless/business/ParametragesServiceTest.java`
- **Couvrir :** réutiliser les tests actuels des comptes actif/inactif et des catégories trouvées/non trouvées ; ajouter uniquement un cas manquant pour prouver le maintien de la sélection de la dernière correspondance.
- **Acceptation :** tests ciblés verts ; résultat de la vérification de régression et couverture du code modifié rapportés, sans seuil de couverture artificiel pour la suppression d'une garde redondante.

### Phase 3 — Vérification documentaire et clôture — ✅ Complétée

**Dépendance :** Phase 2 terminée et Gate #3 GO.
**Responsable :** 🟣 DOCly.

Une évaluation documentaire préliminaire en lecture seule a été réalisée à la demande de
poursuite autonome. Elle n'emporte ni validation du Gate #3 ni clôture de la phase.

**Critères de réussite :**
- L'absence de changement d'API ou de comportement public est vérifiée.
- Les documents ne sont modifiés que si une information utilisateur ou développeur existante devient inexacte ; sinon, l'absence de changement documentaire est justifiée dans le rapport.
- Plan, rapport de phase et index sont à jour pour Gate #4.

#### T3.1 — Évaluer la documentation et préparer la clôture

- **Agent :** 🟣 DOCly
- **Fichiers candidats :** documentation existante pertinente ; `.claude/plans/007_nettoyage_mutiny_cible.plan.md`, `.claude/plans/007_reports/`, `.claude/plans/README.md`.
- **Couvrir :** vérifier qu'aucun contrat documenté n'est affecté ; éviter toute documentation de détails d'implémentation sans intérêt public.
- **Acceptation :** références vérifiées ; modifications documentaires pertinentes faites ou absence de modification motivée ; rapport et statut préparés pour le gate.

## 📊 Résumé par Agent

| Agent | Tâches | Livrable |
|---|---|---|
| 🔵 DEVon | T1.1–T1.2 | Simplifications de production limitées aux deux classes cibles et vérifiées |
| 🟢 QALvin | T2.1 | Tests ciblés, résultats et preuve de non-régression |
| 🟣 DOCly | T3.1 | Vérification documentaire, rapport et préparation de clôture |

## 📍 Dépendances entre Phases

```text
Gate #0 GO → plan → Gate #1 → Phase 1 (code) → Gate #2
                                      ↓
                            Phase 2 (tests) → Gate #3
                                      ↓
                         Phase 3 (documentation) → Gate #4
```

## ✅ Critères de Succès Globaux

1. Aucun changement de production hors des deux fichiers assignés en T1.1 et T1.2.
2. Les erreurs, retours, effets de bord et la règle de sélection de `getCategorieById` sont préservés.
3. Les tests ciblés des modules `comptes` et `parametrages` passent.
4. Les cas limites prévus et la détection d'une régression de sélection sont démontrés par les tests.
5. Les vérifications, limites et éventuels tests ignorés sont consignés dans les rapports.
6. La documentation et l'index des plans reflètent fidèlement le résultat après les gates requis.

## 🚦 Journal des gates

| Gate | Date | Objet | Décision 👤 | Notes |
|---|---|---|---|---|
| #0 | 2026-12-01 | Choix du périmètre | ✅ GO — option B | Recommandation ARCos acceptée : garde `ifNull()` redondante et boucles séquentielles préservant le parcours ; autres optimisations exclues. |
| #1 | 2026-12-01 | Validation du plan | ✅ GO | Périmètre et critères acceptés ; démarrage de la phase 1. |
| #2 | 2026-12-01 | Validation du code | ✅ GO | 13 tests ciblés verts ; diff limité aux deux classes prévues ; revue Copilot sans problème significatif. Démarrage de la phase 2. |
| #3 | 2026-12-01 | Validation des tests | ✅ GO | 14 tests ciblés verts ; couverture et détection de régression consignées au rapport de phase 2. Démarrage de la phase 3. |
| #4 | 2026-12-01 | Clôture documentaire | ✅ GO | Phase 3 complétée ; aucun changement documentaire applicatif requis ; plan 007 clôturé. |
