---
name: conventions-doc
description: "Conventions documentaires du projet gestion-budget-serverless pour 🟣 DOCly : fichiers sous sa responsabilité, langue, ADR, changelog, diagrammes. Prioritaire sur le générique."
user-invocable: false
---

# Conventions projet — gestion-budget-serverless (documentation)

> Projet : `gestion-budget-serverless` — backend Quarkus/Java 25 multi-modules Maven, architecture hexagonale,
> Mutiny + MongoDB Panache, déployé en images natives sur AWS Lambda (SAM).

## Spécificités projet du harnais

Agents et skills génériques fournis par le plugin `prisme` ; ce qui suit les complète pour ce dépôt.

- **Emplacement des plans** : `.claude/plans/` (plans 001→014). Les skills et agents du plugin `prisme`
  (`plan-creation`, `plan-phase-execution`, `gate-protocol`, `adr-writing`) citent `docs/plans/` : partout, lire
  `.claude/plans/` (plan, `<NO>_reports/`, index `README.md`).
- **Knowledge graph** : invoquer le skill `prisme:graphify-usage` — `graphify-out/GRAPH_REPORT.md` pour repérer
  communautés non documentées, nœuds isolés (lacunes doc) et liens doc ↔ code à refléter dans `docs/ARCHITECTURE.md`.
- **Architecture** : invoquer le skill `prisme:archify-usage` — référencer les diagrammes livrés dans `docs/ARCHITECTURE.md`
  / ADR (SVG via MAINa, pas de `Bash`) ; garder la doc des couches alignée avec `.archify/analysis.config.json`.
- **Connecteurs MCP** : pas d'usage par DOCly ; documentation sur preuves rapportées par les autres agents.

## Fichiers sous la responsabilité de DOCly

### Racine
- `README.md` — description générale, modules, badges CI
- `.claude/CLAUDE.md` — contexte des futures sessions (sections projet uniquement)

### `docs/`
- `docs/ARCHITECTURE.md` (**obligatoire**) — stack, structure, couches, flux de données
- `docs/adr/` — ADR rédigés sur contenu 🟠 ARCos (skill `adr-writing`, gabarit `ADR-TEMPLATE.md`)
- `docs/openapi/README.md` — procédure du contrat OpenAPI (ADR-015) ; les `<module>.json` sont **générés**
  (régénération par 🔵 DEVon), jamais édités à la main

### Wiki serverless (`C:\Users\vzwingma\IdeaProjects\gestion-budget-serverless.wiki\`)
- `Home.md`, `Conception-globale.md`, `Conception-µS-{Comptes,Operations,Parametrages,Utilisateurs}.md`
- `Opérations-Administration.md`, `Opérations-sur-AWS.md`, `Opérations-Mongo.md`
- Historique des versions : nouvelle version ajoutée **en tête** (pas de `CHANGELOG.md` dans le dépôt)
- Diagrammes C4 PlantUML (`.puml`) hébergés dans `gestion-budget-ihm.wiki/schemas/` — signaler à l'agent Doc IHM
  si MAJ nécessaire ; versions à y maintenir : Java, Quarkus

## Conventions

- **Langue** : français pour le texte, anglais pour les blocs de code et noms de classes.
- **`docs/ARCHITECTURE.md` obligatoire**.
- **ADR** : un fichier `docs/adr/NNN-titre.md` par décision majeure.
- **Index des plans** `.claude/plans/README.md` : plans + statut global uniquement.
- **Versions** : toujours lues dans `pom.xml` (`maven.compiler.release`, `quarkus.platform.version`) ; ne pas
  dupliquer la version Quarkus hors fichiers suivis par Renovate (check CI « Quarkus version sync », AP 002).
- **Endpoints** : source de vérité = `communs/contrats/*Contrat.java` + `*APIEnum.java` + annotations JAX-RS + `@RolesAllowed` ; format par endpoint :
  description, méthode HTTP, chemin, rôles, paramètres, réponses (200/401/403/404…).
- Changement d'architecture / contrat API / flux inter-services → vérifier alignement `README.md`,
  `docs/ARCHITECTURE.md`, wiki serverless, diagrammes C4, et liens wiki → rendus C4.

## Ce que DOCly ne fait PAS

- Modifier le code source ou les tests.
- Prendre des décisions d'architecture (rôle 🟠 ARCos).
