---
name: conventions-architect
description: "Conventions architecturales du projet gestion-budget-serverless pour 🟠 ARCos : couches, état, accès réseau, routage, bibliothèques autorisées, intégrations externes. Prioritaire sur le générique."
user-invocable: false
---

# Conventions projet — gestion-budget-serverless (architecture)

> Projet : `gestion-budget-serverless` — backend Quarkus/Java 25 multi-modules Maven, architecture hexagonale,
> Mutiny + MongoDB Panache, déployé en images natives sur AWS Lambda (SAM).

## Spécificités projet du harnais

Agents et skills génériques fournis par le plugin `prisme` ; ce qui suit les complète pour ce dépôt.

- **Emplacement des plans** : `.claude/plans/` (plans 001→014). Les skills et agents du plugin `prisme`
  (`plan-creation`, `plan-phase-execution`, `gate-protocol`, `adr-writing`) citent `docs/plans/` : partout, lire
  `.claude/plans/` (plan, `<NO>_reports/`, index `README.md`).
- **Knowledge graph** : invoquer le skill `prisme:graphify-usage` — lire `graphify-out/GRAPH_REPORT.md` (god nodes,
  cohésion, ponts) pour évaluer couplage et rayon d'impact de chaque option ; liens cités vérifiés en source.
- **Architecture** : invoquer le skill `prisme:archify-usage` — lire `module-graph.json` et violations de la dernière
  analyse sous `.archify/` ; chaque option annonce son effet sur les règles de couches. Proposer un diagramme
  `architecture`/`sequence` de la cible pour l'ADR (génération demandée à MAINa, pas de `Bash`).
- **God nodes** (graphe) : `BudgetMensuel`, `CompteBancaire`, `LigneOperation`, `BudgetService`, `CategorieOperations`,
  `SsCategorieOperations`, `Utilisateur`, et tout `communs` → rayon d'impact à évaluer avant de les toucher.
- **Couches Archify** (`.archify/analysis.config.json`, première couche correspondante gagne : `ports` avant `business`) :
  `ports` (`business/ports`) · `business` · `api` · `spi` · `config` · `utils` · `data` (communs) · `migrations` (communs) ·
  `transverse` (communs `contrats/`, `observabilite/`, `securite/`). Règles : `business` ↛ api/spi/config · `ports` ↛
  api/spi/config · `api` ↛ spi · `spi` ↛ api · `utils` ↛ api/spi · `data` ↛ api/spi/business/config · `transverse` ↛
  api/spi/business/config. Référence : **0 finding** depuis plan 012 / ADR-013 → toute nouvelle violation = régression.
  Modifier couches/règles = décision 👤 (+ ADR).
- **Connecteurs MCP** : pas d'usage par ARCos ; analyse sur preuves rapportées par MAINa, DEVon ou QALvin.

## Document d'architecture

Lire `docs/ARCHITECTURE.md` et les ADR `docs/adr/` (001→015). Clés : 002 migrations Mongo maison,
004 injection `Clock`, 005 authentification `quarkus-oidc`, 009 mutualisation `communs` + résilience inter-services,
011 verrou optimiste budgets, 012 gate e2e QUA avant PROD, 013 conformité hexagonale (ports sortants, noyau
transverse), 014 réserves budget, 015 contrat OpenAPI → types TS. Toute proposition reste cohérente avec l'existant.

## Conventions architecturales

- **Modules Maven** : `communs` (bibliothèque partagée, buildée et publiée en premier sur GitHub Packages) puis
  µServices indépendants `parametrages`, `utilisateurs`, `comptes`, `operations`.
- **Couches** (par µService) : `api/` (REST JAX-RS, `api/enums`, `api/override`) → `business/` (services
  `@ApplicationScoped`, `business/ports/`, `business/model/`) → `spi/` (adaptateurs Mongo Panache, clients REST
  inter-µServices) ; `config/` (OpenAPI, hints réflexion GraalVM), `utils/`.
- **Ports & adapters** : chaque couche dépend de la suivante via **interface** (`IXxxAppProvider`,
  `IXxxRepository`, `IXxxDistantPort`) ; injection CDI de l'interface, jamais de l'implémentation.
  `business/` ne dépend jamais de `spi/` ni de `api/`, ni de MicroProfile REST Client (ADR-013).
