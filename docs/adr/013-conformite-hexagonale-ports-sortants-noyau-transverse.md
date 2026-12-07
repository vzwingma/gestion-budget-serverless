# ADR 013 — Conformité hexagonale : ports sortants, contrats d'URL uniques et noyau transverse

---

**Date :** 2026-12-07
**Statut :** Acceptée (plan 012, Gate #1 GO 2026-12-07)
**Décideurs :** 🟠 ARCos + 👤 Développeur humain

---

## Contexte

- L'analyse Archify (`.archify/analysis.config.json`, rapport run-2 du 2026-12-07) relève **14 imports** en violation des frontières hexagonales (diagnostics `architecture/boundary`) :
  - **business → spi (7 imports)** : `BudgetService` et `OperationsService` (`operations`) dépendent directement des clients REST `IComptesServiceProvider` et `IParametragesServiceProvider` ; `comptes/business/model/RegisterPanacheCodecs` dépend de `communs/spi/codecs`.
  - **spi → api (7 imports)** :
    - les clients REST d'`operations` importent `api/enums/*ApiUrlEnum` ;
    - `AbstractRestClientMetricsFilter` et `TraductionErreursServiceDistantInterceptor` importent `communs/api/metrics/MetricsLog` ;
    - `RequestJWTHeaderFactory` importe `AbstractAPIInterceptors` (trace AWS), `AbstractAPISecurityFilter.HTTP_HEADER_API_KEY` et `IJwtSecurityContext`.
- Les URLs des services `comptes` et `parametrages` sont **dupliquées** entre le serveur (`ComptesAPIEnum`, `ParametragesAPIEnum`) et le client (`ComptesApiUrlEnum`, `ParametragesApiUrlEnum`). Les copies ont déjà divergé : `PARAM_ID_COMPTE = "{idCompte}"` côté `ComptesAPIEnum`, `"idCompte"` côté `ComptesApiUrlEnum`.
- La trace AWS et la sécurité partagées (`MetricsLog`, en-tête `X-Api-Key`, `IJwtSecurityContext`) sont rangées dans `communs/api`, alors que les adaptateurs `spi` en ont besoin. Elles ne relèvent pas de la couche d'exposition REST.
- Le contrat HTTP (URLs, OpenAPI, SAM) doit rester **inchangé** : aucun impact sur `gestion-budget-ihm`.
- Le build est un réacteur Maven mono-version (`26.0.0-SNAPSHOT`). `communs` est publié en SNAPSHOT sur GitHub Packages à chaque PR et consommé par les 4 µServices. Aucun consommateur externe n'est connu.

---

## Décision

**Nous avons décidé de** faire dépendre le métier d'`operations` de ports sortants sans annotation, de centraliser les URLs inter-services dans des contrats uniques de `communs`, et d'isoler la trace AWS, les métriques et le contexte JWT dans un noyau transverse feuille de `communs`.

1. **Ports sortants et adaptateurs** (`operations`) :
   - ports `business/ports/IComptesDistantPort` et `IParametragesDistantPort`, **sans annotation** ;
   - adaptateurs minces `spi/ComptesServiceAdapter` et `spi/ParametragesServiceAdapter`, `@ApplicationScoped`, `@Inject @RestClient` sur le client REST, qui renvoient le `Uni` tel quel (ni `subscribe` ni `await`) ;
   - clients REST renommés `IComptesRestClient` et `IParametragesRestClient`. Leurs annotations sont **inchangées** (`@Retry`, `@CacheResult`, `@TraductionErreursServiceDistant`, `@RegisterProvider`) : elles restent sur l'interface et ne sont jamais recopiées sur l'adaptateur, pour éviter un double retry ou un double cache ;
   - le métier (`BudgetService`, `OperationsService`) injecte le port par `@Inject`. Les `@RestClient` et `@ApplicationScoped` posés sur les champs sont retirés (`@ApplicationScoped` sur un champ est inopérant).
2. **Contrat d'URL unique** : `communs/.../contrats/ComptesContrat` et `ParametragesContrat` portent la base, les chemins, les noms de paramètres canoniques (`idCompte`, `idCategorie`) et le template `/{nom}`. `ComptesAPIEnum` et `ParametragesAPIEnum` y délèguent et gardent leurs **rôles**. Les clients REST utilisent les mêmes constantes. Les `*ApiUrlEnum` d'`operations` sont retirés.
3. **Noyau transverse** dans `communs` :
   - `observabilite` : `MetricsLog`, `TraceAws` (en-tête `X-Amzn-Trace-Id`, clé MDC, `extractAwsTraceRoot`, extraits d'`AbstractAPIInterceptors`) ;
   - `securite` : `IJwtSecurityContext`, `JwtSecurityContext`, constante de l'en-tête `X-Api-Key` ;
   - les filtres OIDC/JWT restent dans `api/security` (découverte Jandex, [ADR-009](./009-mutualisation-communs-et-resilience-appels-inter-services.md)).
4. **Codecs Panache** déplacés dans `spi/codecs` (`comptes` et `utilisateurs`).
5. **Configuration Archify** : nouvelle couche `transverse` (`observabilite`, `securite`, `contrats`), **feuille** (aucune dépendance vers `api`, `spi`, `business`, `config`), autorisée depuis toutes les couches.

---

## Alternatives Considérées

### Option 1 : ports + adaptateurs minces, contrats et noyau transverse dans `communs` ✅ Retenue

- **Avantages** : 0 violation de frontière ; URL unique serveur/client ; métier testable par simple mock de port ; contrat HTTP inchangé.
- **Inconvénients** : 2 classes d'adaptateur supplémentaires ; déplacements de fichiers à fort rayon d'impact sur les tests ; nouvelle couche à maintenir dans la configuration Archify.

### Option 2 : contrats d'URL sous `api/`

- **Avantages** : emplacement naturel pour des chemins d'API.
- **Raison du rejet** : la violation `spi → api` persiste, les clients restant dépendants de la couche `api`.

### Option 3 : contrats d'URL sous `data/`

- **Avantages** : package déjà neutre vis-à-vis des couches.
- **Raison du rejet** : mélange le modèle de données et le protocole d'accès.

### Option 4 : le client REST étend directement le port

- **Avantages** : pas de classe d'adaptateur.
- **Raison du rejet** : le port devient couplé au qualifieur CDI `@RestClient` ; les annotations JAX-RS sont héritées par l'interface métier ; le métier garde une dépendance indirecte au `spi`.

### Option 5 : alias `@Deprecated` transitoire pour `IJwtSecurityContext`

- **Avantages** : migration progressive des imports.
- **Raison du rejet** : réacteur mono-version `26.0.0-SNAPSHOT`, aucun consommateur externe ; un alias ajoute du bruit sans bénéfice. Déplacement direct, en PR unique.

---

## Conséquences

### Positives
- 0 diagnostic `architecture/boundary` à la relance d'Archify (couche `transverse` comprise).
- Une seule définition des URLs inter-services ; la divergence `PARAM_ID_COMPTE` disparaît.
- Le métier d'`operations` ne dépend plus d'aucune API MicroProfile REST Client ; il se teste par mock de port.

### Négatives / Compromis
- 2 classes d'adaptateur à maintenir (délégation pure).
- Environ 35 fichiers de tests modifiés (imports, mocks sur les ports, déplacements en miroir).
- **PR unique obligatoire** : le SNAPSHOT de `communs` est publié à chaque PR et le déplacement de `IJwtSecurityContext` est cassant pour les modules. Aucune autre PR backend ne doit être ouverte en parallèle.
- La couche Archify `transverse` est à maintenir dans `.archify/analysis.config.json`.
- Les noms de paramètres `idCompte` et `idCategorie` sont figés : la liaison dépend du nom (`@RestPath` côté serveur, paramètres du client).

### Neutres
- Contrat HTTP, OpenAPI et SAM inchangés ; aucun impact sur l'IHM.
- `docs/ARCHITECTURE.md`, `.claude/CLAUDE.md` (§ `communs`, appels inter-services) et la skill `conventions-architect` à synchroniser en Phase 5 du plan.
- Preuves exigées au passage des gates :
  - **P-URL** : la substitution de `{idCompte}` (et `{idCategorie}`) est prouvée. QuarkusTest côté `comptes` (GET `/comptes/v2/<id>` lié à `@RestPath idCompte`) et test de client REST côté `operations` (WireMock) sur l'URL réellement appelée, sans `{idCompte}` ni `{{idCompte}}` littéral.
  - **P-REST** : les appels distants fonctionnent toujours. Tests unitaires des adaptateurs (succès, erreur propagée), test d'intégration `BudgetService` (port mocké), tests `ServicesDistants*QuarkusTest` et `RestClientMetricsQuarkusTest` (WireMock) verts.

---

## Mise en œuvre

- **Fichiers impactés** :
  - `communs` : `contrats/`, `observabilite/`, `securite/` (nouveaux) ; `AbstractAPIInterceptors`, `AbstractAPISecurityFilter` ;
  - `comptes`, `parametrages` : `*APIEnum` ; `comptes/spi/codecs` ;
  - `utilisateurs` : `spi/codecs` ;
  - `operations` : `business/ports/`, `spi/` (clients REST, adaptateurs, `RequestJWTHeaderFactory`, filtres), `BudgetService`, `OperationsService`.
- **Déplacements** uniquement par `git mv`. Aucune suppression par un agent : fichiers sans destination (`ComptesApiUrlEnum`, `ParametragesApiUrlEnum`, résidus éventuels dont `config/codec`) signalés au 👤, qui les supprime.
- **Tâches de suivi** :
  - DEVon : plan 012, Phases 1 à 3 ;
  - QALvin : plan 012, Phase 4 (P-URL, P-REST, Archify 0 violation, build natif) ;
  - DOCly : plan 012, Phase 5 (`docs/ARCHITECTURE.md`, `.claude/CLAUDE.md`, conventions).
- **Réalisé (Phases 1 à 4, plan 012)** :
  - nom retenu pour la constante d'en-tête : `securite/EnTetesSecurite.HTTP_HEADER_API_KEY` ; `TraceAws` porte `HTTP_HEADER_AMZN_TRACE_ID`, `MDC_AWS_TRACE_ID` et `extractAwsTraceRoot` ;
  - alias conservés pour compatibilité des appelants : `AbstractAPIInterceptors.HTTP_HEADER_AMZN_TRACE_ID` / `MDC_AWS_TRACE_ID` (→ `TraceAws`), `AbstractAPISecurityFilter.HTTP_HEADER_API_KEY` (→ `EnTetesSecurite`), `ComptesAPIEnum.PARAM_ID_COMPTE` (→ `ComptesContrat.PARAM_ID_COMPTE`, désormais le nom nu `idCompte`, sans accolades) ;
  - preuve P-URL côté `operations` : faux aval JDK `HttpServer` (`ContratsUrlRestClientQuarkusTest`) et non WireMock ; côté `comptes`, test de liaison `@RestPath idCompte` ;
  - preuve P-REST : 17 tests unitaires d'adaptateurs (succès, 404, 503 propagés) ;
  - `ComptesApiUrlEnum` et `ParametragesApiUrlEnum` supprimés par le 👤 ; `OperationsAPIEnum` hors périmètre (conserve son `PARAM_ID_COMPTE = "{idCompte}"`) ;
  - Archify : couche `transverse` en place, 0 diagnostic `architecture/boundary`.
- **Date d'effet** : au `GO` du Gate #1 (statut `Acceptée`), branche `refactor/conformite-hexagonale`.

---

## Références

- [ADR-009 — Mutualisation `communs` et résilience des appels inter-services](./009-mutualisation-communs-et-resilience-appels-inter-services.md)
- [ADR-010 — Observabilité par logs](./010-observabilite-par-logs-retrait-opentelemetry.md)
- Plan d'Action associé : `.claude/plans/012_conformite_hexagonale.plan.md`
- Rapport Archify : `.archify/analysis-hexagonal-20261207-092115/run-2/`
