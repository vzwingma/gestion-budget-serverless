# Rapport Phase 4 — Plan 012 (QALvin) — T4.1, T4.2 (anticipée), T4.3

**Agent :** QALvin · **Ni commit ni push · aucun code de prod modifié.**

## Tâches

| Tâche | Statut | Résumé |
|---|---|---|
| T4.2 | ✅ | `ComptesServiceAdapterTest` (6) + `ParametragesServiceAdapterTest` (11) : délégation, 404, 503, transitoire, id null/vide, appel unique |
| T4.1 | ✅ | P-URL : `ComptesResourceTest#testGetCompteUtilisateur_variableDeCheminTransmiseAuService` (captor) ; `ContratsUrlRestClientQuarkusTest` (4, faux aval JDK `HttpServer`, WireMock absent du projet) |
| T4.3 | ✅ | `TestTraceAws` 1 → 7 tests ; `TestComptesContrat` (2) ; `TestParametragesContrat` (2) |

## Preuves

- Détection adaptateurs : double appel client -> 6/6 KO (Comptes) ; `getCategories` renvoyant `nullItem` -> 5/11 KO. Prod rétabli (diff vide).
- Détection P-URL : `COMPTES_ID` et `PARAMS_CATEGORIE_ID` mutés en `/{{nom}}` (communs, réinstallé en local) -> contrats 2+2 KO ; `ComptesResourceTest` 2 KO ; `ContratsUrlRestClientQuarkusTest` 4/4 en erreur (`UriBuilder failed to create URI`). Prod rétabli, `git diff` vide, communs réinstallé.
- Constat `TraceAws` : un CR/LF final isolé est retiré par `strip()` -> Root propre retourné (pas null). CR/LF intercalé -> null. Comportement sûr, test aligné.

## Passe racine `mvn clean install -o -Pci-sans-mongo`

| Module | Tests | Échecs | Ignorés |
|---|---|---|---|
| communs | 299 | 0 | 1 |
| parametrages | 97 | 0 | 0 |
| utilisateurs | 95 | 0 | 0 |
| comptes | 173 | 0 | 0 |
| operations | 421 | 1 (flaky) | 0 |

Échec : `ServicesDistantsTimeoutsReelsQuarkusTest.parametrages_403_sansRetry_puis504_unRetry` (test préexistant, non modifié). Passe 2/2 seul (14/14). Instabilité de timing probable (retry sur 504). Build operations donc non vert sur ce run ; jar operations non produit.

## Couverture

JaCoCo non mesuré (profil ci-sans-mongo). Estimation : adaptateurs 100 % (délégation sans branche), contrats 100 %, `TraceAws` toutes branches de `extractAwsTraceRoot` exercées.
