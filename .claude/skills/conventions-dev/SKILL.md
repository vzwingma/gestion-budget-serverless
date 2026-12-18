---
name: conventions-dev
description: "Conventions de développement du projet gestion-budget-serverless pour 🔵 DEVon : stack et versions, structure, conventions de code, accès réseau, modèles, commandes de vérification. Prioritaire sur le générique."
user-invocable: false
---

# Conventions projet — gestion-budget-serverless (développement)

> Projet : `gestion-budget-serverless` — backend Quarkus/Java 25 multi-modules Maven, architecture hexagonale,
> Mutiny + MongoDB Panache, déployé en images natives sur AWS Lambda (SAM).

## Spécificités projet du harnais

Agents et skills génériques fournis par le plugin `prisme` ; ce qui suit les complète pour ce dépôt.

- **Emplacement des plans** : `.claude/plans/` (plans 001→014). Les skills et agents du plugin `prisme`
  (`plan-creation`, `plan-phase-execution`, `gate-protocol`, `adr-writing`) citent `docs/plans/` : partout, lire
  `.claude/plans/` (plan, `<NO>_reports/`, index `README.md`).
- **Knowledge graph** : invoquer le skill `prisme:graphify-usage` — avant de toucher un god node (liste : `conventions-architect`) ou `communs`,
  `graphify explain` / `graphify path` pour lister appelants et modules impactés ; impacts hors périmètre → `handoff`.
- **Architecture** : invoquer le skill `prisme:archify-usage` — après implémentation, relancer `code-analysis` → **zéro
  nouvelle** violation `architecture/boundary` ni cycle ; `counts` avant/après dans le `handoff`. Jamais masquer
  une violation dans la config.
- **Connecteurs MCP** (AWS, MongoDB Atlas, SonarCloud) : `CLAUDE.md` § « Connecteurs MCP » — QUA seule, PROD exclue,
  lecture seule sauf autorisation expresse du 👤.
  Diagnostic ponctuel (logs Lambda QUA, données Atlas QUA) ; anomalie → `handoff` à MAINa pour issue.

## Stack technique

- **Java 25** (`maven.compiler.release`, `pom.xml`) — build natif **Mandrel 25** (ADR-003)
- **Quarkus** — version = `quarkus.platform.version` du `pom.xml` racine (pilotée par Renovate : **ne pas la
  recopier** ailleurs, voir AP 002) ; **Mutiny** réactif, **MongoDB Panache** (pattern repository)
- **CDI** uniquement (`@Inject`, `@ApplicationScoped`, `@RequestScoped`) — aucune annotation Spring
- **JAX-RS** (`jakarta.ws.rs`) + **OpenAPI** (`org.eclipse.microprofile.openapi.annotations`)
- **Lombok** (`lombok.version`, pom racine) — déclaré en `annotationProcessorPaths` du `maven-compiler-plugin` (ADR-003)
- **Sécurité** : id_token Google validé par `quarkus-oidc` (ADR-005) via `JwtSecurityFilter` mutualisé dans
  `communs` ; identité lue via `IJwtSecurityContext` — jamais de parsing manuel du jeton

## Commandes de vérification (preuves avant handoff)

```bash
mvn clean install -f communs/pom.xml   # communs d'abord (dépendance de tous les µServices)
mvn clean package                      # build tous modules (JVM)
mvn clean test -f <module>/pom.xml     # tests existants (non-régression) du module touché
mvn clean test -Pci-sans-mongo -f <module>/pom.xml   # idem sans Docker/MongoDB (profil CI)
```

Pas de lint/format configuré (ni Checkstyle ni Spotless) : qualité contrôlée par SonarCloud (`mvn verify -Psonar`).

## Structure et nommage

- Code source : µServices `<module>/src/main/java/io/github/vzwingma/finances/budget/serverless/services/<module>/`,
  `communs` `communs/src/main/java/io/github/vzwingma/finances/budget/services/communs/` ;
  organisation **par couche** : `api/` → `business/` (+ `business/ports/`, `business/model/`) → `spi/` ; `config/`, `utils/`
