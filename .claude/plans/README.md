# 📋 Plans d'Action (Action Plans)

Index des Plans d'Action (AP) du projet `gestion-budget-serverless`.

Chaque plan orchestre une initiative multi-phases coordonnée entre plusieurs agents (⚫ MAINa, 🟠 ARCos, 🔵 DEVon, 🟢 QALvin, 🟣 DOCly) et produit des rapports de suivi documentant l'exécution.

Cet index est **synthétique** : liste des plans + statut global uniquement (pas de détail par phase — voir le fichier plan lui-même et ses rapports `PHASE_N_*.md`).

---

## 📂 Plans Actifs / En Cours

Aucun plan actif.


---

## 📋 Plans Archivés / Complétés

- [`014_contrat_openapi_types_ts.plan.md`](./014_contrat_openapi_types_ts.plan.md) — 🏁 **Clôturé (Gate #4 GO, 2026-12-13)**. Schéma OpenAPI complet et exportable, versionné dans `docs/openapi/` avec contrôle de dérive en CI, pour générer les types TS de l'IHM (Protobuf écarté). ADR-015 `Acceptée`. PR #280, #281. Plan jumeau IHM 017.
- [`011_concurrence_e2e_pr_master.plan.md`](./011_concurrence_e2e_pr_master.plan.md) — 🏁 **Clôturé (PR #271 fusionnée, 2026-12-06)**. CI : les runs PR n'annulent plus les e2e/déploiements QUA de master (groupes de concurrence séparés, file sans annulation). Plan jumeau IHM 015.
- [`010_ci_cache_maven_relances.plan.md`](./010_ci_cache_maven_relances.plan.md) — 🏁 **Clôturé (PR #264 fusionnée, 2026-12-06)**. CI backend : cache Maven par job (fin du cache figé par le premier job) et relances automatiques sur 429 Maven Central (resolver + relance d'étape ciblée). Hors plan 009.
- [`013_reserves_budget.plan.md`](./013_reserves_budget.plan.md) — 🏁 **Clôturé (Gate #4 GO, 2026-12-08)**. Issue #215 : réserves de budget (enveloppe mensuelle par sous-catégorie, décompte à la lecture des opérations réalisées et prévues, sans état, restant plafonné à 0 avec alerte, solde de fin de mois). ADR-014 `Acceptée`. Plan jumeau IHM 016.
- [`009_gate_e2e_api_qua_release.plan.md`](./009_gate_e2e_api_qua_release.plan.md) — 🏁 **Clôturé (Gates #0 à #5 GO, 2026-12-06)**. Gate e2e API QUA bloquant avant PROD, bouton Release, rapport Playwright sur GitHub Pages. Plan jumeau IHM 014.
- [`012_conformite_hexagonale.plan.md`](./012_conformite_hexagonale.plan.md) — 🏁 **Clôturé (Gate #4 GO, 2026-12-07)**. Conformité hexagonale (Archify, 14 violations) : ports sortants operations + adaptateurs spi, contrats URL uniques `communs/contrats`, noyau transverse `communs/observabilite` + `communs/securite`, codecs en `spi/codecs`. ADR-013 `Acceptée`.
- [`008_corrections_npe_openapi.plan.md`](./008_corrections_npe_openapi.plan.md) — 🏁 **Clôturé (gate groupé GO, 2026-12-03)**. Correctifs hors plan : NPE d'une opération sans sous-catégorie (A1 : tolérance, 200) et `@OpenAPIDefinition` ignorée (B1 : propriétés `info-*` + `@Tag`, `OpenAPIConfig` vidées en attente de suppression par le 👤). Volet IHM : plan IHM 013 (C1). Push, PR et merge par le 👤.
- [`002_fix_desync_quarkus_renovate.plan.md`](./002_fix_desync_quarkus_renovate.plan.md) — 🏁 **Clôturé (2026-12-01, décision 👤)**. Fix désync version Quarkus (`pom.xml` vs docs) : `customManager` Renovate retiré (89ad412) et contrôle CI de synchronisation abandonné ; Phase 2 non réalisée ; vérification des versions documentaires manuelle.
- [`004_revue_architecture_backend.plan.md`](./004_revue_architecture_backend.plan.md) — 🏁 **Clôturé (2026-12-01)**. Revue architecture backend : Phases 0 à 5 livrées (OIDC, fiabilité Mongo, mutualisation `communs` et résilience, observabilité par logs, nettoyage JWT, ports purs, verrou optimiste, documentation alignée) et T4.6 (`ParametragesService` 88,9 % branches) ; ADR-005 à 011 `Acceptée`. Points restants traités par le 👤 le 2026-12-01 (fusions, wikis, QUA, drop `jwks_auth_signing_keys`, tags PROD `'*'` voulus, plan 002 clôturé).
- [`007_nettoyage_mutiny_cible.plan.md`](./007_nettoyage_mutiny_cible.plan.md) — 🏁 **Clôturé (Gate #4 GO, 2026-12-01)**. Lot B de la revue Mutiny livré : garde `ifNull()` redondante retirée, parcours de catégories simplifié en conservant la sélection ; 14 tests ciblés verts, couverture et détection de régression consignées ; aucune mise à jour documentaire applicative requise.
- [`006_upgrade_quarkus4_jackson3.plan.md`](./006_upgrade_quarkus4_jackson3.plan.md) — 🏁 **Clôturé** (Gate #4 GO, 2026-11-23).
- [`005_info_endpoint_public.plan.md`](./005_info_endpoint_public.plan.md) — 🏁 **Clôturé (Gate #4, 2026-11-04)**. `/_info` public sur les 4 services (lisible en 200 même avec un jeton invalide) : tenant OIDC `info-public` + `InfoPublicTenantResolver`, ADR-008 `Acceptée` ; PR #228 mergée (12c5525), déployé en QUA.
- [`003_remediation_sonar.plan.md`](./003_remediation_sonar.plan.md) — 🏁 **Clôturé (Phases A-E complétées, 2026-07-21)**. Remédiation 314 issues SonarCloud OPEN (`vzwingma_gestion-budget-serverless`) → 0 issue réelle traitable restante. Phase A (blocker + majeurs `MongoMigrationRunner.java`) ✅ 8/9 issues (S125 introuvable). Phase B (S8688 `.now()` UTC, 18 issues, [`docs/adr/004-clock-injection-convention.md`](../../docs/adr/004-clock-injection-convention.md)) ✅ 18/18, T B.1 `communs` + T B.2 `operations`/`utilisateurs`, vigilance clonage mois suivant validée QALvin. Phase C (S8924 imports statiques Mockito, mécanique) ✅ 267/267 en 4 lots. Phase D (reliquats S7467/S6213/S5778/S8700) ✅ ~17 issues. Phase E (2 reliquats post-merge scan PR#202) ✅ S5778 régression + S7467/bugfix logique réel `BudgetService.java` (propagation `DataNotFoundException`), conflit de merge Phase D/Phase E résolu manuellement, `operations` 92/92 + `utilisateurs` 36/36 verts, poussé branche `fix/sonar-phase-e` commit `a3ecbe6` (PR à ouvrir/merger par l'utilisateur pour scan Sonar final). Gates #2/#3 obtenues toutes phases. **3 points de suivi résiduel documentés en clôture** : (1) 4 issues hors-scope (S2259 x2, S101, S2143) suivies séparément via tâche spawnée `task_c58e6b55`, non traitée à date ; (2) 5 issues dette acceptée ADR-004 (S6813 x3 + S107 x2) à marquer "Won't Fix" par l'utilisateur ; (3) validation Mongo réelle `TestMigrationRepository`/`TestMigrationRepositoryPersistence` toujours différée (voir section "Action de clôture différée" du plan, non résolue).
- [`001_modernisation_stack.plan.md`](./001_modernisation_stack.plan.md) — 🏁 **Clôturé (Gate #4, 2026-07-08)**. Phases 1-7 complétées (ADR-001/002/003, upgrade Quarkus 3.37.1, migrations Mongo, tuning infra SAM/CI, Java 25 + Mandrel 25 sur les 5 modules) ; Phase 8 partiellement complétée (T8.2 ✅, T8.1 clôturée le 2026-11-29 par le plan 004 / ADR-010 : #55278 corrigé en Quarkus 3.37.2, propriété `false` conservée explicitement). QUA et PROD déployés et fonctionnels (`master`).

---

## 📜 Plans historiques (`.github/plans/`, non migrés)

L'ancienne structure `.github/plans/` reste en place, inchangée, et contient les plans historiques suivants (non migrés vers `.claude/plans/`, conservés en parallèle) :

- [`001_revue_conformite_architecture_hexagonale.plan.md`](../../.github/plans/001_revue_conformite_architecture_hexagonale.plan.md) — ✅ Complété
- [`002_remediation_hexagonale.plan.md`](../../.github/plans/002_remediation_hexagonale.plan.md) — ✅ Complété

Index historique complet : [`.github/plans/README.md`](../../.github/plans/README.md).

---

## 🚀 Comment Créer un Nouveau Plan

1. **Créer le fichier plan** : `.claude/plans/<NO>_<nom>.plan.md`
   - Utiliser le numéro séquentiel suivant
   - Suivre le format défini dans [`.claude/PLANS.md`](../PLANS.md)

2. **Créer le dossier reporting** : `.claude/plans/<NO>_reports/`
   - Contiendra les rapports de phase complétées

3. **Soumettre pour validation** au 👤 Développeur humain

**Guide complet :** 📖 [`.claude/PLANS.md`](../PLANS.md)

---

## 📚 Documentation Associée

- **Guide complet des Plans d'Action** : [`.claude/PLANS.md`](../PLANS.md)
- **Instructions agent MAINa (⚫)** : [`.claude/agents/Maina.agent.md`](../agents/Maina.agent.md)
- **Instructions agent ARCos (🟠)** : [`.claude/agents/Arcos.agent.md`](../agents/Arcos.agent.md)
- **Instructions agent DEVon (🔵)** : [`.claude/agents/Devon.agent.md`](../agents/Devon.agent.md)
- **Instructions agent QALvin (🟢)** : [`.claude/agents/Qalvin.agent.md`](../agents/Qalvin.agent.md)
- **Instructions agent DOCly (🟣)** : [`.claude/agents/Docly.agent.md`](../agents/Docly.agent.md)
- **Instructions Claude globales** : [`.claude/CLAUDE.md`](../CLAUDE.md)

---

## ✅ Checklist pour un Plan Bien Structuré

Avant de créer un nouveau plan, vérifier :

- [ ] Titre explicite et objectif global clair
- [ ] Phases bien séparées (3-6 phases généralement)
- [ ] Chaque phase a contexte, critères de réussite, tâches
- [ ] Chaque tâche est numérotée T<N>.<M> avec :
  - [ ] Verbe d'action + objet
  - [ ] Fichiers précis
  - [ ] Scope explicite
  - [ ] Critères d'acceptation mesurables
  - [ ] Agent assigné
- [ ] Dépendances explicites et diagramme
- [ ] Critères de succès globaux (5-7 items)
- [ ] Plan d'exécution avec triggers

---

## 🤝 Contribution aux Plans

Pour contribuer ou modifier un plan existant :

1. **Ne pas modifier le fichier plan après son lancement** — créer un nouveau plan pour les changements majeurs
2. **Documenter dans le rapport** : Tout changement de scope ou nouvelle tâche découverte
3. **Notifier l'équipe** : Si un bloqueur ou risque est identifié
4. **Mettre à jour ce README** : Refléter le statut actuel des phases

---

**Dernière mise à jour :** 2026-12-13 (plan 014 clôturé)
**Gestionnaire des Plans :** ⚫ MAINa & 👤 Développeur humain
