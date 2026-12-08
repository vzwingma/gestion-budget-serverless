# Plan d'Action 013 — Réserves de budget (issue #215), volet backend

**Date création :** 2026-12-08
**Statut :** 🏁 Clos (Gate #4 GO, 2026-12-08) — PR #274, #275, #276
**Porteur :** ⚫ MAINa
**Origine :** issue #215 « intégrer la notion de réserve (avec maj auto du décompte) ».
**Plan jumeau IHM :** `gestion-budget-ihm/.claude/plans/016_reserves_budget.plan.md`
**ADR :** [`docs/adr/014-reserves-budget-enveloppe-mensuelle.md`](../../docs/adr/014-reserves-budget-enveloppe-mensuelle.md) (`Acceptée`, Gate #1)

---

## 🎯 Besoin (cadrage 👤, 2026-12-08, complété après Gate #0)

- Une **réserve** est une **enveloppe mensuelle rattachée à une sous-catégorie**, une seule par sous-catégorie et par mois. Périmètre initial (configuration, pas toutes les catégories) :
  - « Alimentation & Restau » / « Supermarché / Epicerie »
  - « Transport » / « Carburant »
  - « Transport » / « Recharge »
- Elle se crée et se modifie **comme une opération normale** (libellé, montant de réserve) ; le **restant est calculé par l'API**.
- Elle **n'a pas d'états** (ni « à valider », « validé », « à reporter ») et **ne peut pas en changer** ; elle est comptée dans les soldes de fin de mois **comme une opération prévue**.
- **Règle de solde (à valider)** : solde de fin de mois = Σ opérations réalisées de la sous-catégorie + Σ opérations prévues de la sous-catégorie (comportement actuel) + montant de réserve restant.
- Si Σ (réalisées + prévues) de la sous-catégorie **dépasse** le montant de la réserve, la réserve est **affichée à 0** (pas de restant négatif) et une **alerte** de dépassement est levée. Aucun blocage de saisie.
- **Reconduction** : montant du mois précédent repris tel quel.
- Aujourd'hui : opération mensuelle manuelle « Courses - Prévision (300€) » décrémentée à la main ; la réserve la remplace.

> ✅ Règle validée par le 👤 (2026-12-08, exemples chiffrés confirmés). Rappel : prise littéralement, « opérations + montant de la réserve » double compterait la dépense (réserve 300 + dépenses 120 = 420). Interprétation retenue : contribution de la réserve = `restant = max(0, réserve − Σ(réalisées + prévues))`, donc solde = Σ opérations + `restant` ; la prévision totale de la sous-catégorie vaut ainsi `max(réserve, Σ opérations)`.

Exemples chiffrés (réserve 300) : dépenses 0 → restant 300, prévision 300 ; dépenses 120 → restant 180, prévision 300 ; dépenses 350 → restant 0, prévision 350, alerte.

## 🔎 Impact backend (état des lieux)

- Module `operations` : `BudgetMensuel` (collection `budgets`) contient les `LigneOperation` (catégorie, `SsCategorie`, `valeur`, `etat`, `mensualite`, `autresInfos`). Calcul des totaux / soldes dans `BudgetMensuel`.
- Reconduction au mois suivant : `BudgetDataUtils.cloneOperationToMoisSuivant` (⚠️ tout nouveau champ de `LigneOperation` doit y être copié, cf. CLAUDE.md).
- Écritures budget protégées par verrou optimiste (ADR-011) : la réserve doit s'y conformer.
- Contrat consommé par l'IHM : toute évolution de modèle exige le plan jumeau IHM 016.

## 🧭 Options à comparer (🟠 ARCos, Gate #0)

| | Option | Idée | Pour | Contre |
|---|---|---|---|---|
| A | **Réserve = `LigneOperation` marquée** (sous-objet optionnel `reserve` ou état dédié non modifiable) | La ligne « prévision » existante devient une vraie réserve ; reconduite par le clonage mensuel ; `restant` calculé à la lecture et exposé dans le budget | Migration minimale, conforme au geste actuel, pas de nouvelle collection, projection déjà branchée sur les lignes | Réserve non « définie » hors budget : réajustement = modifier la ligne chaque mois |
| B | **Définition de réserve par compte** (collection/API `reserves` dans `comptes` ou `parametrages`), instanciée chaque mois | Montant par défaut réutilisé, historique clair | Réajustement central | Nouveau modèle + nouvel appel inter-service + synchro avec le budget : plus lourd |
| C | **Calcul 100 % IHM** | Aucun changement backend | Rapide | Projection de solde fausse côté API, logique dupliquée, hors règle de calcul des totaux |

**Recommandation initiale : A**, évolutive vers B si le réajustement mensuel devient pénible (à confirmer par ARCos au Gate #0).

## ❓ Points ouverts (à trancher au Gate #0 / dans l'ADR)

1. ~~Règle de solde~~ : validée.
2. ~~Périmètre~~ : décidé — sous-catégories autorisées **configurées en base uniquement** (collection de paramétrage, pas d'écran), initialisées avec les 3 sous-catégories.
3. **Représentation de l'absence d'état** : recommandation = sous-objet `reserve` + état figé `PREVUE` (comparaison dans l'ADR-014 : avantages/inconvénients de l'état dédié `RESERVE`). À confirmer par le 👤.
4. **Unicité** : contrôle d'une seule réserve par sous-catégorie et par mois à l'écriture (erreur typée si doublon).
5. **Exclusion** : la ligne réserve n'est jamais comptée dans sa propre consommation.

Tranché par le 👤 : reconduction à l'identique ; unicité par sous-catégorie et par mois ; restant calculé par l'API ; dépassement sans blocage.

---

## Phase 0 — Analyse et décision (🟠 ARCos) → **Gate #0**
- T0.1 Consulter graphify / Archify (impact sur `BudgetMensuel`, `BudgetDataUtils`, totaux).
- T0.2 Comparer A/B/C avec règle de projection chiffrée ; recommandation.
- **Livrable :** note d'options + contenu ADR-014. **Preuves :** extraits de code du calcul des totaux.

## Phase 1 — Plan + ADR → **Gate #1**
- T1.1 Figer le plan (ce fichier) selon la décision Gate #0 ; ADR-014 `Proposée` → `Acceptée` au GO.
- T1.2 Valider le contrat d'API avec le plan IHM 016 (champs `reserve`, `restant`, `alerte`).

## Phase 2 — Implémentation (🔵 DEVon) → **Gate #2**
(Hypothèse option A, à ajuster.)
- T2.1 Modèle : sous-objet `reserve` optionnel sur `LigneOperation` (+ `@Schema`/OpenAPI, champs compatibles ascendants : absent = opération normale, aucune migration Mongo bloquante).
- T2.2 Calcul à la lecture : consommation = Σ opérations **réalisées + prévues** de la même sous-catégorie hors ligne réserve ; `restant = max(0, réserve − consommation)` ; exposer `restant` et indicateur de dépassement dans la réponse budget.
- T2.3 Intégrer la règle de projection dans le calcul des totaux de `BudgetMensuel`.
- T2.4 `cloneOperationToMoisSuivant` : copier `reserve` à l'identique (montant repris).
- T2.6 Paramétrage des sous-catégories autorisées en base (collection/documents, migration d'init avec les 3 sous-catégories ; aucun écran).
- T2.7 Seuil de pré-alerte (80 % par défaut) exposé par l'API (`alerte` : NONE / PRE_ALERTE / DEPASSEMENT).
- T2.5 Validation d'entrée (sanitation, montant, unicité par sous-catégorie/mois, sous-catégories autorisées) ; refus de tout changement d'état de la réserve ; dépassement jamais bloquant.
- **Preuves :** `mvn clean test -f operations/pom.xml`, revue code + sécurité, contrat OpenAPI.

## Phase 3 — Tests (🟢 QALvin) → **Gate #3**
- Nominal : consommation par opérations réalisées et prévues ; restant ; solde de fin de mois (exemples chiffrés ci-dessus).
- Erreurs : montant invalide, sous-catégorie non autorisée ou absente, doublon de réserve, tentative de changement d'état.
- Limites : dépassement (restant plafonné à 0 + alerte), réserve à 0, consommation exactement égale, opération sans sous-catégorie (cf. plan 008), changement d'état réalisée ↔ prévue, mois suivant (clonage), concurrence (ADR-011).
- Couverture ≥ 80 %, aucune régression.

## Phase 4 — Documentation (🟣 DOCly) → **Gate #4 (clôture)**
- `docs/ARCHITECTURE.md`, ADR-014 `Acceptée`, README, index plans, mise à jour CLAUDE.md (vigilance clonage), wiki si utilisé.

## ⚠️ Risques
- Double comptage dans la projection (mitigé par exemples chiffrés en ADR + tests).
- Régression du clonage mois suivant (champ oublié).
- Rupture de contrat IHM (mitigé : champs optionnels, déploiement backend avant IHM).
- Ordre de déploiement : backend → QUA (gate e2e plan 009) → IHM.

## 📒 Journal des gates
| Gate | Date | Décision 👤 | Notes |
|---|---|---|---|
| #0 | 2026-12-08 | GO | Option A (réserve = ligne d'opération + sous-objet `reserve`, état figé « prévue »), règle de solde validée, config en base, pré-alerte 80 % |
| #1 | 2026-12-08 | GO | Plan validé ; implémentation non démarrée (en attente du lancement explicite de la Phase 2) |
| #2 | 2026-12-08 | GO | Rapport : `013_reports/PHASE_2_implementation.md` ; 👤 a valorisé `reserveAutorisee` en base |
| #3 | 2026-12-08 | GO | Rapport : `013_reports/PHASE_3_tests.md` |
| #4 | 2026-12-08 | GO (clôture) | Doc : ARCHITECTURE, CLAUDE.md, ADR-014. Correctifs : #275 (NPE Sonar), #276 (`reserveAutorisee` non exposé par `cloneSsCategorie`). Contrôle visuel QUA OK |