- Classes : `XxxResource` (REST), `XxxService` (métier), `IXxxAppProvider` / `IXxxRepository` (ports),
  `XxxDatabaseAdaptor` (Mongo), `IXxxDistantPort` (port sortant), `XxxServiceAdapter` (adaptateur), `IXxxRestClient` (client REST inter-µService), `XxxAPIEnum` (rôles + chemins ; chemins inter-services : `communs/contrats`)
- Identifiants : camelCase, libellés métier en français (`chargeCompte`, `idCompte`)

## Conventions de code

- Ports (`business/ports/`) purs : aucune référence à `io.quarkus.mongodb`, `org.bson`, `com.mongodb`
  (vérifié par `PortsPursArchitectureTest` dans chaque module).
- Déclarer la méthode dans l'**interface de port** (`business/ports/`) d'abord, puis l'implémenter ; injecter
  toujours l'interface, jamais l'implémentation.
- Réactif : `Uni<T>` / `Multi<T>` partout ; jamais `.await().indefinitely()` hors tests ; `.invoke()` pour les
  effets de bord (logs), `.map()` pour les transformations.
- Gestion d'erreurs : exceptions typées de `communs/utils/exceptions/` (`DataNotFoundException`,
  `BadParametersException`, `CompteClosedException`, `UserNotAuthorizedException`…) propagées dans le `Uni`.
- Entrées : path params sanitisés `idParam.replaceAll(SecurityUtils.ESCAPE_INPUT_REGEX, "_")` ; traçage via
  `BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.XXX, valeur)`.
- Accès données : via `IXxxRepository` (`spi/XxxDatabaseAdaptor`) ; autre µService : via `IXxxDistantPort`
  (`business/ports/`) → `spi/XxxServiceAdapter` → `spi/IXxxRestClient` (annotations @Retry/@CacheResult sur le client REST uniquement), jamais d'appel direct.
- Modèles : `business/model/` (partagés : `communs/.../data/model/`) ; codecs Panache dans `spi/codecs/` (ex. `communs/.../spi/codecs/ComptePanacheCodec`).
- Constantes : rôles dans `api/enums/XxxAPIEnum`, chemins inter-services dans `communs/contrats/*Contrat` ; clés de trace dans `BusinessTraceContextKeyEnum`.
- Dates : injecter `Clock` (ADR-004), jamais `.now()` direct.
- Ajout de champ dans `LigneOperation.Categorie` / `SsCategorie` → l'ajouter aussi dans
  `BudgetDataUtils.cloneOperationToMoisSuivant()`.
- Migration Mongo : classe `V<NNN><Description>` implémentant `IMongoMigration` dans
  `communs/.../migrations/scripts/`, idempotente (ADR-002). V001 conserve son nom historique ; `version()` reste inchangée.
- Jamais d'URL, clé ou secret en dur : variables d'environnement (`application.properties` profils `%dev`/`%prod`, paramètres SAM).
- DTO / endpoint modifié → régénérer `docs/openapi/<module>.json` (`mvn package -f <module>/pom.xml` puis
  `jq -S 'del(.info.version)' <module>/target/openapi/openapi.json > docs/openapi/<module>.json`, ADR-015) ;
  sinon check CI « Contrôle de dérive » KO.

```java
@Path(ComptesAPIEnum.COMPTES_BASE)
public class ComptesResource extends AbstractAPIInterceptors {
    @Inject IComptesAppProvider services;

    @GET
    @RolesAllowed({ComptesAPIEnum.COMPTES_ROLE})
    @Operation(description = "...")
    public Uni<List<CompteBancaire>> getComptes() { ... }
}
```

## Ce que DEVon ne fait PAS

- Modifier les fichiers de test `<module>/src/test/**` (`Test*.java`, `*Test.java`) — rôle 🟢 QALvin.
- Mettre à jour `README.md`, `docs/` ou les instructions d'agents (rôle 🟣 DOCly).
- Introduire une dépendance, une interface de port structurante ou un nouveau pattern sans tâche 🟠 ARCos dans le Plan d'Action.
