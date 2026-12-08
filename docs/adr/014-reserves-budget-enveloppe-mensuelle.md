# ADR 014 — Réserves de budget : enveloppe mensuelle par sous-catégorie

**Date :** 2026-12-08
**Statut :** Proposée
**Décideurs :** 🟠 ARCos + 👤 Développeur humain

---

## Contexte

Issue #215 : gérer des réserves (Courses, Carburant…) avec décompte automatique. Aujourd'hui, une opération mensuelle manuelle (« Courses - Prévision (300€) ») est ajustée à la main. La réserve doit alimenter la projection du solde de fin de mois et se décompter avec les opérations **réalisées** de sa sous-catégorie. Dépassement autorisé (restant négatif).

## Décision (proposée, à confirmer au Gate #0)

**Nous proposons de** modéliser la réserve comme une `LigneOperation` portant un sous-objet optionnel `reserve`, reconduite au mois suivant, avec un `restant` **calculé à la lecture** (jamais stocké) à partir des opérations réalisées de la même sous-catégorie.

## Alternatives considérées

### Option A : ligne d'opération marquée ✅ (recommandée)
- **Avantages** : peu de changements, aligné sur le geste actuel, reconduction via le clonage existant, pas de nouvelle collection ni d'appel inter-service, contrat rétrocompatible.
- **Inconvénients** : réajustement mensuel porté par la ligne du budget.

### Option B : définition de réserve par compte, instanciée chaque mois
- **Avantages** : réajustement central, historique.
- **Inconvénients** : nouveau modèle, API et synchronisation ; plus de surface de panne.

### Option C : calcul uniquement côté IHM
- **Avantages** : aucun changement backend.
- **Inconvénients** : projection de solde incohérente avec l'API, logique dupliquée.

## Conséquences

- Champ `reserve` à copier dans `cloneOperationToMoisSuivant`.
- Règle de projection à figer avec exemples chiffrés (éviter le double comptage).
- Contrat API étendu de façon optionnelle ; plan IHM 016 associé.
- Écritures soumises au verrou optimiste (ADR-011).

## Références
Plan 013 ; issue #215 ; ADR-011.
