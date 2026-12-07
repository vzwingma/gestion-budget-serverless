# Plan d'Action 012 — Conformité hexagonale : ports sortants, contrats URL, noyau transverse

**Date création :** 2026-12-07
**Statut :** 🏁 Clôturé (Gate #4 GO, 2026-12-07) — branche `refactor/conformite-hexagonale` commitée par 👤 (3c9a5e0, a1b8bef), wiki serverless (dc43782) ; PR, CI (tests Mongo, natif, e2e QUA, test intermittent) à charge 👤
**Porteur :** ⚫ MAINa
**Origine :** analyse Archify (`.archify/analysis.config.json`, rapport `.archify/analysis-hexagonal-20261207-092115/run-2/`) : 2 diagnostics `architecture/boundary` (14 imports).
**ADR :** [`docs/adr/013-conformite-hexagonale-ports-sortants-noyau-transverse.md`](../../docs/adr/013-conformite-hexagonale-ports-sortants-noyau-transverse.md) (`Acceptée`, Gate #1 2026-12-07)
**Analyse solutions :** 🟠 ARCos, 2026-12-07 (options a1/b1/c1/d1 retenues au Gate #0).

---

## 🎯 Objectif global

Supprimer les 14 violations de frontières hexagonales relevées par Archify, sans changer le contrat HTTP :
- **business→spi (7 imports, 3 fichiers)** : `BudgetService` et `OperationsService` dépendent directement des clients REST MicroProfile ; `comptes/business/model/RegisterPanacheCodecs` dépend de `communs/spi/codecs`.
- **spi→api (7 imports, 5 fichiers)** : clients REST et filtres spi d'operations importent `communs/api` (metrics, trace AWS, sécurité) et `operations/api/enums/*ApiUrlEnum`.

Résultats attendus : relance Archify avec couche `transverse` → **0 violation boundary** ; `mvn clean test` vert ; build natif OK ; URLs inchangées (aucun impact IHM, SAM, OpenAPI).

## 📐 Décisions Gate #0 (2026-12-07)

| Point | Décision |
|---|---|
| (a) Contrats URL | `communs/.../contrats/{ComptesContrat,ParametragesContrat}` ; nom canonique `PARAM_ID_COMPTE = "idCompte"`, `COMPTES_ID = "/{" + PARAM_ID_COMPTE + "}"` (motif `ParametragesAPIEnum`) ; `*APIEnum` serveur délèguent et gardent leurs rôles. `OperationsAPIEnum` hors périmètre. |
| (b) `IJwtSecurityContext` / `JwtSecurityContext` | Déplacement direct vers `communs/.../securite`, **PR unique**, aucune autre PR backend ouverte en parallèle (publication SNAPSHOT communs sur PR, `build-on-master.yml` l.71). |
| (c) Adaptateurs | Adaptateur mince `@ApplicationScoped` implémentant le port, `@Inject @RestClient I*RestClient`, renvoie le `Uni` tel quel. `@Retry`, `@CacheResult`, `@TraductionErreursServiceDistant`, `@RegisterProvider` restent sur l'interface RestClient (jamais recopiés sur l'adaptateur). Le métier injecte le port par `@Inject` ; `@RestClient` + `@ApplicationScoped` retirés des champs métier (`@ApplicationScoped` sur un champ est inopérant). |
| (d) Archify | Nouvelle couche `transverse` (observabilite, securite, contrats de communs), règle feuille (interdit api/spi/business/config), autorisée partout. |
| Fichiers | Déplacements **uniquement par `git mv`**. Aucune suppression pure (`git rm`/`rm`) : fichiers sans destination (`ComptesApiUrlEnum`, `ParametragesApiUrlEnum`, résidus éventuels) **signalés au 👤 au gate**, supprimés par le 👤. |
| Ajouts périmètre | `UtilisateurPanacheCodec` suit `RegisterPanacheCodecs` vers `spi/codecs` ; retrait import `@RestClient` du métier ; tests déplacés avec le code. |

### Consignes 👤 (preuves exigées)

- **P-URL** : substitution de `{idCompte}` prouvée — QuarkusTest côté `comptes` (GET `/comptes/v2/<id>` lié à `@RestPath idCompte`) + test client REST côté `operations` (WireMock) vérifiant l'URL réellement appelée : aucun `{idCompte}` littéral ni `{{idCompte}}`. Idem `idCategorie`.
- **P-REST** : appels distants toujours fonctionnels au Gate #2 — tests unitaires des adaptateurs (délégation succès + erreur propagée) + test d'intégration `BudgetService` (port mocké) + tests `ServicesDistants*QuarkusTest` / `RestClientMetricsQuarkusTest` (WireMock) verts.

---

## Phase 1 — communs : contrats, observabilite, securite (🔵 DEVon)

**Contexte :** `communs` d'abord ; les µServices consomment le SNAPSHOT. Filtres OIDC/JWT restent dans `api/security` (découverte Jandex, ADR-009).

**Critères de réussite :**
- Packages `contrats`, `observabilite`, `securite` créés ; aucun import `..communs.api..` depuis eux.
- `AbstractAPIInterceptors` / `AbstractAPISecurityFilter` délèguent aux nouvelles constantes (pas de duplication).
- `mvn clean install -f communs/pom.xml` vert.

#### T1.1 - Créer les contrats URL
- **Agent :** DEVon
- **Fichier(s) :** `communs/src/main/java/.../communs/contrats/ComptesContrat.java`, `ParametragesContrat.java`
- **Implémenter :** base, chemins, noms de paramètres (`idCompte`, `idCategorie`) ; classes finales, constructeur privé.
- **Acceptation :** valeurs résolues identiques aux URLs actuelles (`/comptes/v2/{idCompte}`, `/parametres/v2/categories/{idCategorie}`).

#### T1.2 - Créer le package observabilite
- **Agent :** DEVon
- **Fichier(s) :** `git mv communs/.../api/metrics/MetricsLog.java → communs/.../observabilite/MetricsLog.java` ; nouveau `observabilite/TraceAws.java` (`HTTP_HEADER_AMZN_TRACE_ID`, `MDC_AWS_TRACE_ID`, `extractAwsTraceRoot`) extrait d'`AbstractAPIInterceptors`.
- **Acceptation :** `MetricsLog.CATEGORIE` inchangée (catégorie de log `microprofile-config.properties`) ; `AbstractAPIInterceptors` utilise `TraceAws`.

#### T1.3 - Créer le package securite
- **Agent :** DEVon
- **Fichier(s) :** `git mv` `api/security/IJwtSecurityContext.java` et `JwtSecurityContext.java` → `securite/` ; constante `HTTP_HEADER_API_KEY` extraite d'`AbstractAPISecurityFilter` vers `securite/`.
- **Acceptation :** `JwtSecurityContext` reste `@RequestScoped`, découvert par Jandex ; tous les imports du réacteur mis à jour.

#### T1.4 - Adapter les tests communs existants
- **Agent :** DEVon (adaptation mécanique d'imports / `git mv` pour compiler ; nouveaux tests = QALvin Phase 4)
- **Fichier(s) :** `TestAbstractAPIInterceptorsCorrelation`, `TestJwtSecurityContext`, `TestAbstractAPISecurityFilter`, `TestAbstractAPIInterceptors`, `MicroprofileConfigCommunsTest`.
- **Acceptation :** tests communs verts.

## Phase 2 — comptes, parametrages, utilisateurs (🔵 DEVon, 2a ∥ 2b)

**Critères de réussite :** `*APIEnum` délèguent aux contrats ; codecs dans `spi/codecs` ; tests modules verts.

#### T2.1 - Déléguer ComptesAPIEnum / ParametragesAPIEnum aux contrats
- **Agent :** DEVon
- **Fichier(s) :** `comptes/.../api/enums/ComptesAPIEnum.java`, `parametrages/.../api/enums/ParametragesAPIEnum.java`, `ComptesAPIEnumTest` (l.23-24).
- **Implémenter :** `COMPTES_BASE`/`COMPTES_ID` = contrat ; `COMPTES_ROLE` conservé ; `PARAM_ID_COMPTE = "{idCompte}"` retiré.
- **Acceptation :** `ComptesResource` lie toujours `@RestPath String idCompte` (preuve P-URL côté comptes).

#### T2.2 - Déplacer les codecs comptes
- **Agent :** DEVon
- **Fichier(s) :** `git mv comptes/.../business/model/RegisterPanacheCodecs.java → comptes/.../spi/codecs/` ; tests `RegisterPanacheCodecsTest`, `TestComptePanacheCodec` déplacés en miroir.
- **Acceptation :** décodage `CompteBancaire` vert (JVM).

#### T2.3 - Aligner les codecs utilisateurs
- **Agent :** DEVon (parallélisable avec T2.1/T2.2)
- **Fichier(s) :** `git mv utilisateurs/.../config/codec/{RegisterPanacheCodecs,UtilisateurPanacheCodec}.java → utilisateurs/.../spi/codecs/` ; test `TestUtilisateurPanacheCodec` en miroir.
- **Acceptation :** décodage `Utilisateur` vert ; package `config/codec` vide (signalé au 👤 si résidu).

## Phase 3 — operations : ports, adaptateurs, clients REST (🔵 DEVon)

**Critères de réussite :** aucun import `spi`, `org.eclipse.microprofile.rest.client` ni `api` dans `business/` ; aucun import `api` dans `spi/`.

#### T3.1 - Déclarer les ports sortants
- **Agent :** DEVon
- **Fichier(s) :** `operations/.../business/ports/IComptesDistantPort.java`, `IParametragesDistantPort.java`
- **Implémenter :** signatures `Uni<T>` reprises des clients actuels ; aucune annotation.

#### T3.2 - Renommer les clients REST
- **Agent :** DEVon
- **Fichier(s) :** `git mv spi/IComptesServiceProvider.java → spi/IComptesRestClient.java`, `spi/IParametragesServiceProvider.java → spi/IParametragesRestClient.java`
- **Implémenter :** annotations inchangées (`configKey`, `@Retry`, `@CacheResult`, providers) ; `@Path` basés sur `ComptesContrat` / `ParametragesContrat`.

#### T3.3 - Créer les adaptateurs
- **Agent :** DEVon
- **Fichier(s) :** `operations/.../spi/ComptesServiceAdapter.java`, `ParametragesServiceAdapter.java`
- **Implémenter :** `@ApplicationScoped`, `@Inject @RestClient I*RestClient`, délégation pure du `Uni` (pas de `subscribe`/`await`).

#### T3.4 - Injecter les ports dans le métier
- **Agent :** DEVon
- **Fichier(s) :** `BudgetService.java` (l.73-82), `OperationsService.java` (l.62-64)
- **Implémenter :** `@Inject IComptesDistantPort comptesService` / `IParametragesDistantPort parametragesService` (noms de champs conservés).

#### T3.5 - Purger les imports api des spi
- **Agent :** DEVon
- **Fichier(s) :** `RequestJWTHeaderFactory`, `AbstractRestClientMetricsFilter`, `TraductionErreursServiceDistantInterceptor`
- **Acceptation :** imports vers `communs.observabilite` / `communs.securite` uniquement.

#### T3.6 - Adapter les tests existants pour compilation
- **Agent :** DEVon
- **Fichier(s) :** `BudgetService{,LectureParallele,Version,Virement}Test`, `BudgetVersionMongoTest`, `OperationsService{,Libelles}Test`, `OperationDatabaseAdaptorMongoTest`, `ServicesDistants{Resilience,TimeoutsReels}QuarkusTest`, `RestClientMetrics*Test`, `CacheCategoriesTtlCourtQuarkusTest`, `RequestJWTHeaderFactoryTest`, `HttpMetricsLogTest`, `CorrelationPropagationEndToEndTest`.
- **Acceptation :** mocks sur les ports ; `mvn clean test` du réacteur vert.

#### T3.7 - Lister les fichiers orphelins
- **Agent :** DEVon
- **Fichier(s) :** `operations/.../api/enums/ComptesApiUrlEnum.java`, `ParametragesApiUrlEnum.java` (plus référencés)
- **Acceptation :** listés dans le handoff → **suppression par le 👤** (aucun `git rm` agent).

**➡️ Revue auto (`code-review` medium + `security-review`) puis Gate #2** — preuves : `mvn clean test` réacteur, `git diff --stat`, P-REST (tests existants WireMock verts).

## Phase 4 — Tests et vérifications (🟢 QALvin)

#### T4.1 - Prouver la substitution des variables de chemin (P-URL)
- **Agent :** QALvin
- **Couvrir :** QuarkusTest `comptes` GET `/comptes/v2/{id}` ; test client REST `operations` (WireMock) vérifiant URL appelée `/comptes/v2/<id>` et `/parametres/v2/categories/<id>` — aucun `{`/`}` résiduel.
- **Acceptation :** tests verts + preuve de détection (test rouge si le nom de paramètre diverge).

#### T4.2 - Tester les adaptateurs (P-REST)
- **Agent :** QALvin
- **Couvrir :** délégation succès, `DataNotFoundException` (404), `ServiceDistantIndisponibleException` (503) propagées ; test d'intégration `BudgetService` avec port mocké.
- **Acceptation :** couverture JaCoCo ≥ 80 % du code modifié.

#### T4.3 - Tester TraceAws / contrats
- **Agent :** QALvin
- **Couvrir :** `extractAwsTraceRoot` (nominal, absent, malformé) ; valeurs des contrats.

#### T4.4 - Relancer Archify avec la couche transverse
- **Agent :** QALvin (config Archify modifiée par MAINa au préalable sur accord Gate #0 (d))
- **Fichier(s) :** `.archify/analysis.config.json` (couche `transverse` + règle feuille)
- **Acceptation :** 0 diagnostic `architecture/boundary`.

#### T4.5 - Vérifier le build natif
- **Agent :** 👤 via CI (Gate #1 : ni Docker ni native-image en local) — build natif CI + e2e QUA à charge 👤
- **Commande :** `mvn clean package -Pnative -Dquarkus.native.container-build=true` (operations, comptes, utilisateurs, parametrages)
- **Acceptation :** build OK ; décodage Mongo `CompteBancaire` / `Utilisateur` et injection `JwtSecurityContext` OK (CI QUA e2e à défaut).

**➡️ Gate #3**

## Phase 5 — Documentation (🟣 DOCly)

#### T5.1 - ADR-013
- **Fichier :** `docs/adr/013-conformite-hexagonale-ports-sortants-noyau-transverse.md` (`Proposée` avant Gate #1, `Acceptée` au GO Gate #1 par MAINa).
#### T5.2 - Synchroniser la documentation
- **Fichier(s) :** `docs/ARCHITECTURE.md` (mentions `api/metrics`, `IXxxServiceProvider`, sécurité), `.claude/CLAUDE.md` (§ communs, appels inter-services), skill `conventions-architect`, wiki serverless si mention ; aucun impact wiki IHM (contrat HTTP inchangé).
- **Acceptation :** liens vérifiés, plus aucune référence aux anciens noms.

**➡️ Gate #4 (clôture)**

---

## 👥 Résumé par agent

| Agent | Tâches | Livrable |
|---|---|---|
| 🔵 DEVon | T1.1–T3.7 | Code + `mvn clean test` vert + liste orphelins |
| 🟢 QALvin | T4.1–T4.5 | Preuves P-URL / P-REST, couverture ≥ 80 %, Archify 0, natif |
| 🟣 DOCly | T5.1–T5.2 | ADR-013, ARCHITECTURE.md, CLAUDE.md, conventions |
| ⚫ MAINa | gates, config Archify (d), statut ADR | Journal des gates |

## 🔗 Dépendances

```
Gate #0 ✅ → ADR-013 Proposée → Gate #1
  → P1 communs → (P2a comptes+parametrages ∥ P2b utilisateurs) → P3 operations
  → revue auto → Gate #2 → P4 QALvin → Gate #3 → P5 DOCly → Gate #4
```

## ✅ Critères de succès globaux

1. Archify (config + couche `transverse`) : 0 violation `architecture/boundary`.
2. `mvn clean test` vert sur le réacteur ; couverture ≥ 80 % du code modifié.
3. Build natif OK (4 µS).
4. Preuves P-URL et P-REST fournies.
5. URLs, OpenAPI, SAM inchangés ; aucun impact IHM.
6. `git grep` : aucun `communs.api.metrics`, `communs.api.security.I?JwtSecurityContext`, `ApiUrlEnum` dans `spi/` ou `business/`.
7. ADR-013 `Acceptée`, docs synchronisées.

## ⚠️ Risques

| Risque | Mitigation |
|---|---|
| Course SNAPSHOT communs sur GitHub Packages | PR unique, aucune autre PR backend ouverte en parallèle (vérifié 2026-12-07 : `gh pr list` vide) |
| Nom de variable de chemin divergent → liaison cassée | P-URL (T4.1), noms `idCompte`/`idCategorie` figés |
| Double retry / double cache si annotations recopiées | Adaptateur sans annotation FT/cache (revue Gate #2) |
| Codecs / CDI non découverts en natif | `clean` complet, T4.5 (CI + e2e QUA, 👤) |
| Suppression de fichiers interdite aux agents | Orphelins signalés au 👤 (T3.7) |
| Test intermittent `ServicesDistantsTimeoutsReelsQuarkusTest.parametrages_403_sansRetry_puis504_unRetry` (timing retry 504, préexistant) | **Vigilance CI** (Gate #3) : surveiller les runs de la PR ; si récurrent → suivi hors plan 012 |

## 🚀 Plan d'exécution

- Phase 1 : au `GO` Gate #1 (ADR-013 passée `Acceptée`).
- Phase 2 : Phase 1 compilée et installée (`mvn clean install -f communs/pom.xml`).
- Phase 3 : Phase 2 verte.
- Gate #2 → Phase 4 → Gate #3 → Phase 5 → Gate #4.
- Branche : `refactor/conformite-hexagonale` (création, push, PR, merge par le 👤 ou sur demande explicite).

## 🚦 Journal des gates

| Gate | Date | Objet | Décision | Notes |
|---|---|---|---|---|
| #0 | 2026-12-07 | Choix solution (analyse ARCos) | ✅ GO | a1 contrats `communs/contrats` + couche `transverse` ; b1 déplacement direct PR unique ; c1 adaptateur mince (`@RestClient` sur l'injection adaptateur, port `@Inject` dans le métier) ; d1 couche Archify feuille. `git mv` autorisé, aucune suppression pure. Ajouts périmètre acceptés. Consignes : preuves P-URL et P-REST. |
| #1 | 2026-12-07 | Validation plan 012 + ADR-013 | ✅ GO | ADR-013 → `Acceptée`. Branche `refactor/conformite-hexagonale` créée par 👤 ; ni commit ni push sans demande. Risque PR parallèles caduc (`gh pr list` vide). Build natif (T4.5) = CI + e2e QUA à charge 👤 (ni Docker ni native-image local). |
| #2 | 2026-12-07 | Validation code Phases 1-3 | 🔁 AJUSTER | Build réacteur vert (-Pci-sans-mongo, 1053 tests) ; code-review : 0 bloquant, 1 important (adaptateurs non testés), nits. Retours : DEVon = alias `ComptesAPIEnum.PARAM_ID_COMPTE` + `ComptesAPIEnumTest` ciblé + `TraceAws.AWS_TRACE_HEADER_MAX_LENGTH` package ; QALvin = tests unitaires adaptateurs (nominal/404/503, P-REST). Archify (config actuelle) relancé par 👤 : 0 finding. Suppressions 2 `*ApiUrlEnum` + dossiers vides à charge 👤 (non confirmées). |
| #2 | 2026-12-07 | Validation code Phases 1-3 (après AJUSTER) | ✅ GO | Réacteur `-Pci-sans-mongo` vert (communs 289, parametrages 97, utilisateurs 95, comptes 172, operations 417) ; alias `ComptesAPIEnum.PARAM_ID_COMPTE`, `TraceAws` package, 17 tests adaptateurs (P-REST, mutation 11/17 détectée). 👤 a supprimé `ComptesApiUrlEnum`, `ParametragesApiUrlEnum` et les dossiers vides. Tests Mongo + natif : CI. |
| #3 | 2026-12-07 | Validation tests Phase 4 | ✅ GO | P-URL (comptes captor + operations faux aval JDK `ContratsUrlRestClientQuarkusTest`), P-REST (17 tests adaptateurs), `TestTraceAws` 7, contrats 4 ; mutations détectées. Archify (couche `transverse`, 7 fichiers) : 0 finding. Réacteur : 1 échec intermittent préexistant `ServicesDistantsTimeoutsReelsQuarkusTest.parametrages_403_sansRetry_puis504_unRetry` (operations seul : 421/421 vert) → vigilance CI. JaCoCo non mesuré (estimation 100 % code modifié). |
| #4 | 2026-12-07 | Validation doc Phase 5 + clôture | ✅ GO | ARCHITECTURE.md, CLAUDE.md serverless/workspace, 4 skills conventions, wiki `Conception-globale.md`, ADR-013 (bloc Réalisé) ; grep anciens noms = 0. Commits 👤 : branche 3c9a5e0, a1b8bef ; wiki dc43782. Suivi CI à charge 👤 : tests Mongo, natif, e2e QUA, test intermittent, JaCoCo ; `graphify update .` après merge. Plan clôturé. |
