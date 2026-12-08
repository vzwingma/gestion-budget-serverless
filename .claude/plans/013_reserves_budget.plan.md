# Plan d'Action 013 — Réserves de budget (issue #215), volet backend

**Date création :** 2026-12-08
**Statut :** 📝 Proposé — en attente Gate #0 (choix de solution) puis Gate #1 (validation du plan)
**Porteur :** ⚫ MAINa
**Origine :** issue #215 « intégrer la notion de réserve (avec maj auto du décompte) ».
**Plan jumeau IHM :** `gestion-budget-ihm/.claude/plans/016_reserves_budget.plan.md`
**ADR :** [`docs/adr/014-reserves-budget-enveloppe-mensuelle.md`](../../docs/adr/014-reserves-budget-enveloppe-mensuelle.md) (`Proposée`)

---

## 🎯 Besoin (cadrage 👤, 2026-12-08)

- Une **réserve** est une **enveloppe mensuelle rattachée à une sous-catégorie** (ex. Courses 300 €, Carburant).
- Au début du mois elle est initialisée à l'état **« à valider »** (montant prévu) : elle alimente la **projection du solde de fin de mois**.
- Le **décompte est automatique** : seules les opérations **réalisées** de la sous-catégorie consomment la réserve. Calcul **à la lecture** si c'est le plus pertinent.
- Indicateurs attendus : **restant / prévu** et **alerte** de dépassement. Dépassement **autorisé** (restant négatif, jamais de blocage).
- Aujourd'hui : opération mensuelle manuelle « Courses - Prévision (300€) » décrémentée à la main. La réserve doit remplacer ce geste.
- Réajustement possible chaque mois ; porteur (budget mensuel vs définition par compte) **à trancher à la conception**.

## 🔎 Impact backend (état des lieux)

- Module `operations` : `BudgetMensuel` (collection `budgets`) contient les `LigneOperation` (catégorie, `SsCategorie`, `valeur`, `etat`, `mensualite`, `autresInfos`). Calcul des totaux / soldes dans `BudgetMensuel`.
- Reconduction au mois suivant : `BudgetDataUtils.cloneOperationToMoisSuivant` (⚠️ tout nouveau champ de `LigneOperation` doit y être copié, cf. CLAUDE.md).
- Écritures budget protégées par verrou optimiste (ADR-011) : la réserve doit s'y conformer.
- Contrat consommé par l'IHM : toute évolution de modèle exige le plan jumeau IHM 016.

## 🧭 Options à comparer (🟠 ARCos, Gate #0)

| | Option | Idée | Pour | Contre |
|---|---|---|---|---|
| A | **Réserve = `LigneOperation` marquée** (nouveau sous-objet optionnel `reserve`, état « prévue/à valider ») | La ligne « prévision » existante devient une vraie réserve ; reconduite par le clonage mensuel ; `restant` calculé à la lecture et exposé dans le budget | Migration minimale, conforme au geste actuel, pas de nouvelle collection, projection déjà branchée sur les lignes | Réserve non « définie » hors budget : réajustement = modifier la ligne chaque mois |
| B | **Définition de réserve par compte** (collection/API `reserves` dans `comptes` ou `parametrages`), instanciée chaque mois | Montant par défaut réutilisé, historique clair | Réajustement central | Nouveau modèle + nouvel appel inter-service + synchro avec le budget : plus lourd |
| C | **Calcul 100 % IHM** | Aucun changement backend | Rapide | Projection de solde fausse côté API, logique dupliquée, hors règle de calcul des totaux |

**Recommandation initiale : A**, évolutive vers B si le réajustement mensuel devient pénible (à confirmer par ARCos au Gate #0).

## ❓ Points ouverts (à trancher au Gate #0 / dans l'ADR)

1. **Règle de projection** : contribution de la réserve au solde projeté = `max(restant, 0)` en plus du réalisé (pas de double comptage), puis négatif si dépassement ? À valider avec des exemples chiffrés.
2. **Clé de rattachement** : sous-catégorie seule, ou catégorie parente possible ?
3. **Reconduction** : montant du mois précédent repris tel quel ou remis à l'état « à valider » (recommandé : repris, état « à valider »).
4. **Unicité** : une seule réserve par sous-catégorie et par mois ?
5. **Statuts** : la ligne réserve elle-même ne doit pas être comptée dans sa propre consommation ni dans le réalisé.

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
- T2.2 Calcul à la lecture : consommation = Σ opérations **réalisées** de la même sous-catégorie hors ligne réserve ; exposer `restant` et indicateur de dépassement dans la réponse budget.
- T2.3 Intégrer la règle de projection dans le calcul des totaux de `BudgetMensuel`.
- T2.4 `cloneOperationToMoisSuivant` : copier `reserve` ; initialiser l'état « à valider » au mois suivant.
- T2.5 Validation d'entrée (sanitation, montant, unicité) ; dépassement jamais bloquant.
- **Preuves :** `mvn clean test -f operations/pom.xml`, revue code + sécurité, contrat OpenAPI.

## Phase 3 — Tests (🟢 QALvin) → **Gate #3**
- Nominal : consommation par opérations réalisées uniquement ; restant ; projection.
- Erreurs : montant invalide, sous-catégorie absente, doublon de réserve.
- Limites : dépassement (restant négatif), réserve à 0, opération sans sous-catégorie (cf. plan 008), changement d'état réalisée ↔ prévue, mois suivant (clonage), concurrence (ADR-011).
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
| #0 | — | — | — |
| #1 | — | — | — |
| #2 | — | — | — |
| #3 | — | — | — |
| #4 | — | — | — |
