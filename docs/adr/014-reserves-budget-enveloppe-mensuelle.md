# ADR 014 — Réserves de budget : enveloppe mensuelle par sous-catégorie

**Date :** 2026-12-08
**Statut :** Acceptée (Gate #1, 2026-12-08)
**Décideurs :** 🟠 ARCos + 👤 Développeur humain

---

## Contexte

Issue #215 : gérer des réserves (Courses, Carburant…) avec décompte automatique. Aujourd'hui, une opération mensuelle manuelle (« Courses - Prévision (300€) ») est ajustée à la main. La réserve doit alimenter la projection du solde de fin de mois et se décompter avec les opérations **réalisées et prévues** de sa sous-catégorie. Une seule réserve par sous-catégorie et par mois, sans changement d'état possible, comptée comme une opération prévue dans les soldes. Dépassement autorisé : restant affiché à 0 avec alerte. Périmètre initial : Supermarché / Epicerie, Carburant, Recharge.

## Décision (proposée, à confirmer au Gate #0)

**Nous proposons de** modéliser la réserve comme une `LigneOperation` portant un sous-objet optionnel `reserve`, reconduite au mois suivant, avec un `restant` **calculé à la lecture** (jamais stocké) à partir des opérations réalisées et prévues de la même sous-catégorie : `restant = max(0, réserve − Σ opérations)`, solde = Σ opérations + `restant` (la prévision de la sous-catégorie vaut `max(réserve, Σ opérations)`, sans double comptage).

## Alternatives considérées

### Option A : ligne d'opération marquée ✅ (retenue au Gate #0, 2026-12-08)
- **Avantages** : peu de changements, aligné sur le geste actuel, reconduction via le clonage existant, pas de nouvelle collection ni d'appel inter-service, contrat rétrocompatible.
- **Inconvénients** : réajustement mensuel porté par la ligne du budget.

### Option B : définition de réserve par compte, instanciée chaque mois
- **Avantages** : réajustement central, historique.
- **Inconvénients** : nouveau modèle, API et synchronisation ; plus de surface de panne.

### Option C : calcul uniquement côté IHM
- **Avantages** : aucun changement backend.
- **Inconvénients** : projection de solde incohérente avec l'API, logique dupliquée.

## Représentation de l'absence d'état

| | Sous-objet `reserve` + état figé `PREVUE` ✅ (recommandé) | État dédié `RESERVE` |
|---|---|---|
| Totaux / soldes | Réserve déjà traitée comme prévue par le code existant | Tous les `switch`/filtres sur l'état à adapter (backend et IHM) |
| Compatibilité IHM ancienne | Dégradation douce (vue comme opération prévue) | Valeur d'enum inconnue : risque d'erreur de désérialisation ou d'affichage |
| Blocage des changements d'état | Garde à ajouter (refus 4xx) | Naturel via machine d'états, mais à coder aussi |
| Filtrage et affichage spécial | Test `reserve != null` | Test sur l'état, plus direct |
| Pollution du modèle | Un champ optionnel | Mélange état métier et type de ligne |

## Autres décisions (👤, 2026-12-08)

- Règle de solde validée : `restant = max(0, réserve − Σ(réalisées + prévues))`, solde = Σ opérations + restant.
- Sous-catégories autorisées **configurées en base**, sans écran.
- **Pré-alerte** à 80 % en plus de l'alerte de dépassement (`alerte` calculée par l'API).

## Conséquences

- Champ `reserve` à copier dans `cloneOperationToMoisSuivant`.
- Règle de solde à confirmer par le 👤 (exemples chiffrés dans le plan 013) ; absence d'état à modéliser (état dédié ou sous-objet figé) ; liste des sous-catégories autorisées configurable.
- Contrat API étendu de façon optionnelle ; plan IHM 016 associé.
- Écritures soumises au verrou optimiste (ADR-011).

## Mise en œuvre

Livrée par le plan 013 (phases 2 et 3, 2026-12-08) : `ReserveUtils`, `LigneOperation.Reserve`, `ReserveAlerteEnum`, `SsCategorieOperations.reserveAutorisee`. Documentation : `docs/ARCHITECTURE.md` § Réserves mensuelles.

## Complément du 2026-12-30 : réserves périodiques

Une réserve peut être trimestrielle, semestrielle ou annuelle (ex. impôts de janvier). Elle suit alors le cycle des opérations périodiques : « planifiée » hors échéance, « prévue » le mois de l'échéance. Le montant non consommé est abandonné à la clôture, comme pour une réserve mensuelle. Les réserves ponctuelles et mensuelles restent reconduites chaque mois.

Correction associée : à l'ouverture d'un mois, une réserve ponctuelle était recopiée deux fois (comme opération reportée, puis comme réserve).

## Références
Plan 013 ; issue #215 ; ADR-011.
