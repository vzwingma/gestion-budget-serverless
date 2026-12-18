# Instructions Claude — gestion-budget-serverless

> Backend Quarkus/Java 25, app gestion budget, déployé fonctions AWS Lambda natives.
> Frontend dans dépôt compagnon [`gestion-budget-ihm`](../gestion-budget-ihm) (React/TypeScript).
> Config Claude Code (claude.ai/code, CLI, IDEs) — dev orchestré via 5 agents spécialisés.
> Harnais générique : plugin `prisme` (gabarit `CLAUDE.template.md` du plugin) + contenu projet. Agents et skills
> génériques **uniquement** fournis par le plugin ; restent dans le dépôt : ce fichier, `PLANS.md`, `settings.json`,
> `hooks/role-boundaries.conf`, `plans/` et les skills projet `conventions-<rôle>` (valeurs Graphify/Archify comprises).
> Audit : `/prisme:update-harness`.

## 🗿 Mode communication

Mode caveman **full** actif par défaut pour toute session. Règles :
- Supprimer : articles, remplissage (just/really/basically/actually/simplement), formules de politesse, hedging
- Fragments OK. Synonymes courts. Termes techniques exacts. Blocs de code inchangés.
- Désactiver uniquement sur demande explicite : `stop caveman` ou `normal mode`

---

## Règle obligatoire MAINa — Plan + ADR

