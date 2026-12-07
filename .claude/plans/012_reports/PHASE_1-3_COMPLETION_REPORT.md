# Rapport Phases 1-3 — Plan 012 (conformité hexagonale)

**Agent :** DEVon · **Branche :** `refactor/conformite-hexagonale` · **Ni commit ni push.**

## Tâches

| Tâche | Statut | Résumé |
|---|---|---|
| T1.1 | ✅ | `communs/contrats/{ComptesContrat,ParametragesContrat}` (`idCompte`, `idCategorie`, templates `/{nom}`) |
| T1.2 | ✅ | `git mv MetricsLog` → `observabilite/` ; `observabilite/TraceAws` (constantes + `extractAwsTraceRoot`) ; `AbstractAPIInterceptors` délègue |
| T1.3 | ✅ | `git mv IJwtSecurityContext`, `JwtSecurityContext` → `securite/` ; `securite/EnTetesSecurite.HTTP_HEADER_API_KEY` ; `AbstractAPISecurityFilter` délègue (alias conservé) |
| T1.4 | ✅ | Tests communs adaptés (imports, `TestJwtSecurityContext` déplacé en miroir) |
| T2.1 | ✅ | `ComptesAPIEnum` / `ParametragesAPIEnum` délèguent aux contrats ; `PARAM_ID_COMPTE="{idCompte}"` retiré ; `ComptesAPIEnumTest` l.23-24 adapté |
| T2.2 | ✅ | `RegisterPanacheCodecs` (comptes) → `spi/codecs` + 2 tests miroirs |
| T2.3 | ✅ | `RegisterPanacheCodecs` + `UtilisateurPanacheCodec` → `utilisateurs/spi/codecs` + test miroir |
| T3.1 | ✅ | Ports `IComptesDistantPort`, `IParametragesDistantPort` (sans annotation) |
| T3.2 | ✅ | `git mv` → `IComptesRestClient`, `IParametragesRestClient` ; annotations inchangées ; `@Path` sur contrats |
| T3.3 | ✅ | `ComptesServiceAdapter`, `ParametragesServiceAdapter` (`@ApplicationScoped`, `@Inject @RestClient`, délégation pure) |
| T3.4 | ✅ | `BudgetService` / `OperationsService` : `@Inject` des ports, champs `comptesService` / `parametragesService` conservés |
| T3.5 | ✅ | `RequestJWTHeaderFactory`, `AbstractRestClientMetricsFilter`, `TraductionErreursServiceDistantInterceptor` : plus d'import `api` |
| T3.6 | ✅ | Tests existants adaptés (mocks sur ports, RestClient, imports) |
| T3.7 | ✅ | Orphelins listés (voir handoff) |

## Preuves

- `mvn clean install -f communs/pom.xml -Pci-sans-mongo` : BUILD SUCCESS, 289 tests, 0 échec, 0 erreur, 1 skipped.
- `mvn clean test -Pci-sans-mongo` (racine) : BUILD SUCCESS. communs 289 / parametrages 97 / utilisateurs 95 / comptes 172 / operations 400 (0 échec, 0 erreur).
- Tests WireMock existants verts : `ServicesDistantsResilienceQuarkusTest` (12), `ServicesDistantsTimeoutsReelsQuarkusTest` (14), `RestClientMetricsQuarkusTest` (1), `CacheCategoriesTtlCourtQuarkusTest` (4), `RestClientMetricsFilterTest` (5), `CorrelationPropagationEndToEndTest`, `RequestJWTHeaderFactoryTest`.

## Écarts / limites

- Pas de Docker ni MongoDB local : profil Maven existant `ci-sans-mongo` (exclut les tests Mongo réels et désactive Dev Services). Tests non exécutés : `TestMigrationRepository*`, `TestV003InitVersionBudgetsMongo`, `UtilisateurDatabaseAdaptorMongoTest`, `OperationDatabaseAdaptorMongoTest`, `BudgetVersionMongoTest`, `BudgetRestVersionMongoTest` (compilés, adaptés, non exécutés) → CI.
- Alias conservés pour limiter le churn (aucune duplication de valeur) : `AbstractAPIInterceptors.{HTTP_HEADER_AMZN_TRACE_ID, MDC_AWS_TRACE_ID}`, `AbstractAPISecurityFilter.HTTP_HEADER_API_KEY` délèguent à `TraceAws` / `EnTetesSecurite`. `extractAwsTraceRoot` et `AWS_TRACE_HEADER_MAX_LENGTH` déplacés seulement dans `TraceAws`.
- Nouveau tests : aucun (QALvin Phase 4).
- Build natif : non exécuté (CI, 👤).

## Synthèse

Tâches 14/14 ✅. Bloqueurs : aucun. Prochaine étape : revue auto + Gate #2.