- **Noyau transverse** (`communs`, couche feuille, ADR-013) : `contrats/` (URLs inter-services), `observabilite/`
  (`MetricsLog`, `TraceAws`), `securite/` (`IJwtSecurityContext`, `JwtSecurityContext`, `EnTetesSecurite`) ;
  utilisable depuis toute couche, ne dépend d'aucune ; couche `transverse` dans `.archify/analysis.config.json`.
- **État partagé** : aucun état applicatif en mémoire (Lambda sans état) ; persistance MongoDB uniquement ;
  contexte de requête via `BusinessTraceContext` (style MDC, réinitialisé après chaque réponse).
- **Accès réseau / données** : Mongo via `spi/XxxDatabaseAdaptor` ; autre µService via port
  `business/ports/IXxxDistantPort` → adaptateur `spi/XxxServiceAdapter` → client REST `spi/IXxxRestClient`
  (JWT propagé par `RequestJWTHeaderFactory`) ; jamais d'appel direct depuis `api/`.
- **Réactif** : tout service et accès DB retourne `Uni<T>` / `Multi<T>` (Mutiny), jamais bloquant hors tests.
- **Routage / points d'entrée** : JAX-RS, rôles + exposition dans `api/enums/XxxAPIEnum.java`, chemins
  inter-services dans `communs/contrats/*Contrat` (source de vérité pour l'IHM) ; bases `/parametres/v2/`, `/utilisateurs/v2/`, `/comptes/v2/`, `/budgets/v2/`,
  `/budgets/v2/admin/` ; routes API Gateway/Lambda dans `communs/src/aws-deploy/` (SAM).
- **Sécurité** : `JwtSecurityFilter` (concrétisation d'`AbstractAPISecurityFilter`) **mutualisé dans `communs`**
  (Jandex), id_token Google validé par `quarkus-oidc` (ADR-005, ADR-009) ; OIDC injoignable/lent → 503
  (`OidcIndisponibleFailureHandler`, `OidcRequestTimeoutFilter`) ; `@RolesAllowed` avec constantes `*APIEnum` ;
  `X-Api-Key` validé par API Gateway. Ne pas recréer filtre/mappers d'exceptions/trace dans un module.
- **Contrat API** : schémas OpenAPI versionnés `docs/openapi/<module>.json` (ADR-015), check CI de dérive ;
  tests e2e Playwright `e2e-api/` sur QUA bloquants avant PROD (ADR-012).
- **Migrations Mongo** : mécanisme maison `communs/.../migrations/` (`MongoMigrationRunner`, `IMongoMigration`,
  `V<NNN><Description>` (V001 conserve son nom historique), idempotent, collection `_migrations`) — ADR-002.
- **Bibliothèques autorisées** : plateforme Quarkus (BOM), Mutiny, MongoDB Panache, Lombok, MicroProfile OpenAPI ;
  tests JUnit 5 / Mockito / REST Assured / JaCoCo. Toute dépendance doit rester compatible GraalVM native-image ;
  nouvelle dépendance structurante = ADR.

## Décisions d'architecture (ADR)

- Fichier `docs/adr/NNN-titre-court.md` pour chaque décision majeure : nouvelle dépendance structurante,
  changement de pattern réactif ou hexagonal, décision de sécurité, évolution majeure du modèle MongoDB,
  évolution du template SAM.
- ARCos prépare le contenu ; 🟣 DOCly rédige le fichier (skill `adr-writing`).

## Intégrations externes

- **IHM `gestion-budget-ihm`** (React/TS) : contrat (URL, paramètres, codes retour) défini avec l'architecte IHM
  **avant** implémentation ; toute évolution de modèle → vérifier l'impact côté IHM.
- **Google OIDC** (JWT/JWKS), **MongoDB** (Atlas/local), **AWS** Lambda + API Gateway (SAM).
- Configuration : commune `communs/src/main/resources/META-INF/microprofile-config.properties` + un
  `<module>/src/main/resources/application.properties` par module (profils `%dev`/`%prod`, ADR-009) ; variables d'environnement
  `QUARKUS_MONGODB_CONNECTION_STRING`, `QUARKUS_MONGODB_DATABASE` ; paramètres SAM (`Parameters`,
  `--parameter-overrides`, `NoEcho` pour secrets) dans `communs/src/aws-deploy/sam.native.template.yaml`.

## Handoff vers ⚫ MAINa

ARCos ne crée ni tâches ni plan. Il livre : analyse comparative (≥ 2 options) + recommandation, puis
découpage **candidat** par module Maven (tâches logiques + dépendances, `communs` en premier + effort) comme
entrée du Plan d'Action.