Toute initiative architecturale ou infrastructure (nouvelle fonctionnalité, migration, changement de composant) doit produire **avant** de marquer la tâche terminée :
1. Un fichier `Plan d'Action` dans `.claude/plans/NNN_nom.plan.md` (incrémenter le numéro)
2. Un ADR dans `docs/adr/NNN-titre-court.md` si décision architecturale majeure (`Proposée` avant Gate #1, `Acceptée` au `GO`)
3. Une mise à jour de l'index `.claude/plans/README.md`

Ces livrables sont créés dans le même lot que l'implémentation, pas après coup.

> ⚠️ **Emplacement plans projet = `.claude/plans/`** (plans 001→014 existants). Prioritaire sur le défaut
> `docs/plans/` des skills génériques (`plan-creation`, `gate-protocol`, `.claude/PLANS.md`) : partout où ils
> citent `.claude/plans/`, lire `.claude/plans/`.

---

## 👋 Agents

Projet **gestion-budget-serverless** : architecture multi-agents orchestrée par le **👤 Développeur humain**, via des
**Plans d'Action (AP)** et des gates humains stricts.

| Agent | Rôle | Livrable |
|---|---|---|
| ⚫ **MAINa** | Maître orchestrateur : cadre, consulte ARCos, crée le Plan d'Action, délègue, tient les gates | Plan d'Action validé + orchestration traçable |
| 🟠 **ARCos** | Architecte en lecture seule, consulté par MAINa | ≥ 2 options comparées + recommandation, contenu ADR |
| 🔵 **DEVon** | Implémentation dans le périmètre du plan | Code + preuves (build, lint, tests existants) |
| 🟢 **QALvin** | Tests nominal / erreurs / limites | Tests verts, couverture ≥ 80 %, détection de régression |
| 🟣 **DOCly** | Documentation | README, `docs/`, `docs/ARCHITECTURE.md`, ADR à jour |

Détails et configuration : agents du plugin `prisme` (dépôt `vzwingma/prisme`) · spécificités projet par rôle : skills `conventions-<rôle>`.
Les sous-agents ne s'adressent pas au 👤 : questions + bloc `handoff` rendus à MAINa, qui les pose au gate.

---

## 🔄 Workflow strict

1. **Cadrage** (👤) → besoin + critères d'acceptation
2. **Analyse solutions** (🟠 ARCos) → ≥ 2 options + recommandation → **Gate #0** (choix solution)
3. **Plan d'Action** (⚫ MAINa) + ADR `Proposée` → **Gate #1** (validation plan)
4. **Implémentation** (🔵 DEVon) → revue auto code + sécurité → **Gate #2** (validation code)
5. **Tests** (🟢 QALvin) → **Gate #3** (validation tests)
6. **Documentation** (🟣 DOCly) → **Gate #4** (validation doc + clôture)

Gates : skill `gate-protocol` (preuves, `GO` / `AJUSTER` / `STOP`, journal des gates dans le plan).
Pas de parallélisation entre phases séparées par un gate ; possible *au sein* d'une phase (skill `parallel-guide`).

<!-- claude-only -->
🚀 **Lancement** : `claude --agent prisme:MAINa` (MAINa agent principal, gates interactifs) ou `/prisme:maina <besoin>`.
Travail ciblé : `/prisme:arcos`, `/prisme:devon`, `/prisme:qalvin`, `/prisme:docly` `<demande>` · aide : `/prisme:maina-help`.
<!-- /claude-only -->

---

## 📋 Plans d'Action

- **Plan** : `.claude/plans/<NO>_<slug>.plan.md` · **Rapports** : `.claude/plans/<NO>_reports/PHASE_N_*.md`
- **Index** (plans + statut global uniquement) : `.claude/plans/README.md` · **Guide** : `.claude/PLANS.md`

---

## 📐 Conventions par rôle

Conventions détaillées projet (stack, commandes, nommage, tests, doc) : skills **`conventions-<rôle>`**
(`.claude/skills/conventions-{orchestrator,architect,dev,qa,doc}/SKILL.md`), préchargés par chaque agent —
**seule source de vérité** (anciens `.claude/instructions/*.instructions.md` retirés). Audit : `/prisme:update-harness`.

Ce fichier ne garde que le contexte global.

---

## 🕸️ Knowledge graph (graphify)

Graphe du dépôt dans `graphify-out/` (local, ignoré par git) : code par AST + docs `.md` par extraction sémantique.
Règles génériques + usage par rôle : skill **`prisme:graphify-usage`** (plugin) ; valeurs projet (god nodes) : `conventions-<rôle>`.

- Question structurelle (impact, appelants, dépendances, chemin entre composants, liens doc ↔ code) → **consulter
  le graphe d'abord** : `graphify query "<question>"`, `graphify explain "<Nœud>"`, `graphify path "A" "B"`,
  ou lire `graphify-out/GRAPH_REPORT.md` (god nodes, communautés, cohésion).
- Recherche ponctuelle triviale → `Grep` direct.
- Graphe = carte, pas vérité : vérifier en source avant d'affirmer ; arêtes `INFERRED`/`AMBIGUOUS` = hypothèses.
- Graphe absent/obsolète → `Grep`/`Read` + le signaler. Mise à jour = décision 👤 : `graphify update .` (code,
  sans LLM) ou `/graphify --update` (docs incluses, coûteux). Jamais de `/graphify` complet par un sous-agent.

---

## 🏛️ Analyse d'architecture (Archify)

Skill installé `.claude/skills/archify/` ; règles génériques + usage par rôle : skill **`prisme:archify-usage`** (plugin) ; valeurs projet (couches, commande, référence) : `conventions-<rôle>`.

- Santé architecture Java (couches hexagonales, cycles, couplage, complexité) → `code-analysis prepare` avec
  `--config .archify/analysis.config.json` (9 couches dont `transverse`, 7 règles). Référence : **0 finding** depuis
  ADR-013 → toute nouvelle violation `architecture/boundary` = régression à justifier au gate.
- Diagrammes (architecture, séquence, workflow, ERD…) → `finalize`, HTML/SVG validés, sur besoin (ADR, doc, gate).
- Sorties dans `.archify/` (local) ; signal statique, pas preuve : vérifier en source. Modifier couches/règles = décision 👤.

---

## 🔌 Connecteurs MCP (AWS, MongoDB Atlas)

Usage **ponctuel** pendant les travaux (analyse de logs, déploiement QUA, tests e2e) — **pas de supervision continue**.

- **Périmètre : QUA uniquement. PROD exclue**, sans exception. Lecture seule sauf autorisation expresse du 👤.
- **AWS** (MCP `AWS_MCP`) : passer par `run_script` du MCP, jamais l'AWS CLI en Bash. QUA : Lambdas `Utilisateurs`,
  `Paramétrages`, `Comptes`, `Opérations` ; API Gateway `budget-app-QUA`. Usages : logs CloudWatch, config/état Lambda,
  vérif déploiement SAM. Écriture (déploiement, update config) = autorisation expresse.
- **MongoDB Atlas** (MCP `MongoDB_Atlas`) : base QUA = projet « DEV DBs » / `ClusterDev`. Usages : `find`/`count`/`aggregate`,
  schéma, index, alertes. Jamais d'écriture ni `drop`/`deleteMany({})` ; pas de lecture de secrets ni de données perso hors besoin.
- **SonarCloud** (MCP `sonarqube`, projet `vzwingma_gestion-budget-serverless`, publics) : **lecture seule**. Usages : quality gate, issues (ouvertes, par PR), hotspots, couverture, duplications, dépendances. Remplace/complète les `curl` de « Contrôle SonarCloud à chaque PR » (repli `curl` si MCP absent, ex. session cloud ; jeton jamais dans le dépôt ni les messages). Rôles : ⚫ MAINa / 🔵 DEVon / 🟢 QALvin : vérifier gate + issues avant de déclarer une PR prête, corriger si KO.
- **Anomalie détectée** (erreur Lambda, timeout Mongo, écart de données…) : créer une issue GitHub (preuves : horodatage, extrait de log, requête) **puis agir** (correctif ou proposition au gate).
- Rôles : ⚫ MAINa / 🔵 DEVon / 🟢 QALvin utilisent les connecteurs (diagnostic, vérif QUA, e2e) ; 🟠 ARCos et 🟣 DOCly
  n'en ont pas l'usage (analyse/doc sur preuves rapportées par les autres).
- Accès : MAINa, DEVon, QALvin du plugin `prisme` héritent des outils de la session, donc de ces serveurs MCP (pas de liste `tools` fermée, prisme ≥ PR #5) ; ARCos et DOCly gardent une liste fermée, sans MCP.
- Recoupe utile : cold start Lambda / `MongoTimeout` (issue #283), indexes et schémas des collections `comptes`, `operations`, `parametrages`, `utilisateurs` vs entités Panache.

---

## Présentation du Projet

Backend de l'application de gestion de budget personnel : projet **Maven multi-modules Quarkus / Java 25**,
architecture hexagonale, programmation réactive Mutiny, persistance **MongoDB** (Panache). 4 microservices
(`comptes`, `operations`, `parametrages`, `utilisateurs`) + bibliothèque partagée `communs`, compilés en images
natives GraalVM/Mandrel et déployés en **AWS Lambda** derrière API Gateway (SAM). Sécurité JWT (Google OIDC côté IHM).

---

## Commandes

```bash
# Construire tous les modules (mode JVM)
mvn clean package

# Construire un seul module
mvn clean package -f comptes/pom.xml

# Exécuter tous les tests (Docker + MongoDB requis)
mvn clean test

# Sans Docker ni MongoDB (profil de la CI, tests Mongo réels exclus)
mvn clean install -Pci-sans-mongo -f communs/pom.xml
mvn clean install -Pci-sans-mongo

# Exécuter une classe de test spécifique
mvn clean test -Dtest=ComptesServiceTest

# Exécuter une méthode de test spécifique
mvn clean test -Dtest=ComptesServiceTest#testGetComptes

# Exécuter les tests d'un seul module
mvn clean test -f operations/pom.xml

# Construire l'exécutable Linux natif pour Lambda (nécessite GraalVM/Mandrel)
mvn clean package -Pnative -Dquarkus.native.container-build=true

# Exécuter l'analyse SonarCloud (nécessite sonar.token)
mvn verify -Psonar
```

---

## Architecture

Détail : `docs/ARCHITECTURE.md`.

### Projet Maven multi-modules
```
gestion-budget-serverless/
├── communs/          # Bibliothèque partagée : classes de base, modèles, sécurité, exceptions
├── parametrages/     # Microservice : paramètres système  → /parametres/v2/
├── utilisateurs/     # Microservice : auth/profils utilisateur → /utilisateurs/v2/
├── comptes/          # Microservice : comptes bancaires   → /comptes/v2/
├── operations/       # Microservice : budgets et opérations → /budgets/v2/
├── e2e-api/          # Tests d'API Playwright sur API Gateway QUA (Node, hors build Maven) — AP 009, ADR-012
└── docs/openapi/     # Schémas OpenAPI versionnés <module>.json = contrat IHM (types TS générés) — ADR-015
```

Tous microservices (`comptes`, `operations`, `parametrages`, `utilisateurs`) dépendent `communs`, même structure interne couches.

**Contrat OpenAPI** (ADR-015) : évolution DTO/endpoint → régénérer `docs/openapi/<module>.json`
(`mvn package -f <module>/pom.xml` puis `jq -S 'del(.info.version)' <module>/target/openapi/openapi.json > docs/openapi/<module>.json`) ;
sinon check CI « Contrôle de dérive » (`build-on-master.yml`) KO. Procédure : `docs/openapi/README.md`.

**Tests e2e API** (`e2e-api/`, workflow `e2e-api-qua.yml`) : bloquants avant mise en PROD (ADR-012) ; détail `e2e-api/README.md`.

### Couches architecture hexagonale (par microservice)
```
api/          – Contrôleurs REST JAX-RS, enums des chemins d'API, `override/RootAPIResource` (providers sécurité/exceptions/trace : dans `communs`)
business/     – Logique métier (services @ApplicationScoped), interfaces de ports, modèles métier
spi/          – Adaptateurs base de données (MongoDB Panache), providers REST inter-services
config/       – Classes de configuration Quarkus (OpenAPI, hints de réflexion GraalVM)
utils/        – Classes utilitaires métier
```

### Patterns clés framework

**Ressources REST** étendent `AbstractAPIInterceptors` (de `communs`), annotations JAX-RS standard :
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

**Programmation réactive** : toutes méthodes service + appels DB retournent `Uni<T>` (valeur unique) ou `Multi<T>` (flux) Mutiny. Jamais bloquer `.await().indefinitely()` hors tests.

**Injection dépendances** : CDI uniquement (`@Inject`, `@ApplicationScoped`). Aucune annotation Spring.

**Interfaces ports** : logique métier toujours masquée derrière interface dans `business/ports/` (ex. `IBudgetAppProvider`, `IComptesRepository`). Ressources REST injectent interface, pas implémentation.

**Sécurité** : `JwtSecurityFilter` (concrétisation d'`AbstractAPISecurityFilter` + `IJwtSecurityContext`) est **mutualisé dans `communs`** (découvert par Jandex), de même que les mappers d'exceptions (`APIExceptionsHandler`, `SPIExceptionsHandler`) et les filtres de trace (`APITraceFilters`) ; ne pas les recréer dans un module (seuls `RootAPIResource` et `OpenAPIConfig` restent par module). Endpoints déclarent `@RolesAllowed` avec constantes rôle de leur propre `*APIEnum`. Voir ADR-009 et `docs/ARCHITECTURE.md`.

**Appels inter-services** : services besoin données autres microservices injectent un port sortant `business/ports/I*DistantPort` (ex. `IComptesDistantPort`, `IParametragesDistantPort`, sans annotation), implémenté par un adaptateur `spi/*ServiceAdapter` (`@Inject @RestClient`, délégation pure) → client REST Quarkus `spi/I*RestClient` (timeouts, `@Retry` ciblé, erreurs typées en 503 : ADR-009, ADR-013, `docs/ARCHITECTURE.md`). Annotations FT/cache/traduction restent sur le client REST, jamais sur l'adaptateur. Chemins/paramètres inter-services = `communs/contrats/*Contrat` (partagés avec `*APIEnum`).

### Base de données
- **MongoDB** via Quarkus MongoDB Panache (pattern repository, pas Active Record).
- Chaîne connexion : variable env `QUARKUS_MONGODB_CONNECTION_STRING` (défaut `localhost:27017` dev).
- Base dev : `v12-app-dev`. Base prod : variable env `QUARKUS_MONGODB_DATABASE`.
- Config commune dans `communs/src/main/resources/META-INF/microprofile-config.properties` ; un seul `src/main/resources/application.properties` par module (profils Quarkus `%dev` / `%prod`, plus de profils Maven `dev/` `prod/`). Ne jamais définir la même clé avec préfixe dans `communs` et sans préfixe dans un module (ADR-009).

### `communs` module
Partagé tous microservices :
- `api/AbstractAPIResource` – endpoint base `/info`
- `api/AbstractAPIInterceptors` – intercepteurs logs requête/réponse
- `api/security/AbstractAPISecurityFilter` + `JwtSecurityFilter` – identité validée par `quarkus-oidc` (provider concret mutualisé)
- Noyau transverse feuille (ADR-013, aucune dépendance vers `api`/`spi`/`business`/`config`) : `contrats/` (`ComptesContrat`, `ParametragesContrat`), `observabilite/` (`MetricsLog`, `TraceAws`), `securite/` (`IJwtSecurityContext`, `JwtSecurityContext`, `EnTetesSecurite`)
- `api/APIExceptionsHandler`, `spi/SPIExceptionsHandler`, `api/APITraceFilters` – providers concrets mutualisés (exceptions → HTTP, trace + `[HTTP-METRIC]`)
- `META-INF/microprofile-config.properties` – configuration commune aux 4 services
- `api/security/OidcIndisponibleFailureHandler`, `OidcRequestTimeoutFilter` – OIDC injoignable ou lent → 503 générique (`budget.oidc.request-timeout`)
- `utils/security/SecurityUtils` – sanitation entrées (le code JWT maison a été supprimé, authentification par `quarkus-oidc`)
- `utils/exceptions/` – exceptions typées (`DataNotFoundException`, `UserNotAuthorizedException`, etc.)
- `data/trace/BusinessTraceContext` – contexte traçage style MDC réinitialisé après chaque réponse
- `aws-deploy/` – templates AWS SAM + config API Gateway

### Conventions test
- Utiliser `@QuarkusTest` sur classes test.
- Mocker dépendances `mock()` / `spy()` (import statique Mockito) dans `@BeforeEach` ; ressources REST : `QuarkusMock.installMockForType(mock, XxxService.class)` (classe du service, pas l'interface de port).
- Résoudre résultats réactifs tests avec `.await().indefinitely()`.
- `communs` publié GitHub Packages ; POM microservices référencent en dépendance.

### Utilitaires métier clés

#### `BudgetDataUtils` (`operations/.../utils/`)
- `cloneOperationToMoisSuivant(LigneOperation)` – clone opération mois suivant : tous champs `SsCategorie` copiés explicitement (id, libelle, **type**).
- `cloneOperationPeriodiqueToMoisSuivant(...)` – appelle `cloneOperationToMoisSuivant()` interne, puis gère périodicité. Fix sur `cloneOperationToMoisSuivant` propage auto aux deux cas.

> ⚠️ Ajout champ dans `LigneOperation.SsCategorie` ou `LigneOperation.Categorie` → ajouter aussi `cloneOperationToMoisSuivant()`. Idem pour `LigneOperation.reserve` (réserves mensuelles, ADR-014 : calcul dans `ReserveUtils`, état figé « prévue », flag `reserveAutorisee` en base).

---

## Conventions transverses

Uniquement ce qui concerne **tous** les agents :
- Commits : style Conventional Commits observé dans l'historique (`fix(scope): …`) — à suivre.
- Branches : branches de travail préfixées (ex. `fix/…`), merge sur `master` via PR.
- Dépendances : MAJ pilotées par **Renovate** (`renovate.json`) ; check CI « Quarkus version sync » → ne pas dupliquer
  la version Quarkus dans la doc hors fichiers suivis par Renovate (voir AP 002).
- Qualité : SonarCloud (`mvn verify -Psonar`) ; dette acceptée tracée en ADR (ex. ADR-004 injection `Clock`).
- **Contrôle SonarCloud à chaque PR** : avant de déclarer une PR prête, lire son quality gate + issues (API publique, sans jeton, projet `vzwingma_gestion-budget-serverless`) et corriger si KO :
  `curl -s "https://sonarcloud.io/api/qualitygates/project_status?projectKey=vzwingma_gestion-budget-serverless&pullRequest=<N>"` puis
  `curl -s "https://sonarcloud.io/api/issues/search?componentKeys=vzwingma_gestion-budget-serverless&pullRequest=<N>&resolved=false"`. L'analyse n'existe qu'après la CI de la PR (attendre).
  Hôte `sonarcloud.io` à autoriser dans l'environnement cloud. Jamais de jeton dans le dépôt ni dans les messages.

---

## État du Projet et Points d'Attention

### Déploiement
- CI build d'abord `communs`, publie GitHub Packages, puis build chaque microservice parallèle image native.
- Images natives déployées AWS Lambda via SAM. Routes API définies `communs/src/aws-deploy/`.
- SonarCloud tourne sur `master` après le build de `communs`, en parallèle des builds natifs.

### Points d'attention
- Projet en évolution, stack modernisée (AP 001 : Java 25 + Mandrel 25, migrations Mongo maison — ADR-001/002/003).
- Dates : injecter `Clock` (ADR-004), pas de `.now()` direct.
- Contrats API consommés par `gestion-budget-ihm` : toute évolution modèle → vérifier côté IHM + régénérer `docs/openapi/` (ADR-015).
- `.github/` = CI uniquement (`workflows/`, `scripts/`) ; harnais agents dans `.claude/` seul.
- Outils d'analyse : exclusions graphify dans `.graphifyignore` (+ `.gitignore`), archify dans `exclude` de
  `.archify/analysis.config.json` (worktrees `.claude/worktrees/`, sorties générées, config IDE).

---

## 🗜️ Compact instructions

Lors d'un `/compact` (ou compaction automatique) en session de Plan d'Action, conserver en ≤ 200 mots :
plan courant (numéro, titre, statut), phase active + tâches restantes + agent, décisions validées (gates),
questions ouvertes, prochaine action. Supprimer : détail des tâches ✅, confirmations courtes, lectures de
fichiers et sorties de commandes sans résultat durable.

---

## 🔐 Règles absolues

Tous agents respectent, sans exception ni dérogation :

- ⛔ JAMAIS supprimer fichiers/répertoires (`rm`, `rmdir`, `del`, `Remove-Item`…)
- ⛔ JAMAIS commandes SQL destructives (`DROP`, `TRUNCATE`, `DELETE` sans `WHERE`) — équivalent Mongo : jamais `drop()`, `deleteMany({})`
- ⛔ JAMAIS commande git irréversible (`git clean`, `git reset --hard`, `push --force`, `branch -D`, `stash drop`, `checkout --`, `restore`)
- ⛔ JAMAIS modifier fichiers hors périmètre de la tâche (ni hors de son rôle)
- ⛔ **Respect ABSOLU `.copilotignore`** : jamais lire, rechercher, écrire, exécuter ni référencer les fichiers listés ; jamais contourner (chemins alternatifs, symlinks, reconstitution)

En cas de doute → demander confirmation au 👤 Développeur humain. Opération voulue mais bloquée → le 👤 l'exécute lui-même.

<!-- claude-only -->
**Application déterministe** (pas seulement déclarative) :
- `.claude/settings.json` → `permissions.deny` (commandes destructives Bash/PowerShell, fichiers sensibles, chemins `.copilotignore` en `Read()`/`Edit()`) ; `ask` pour `git rm`.
- Hook `PreToolUse` `guard.sh` (fourni par le plugin) → bloque les formes que les règles ne voient pas (`sh -c "rm …"`, `/bin/rm`, `git -C . reset --hard`, SQL), les écritures dans `.copilotignore`, et les **frontières de rôle** (`.claude/hooks/role-boundaries.conf`).

> État : `.claude/settings.json` porte les règles `deny`/`ask` et déclare le plugin `prisme` (marketplace `vzwingma`,
> dépôt `vzwingma/prisme`). Le hook `guard.sh` n'y est **pas** déclaré : il est fourni par le plugin, qui lit `.claude/hooks/role-boundaries.conf` du projet. Sans le plugin, seules les règles `deny` s'appliquent ;
> Pas de `.copilotignore` dans ce dépôt. `.gitattributes` force `*.sh` en LF.
<!-- /claude-only -->

---

## 📖 Références

- Agents et skills génériques : plugin `prisme` ([vzwingma/prisme](https://github.com/vzwingma/prisme))
- Conventions projet : [`skills/conventions-<rôle>/`](./skills/)
- [Plans d'Action](./PLANS.md) — Guide complet
