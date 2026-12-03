# Plan d'Action 008 — Corrections hors plan : NPE opération sans sous-catégorie, `@OpenAPIDefinition` ignorée

**Date création :** 2026-12-01
**Statut :** 🏁 Clôturé — gate de validation groupé A + B + C GO 2026-12-03 (push, PR et merge par le 👤)
**Porteur :** ⚫ MAINa
**Origine :** points restants après la clôture du plan 004 (dette « `@OpenAPIDefinition` non appliquée », NPE remontée par le 👤). Volet IHM associé : plan IHM 013, tâche C1 (message du 503 d'authentification), dépôt `gestion-budget-ihm`.
**ADR :** aucun (correctifs sans décision d'architecture).

---

## Objectif global

Corriger deux défauts antérieurs, sans changement de contrat d'API :
- **A** : une création ou modification d'opération **sans sous-catégorie** renvoie 500 (NPE) au lieu d'être traitée.
- **B** : la configuration OpenAPI de chaque service (`@OpenAPIDefinition` des classes `OpenAPIConfig`) n'apparaît pas dans `/q/openapi` (titre par défaut « `<module>` API », ni description, ni contact, ni licence, ni tags).

## Décisions 👤 (Gate #1 groupé, 2026-12-01)

| # | Sujet | Décision |
|---|---|---|
| A | Opération sans sous-catégorie | **A1** : `isSsCategorieRemboursable(null)` → `false` ; opération acceptée (200), traitée comme `calculSoldes` le fait déjà (soldes et total par catégorie ; hors totaux par sous-catégorie et par type, WARN). Contrat inchangé. **Pas** de complément `etat` / `valeur` nuls, **pas** de règle spéciale pour la catégorie |
| B | OpenAPI | **B1** : configuration standard `quarkus.smallrye-openapi.info-*` (titre et description par module, contact et licence communs) + `@Tag` sur les ressources. **Pas** de `servers`. Classes `OpenAPIConfig` vidées ou annotées comme inutiles, **non supprimées** (suppression par le 👤) |
| Org. | Branches | 2 branches serverless en parallèle depuis `docs/ap008-cadrage` ; 1 branche IHM `fix/ihm-013-message-503-auth` (plan IHM 013). **Un seul gate de validation groupé** (code + tests + doc, A + B + C) |

## Phase A — NPE opération sans sous-catégorie (branche `fix/npe-operation-sans-sscategorie`)

### Contexte (analyse MAINa)
- `BudgetService.ecritureOperationDansBudget` (l. ~794, commun à `POST /budgets/v2/{idBudget}/operations` et `POST …/operations/{idOperation}`) appelle `BudgetDataUtils.isSsCategorieRemboursable(ligneOperation.getSsCategorie())`, qui déréférence l'argument sans contrôle (`BudgetDataUtils.java` l. ~395) → NPE synchrone → 500.
- `calculSoldes` (`OperationsService` l. 82-199) et `addOrReplaceOperation` (l. 229) tolèrent déjà une sous-catégorie absente.
- L'IHM impose la sous-catégorie (`OperationDetailCategories.component.tsx` l. 124) : cas d'appel direct ou d'autre client.

#### TA.1 — Garde null (DEVon)
- **Fichier :** `operations/.../utils/BudgetDataUtils.java` (`isSsCategorieRemboursable`) ; aucun autre changement fonctionnel.
- **Acceptation :** `null` (et sous-catégorie sans id) → `false` ; build `-Pci-sans-mongo` vert.

#### TA.2 — Tests (QALvin)
- `BudgetDataUtils` : `null`, id `null`, id remboursable, id non remboursable.
- `BudgetService` : création et modification d'une opération sans sous-catégorie → succès, aucun appel au cache des catégories pour le remboursement, totaux attendus (soldes et catégorie ; absente des totaux par sous-catégorie et par type).
- `BudgetsResourceTest` (ou équivalent REST) : `POST` sans `ssCategorie` → **200** (et non 500).
- **Preuve de régression :** retrait temporaire de la garde → test rouge (NPE / 500), restauré ensuite.

## Phase B — `@OpenAPIDefinition` ignorée (branche `fix/openapi-definition`)

### Contexte (analyse MAINa)
- Schéma généré pour `comptes` (`-Dquarkus.smallrye-openapi.store-schema-directory`) : `info` = `title: comptes API`, `version: 26.0.0-SNAPSHOT` seulement ; aucun tag.
- Les 4 `*/config/OpenAPIConfig.java` sont des beans `@ApplicationScoped` ; aucune sous-classe de `jakarta.ws.rs.core.Application` dans le dépôt. Cause très probable : SmallRye OpenAPI ne lit `@OpenAPIDefinition` de niveau classe que sur une `Application` JAX-RS (ou au niveau package). **À confirmer par DEVon** (dump avant / après).
- Seule propriété existante : `quarkus.smallrye-openapi.info-version` (communs, `microprofile-config.properties` l. 78).

#### TB.1 — Configuration OpenAPI (DEVon)
- `communs/src/main/resources/META-INF/microprofile-config.properties` : `info-contact-name`, `info-contact-email`, `info-license-name`, `info-license-url` (valeurs reprises à l'identique des `OpenAPIConfig`).
- `<module>/src/main/resources/application.properties` ×4 : `quarkus.smallrye-openapi.info-title` et `info-description` (valeurs reprises des `OpenAPIConfig`).
- `@Tag` sur les classes `*Resource` (tags repris des `OpenAPIConfig`).
- `OpenAPIConfig` ×4 : annotation retirée ou classe annotée `@Deprecated` avec commentaire « inutile, configuration dans application.properties (AP008) — suppression par le 👤 » ; **aucune suppression de fichier**.
- Aucun `servers`. Respect du piège ADR-009 : pas la même clé préfixée dans `communs` et non préfixée dans un module.
- **Acceptation :** dump du schéma des 4 modules avant / après : seules `info` et `tags` changent (chemins et schémas identiques) ; `mvn -Pci-sans-mongo clean install` racine vert.

#### TB.2 — Tests (QALvin)
- Étendre les 4 `OpenApiSchemaVersionTest` : `info.title` propre au module, `info.description`, `info.contact.name/email`, `info.license.name/url`, présence des tags ; `info.version` toujours vérifiée.
- **Preuve de régression :** retrait temporaire d'une propriété `info-title` → test rouge, restauré ensuite.

## Documentation (DOCly, avant le gate groupé)
- `docs/ARCHITECTURE.md` : configuration OpenAPI (propriétés `info-*`, tags, `OpenAPIConfig` inutiles) ; tolérance de l'opération sans sous-catégorie (codes HTTP inchangés). Dette Phase 2 du plan 004 (« `@OpenAPIDefinition` non appliquée ») marquée résolue dans ce plan.

## Dépendances et ordre
```
docs/ap008-cadrage ──┬──► fix/npe-operation-sans-sscategorie : TA.1 (DEVon) → TA.2 (QALvin) ──┐
                     └──► fix/openapi-definition : TB.1 (DEVon) → TB.2 (QALvin) ────────────┼──► Doc (DOCly) ──► Gate groupé (A + B + C)
IHM : fix/ihm-013-message-503-auth : C1 (DEVon → QALvin) ────────────────────────────────────┘
```
- Les deux branches serverless touchent des fichiers disjoints (`operations` vs `communs` + 4 modules). Aucune autre PR ne touche `communs` pendant B ; `mvn clean install` depuis la racine.

## Critères de succès globaux
1. `POST` d'opération sans sous-catégorie → 200 (test REST), plus aucune NPE.
2. `/q/openapi` des 4 services : titre, description, contact, licence et tags conformes ; version inchangée ; chemins et schémas identiques.
3. Builds `-Pci-sans-mongo` verts ; aucune modification de contrat (`*APIEnum`, DTO).
4. Preuves de régression pour A et B.

## Risques
| # | Risque | Parade |
|---|---|---|
| R1 | La cause B n'est pas celle supposée | Dump avant / après en tête de TB.1 ; retour au gate si B1 ne suffit pas |
| R2 | Propriété `info-*` mal prise en compte en natif | Propriétés de build standard ; vérification sur le build natif CI de la PR |
| R3 | Opérations sans sous-catégorie invisibles dans les analyses par sous-catégorie | Comportement déjà existant de `calculSoldes`, accepté (A1) |

## 🚦 Journal des gates

| Gate | Date | Objet | Décision | Notes |
|---|---|---|---|---|
| #1 (groupé) | 2026-12-01 | Cadrage A + B + C | ✅ GO | A1, B1, C1 (plan IHM 013) ; pas de complément `etat`/`valeur` ; pas de `servers` ; `OpenAPIConfig` non supprimées ; 2 branches serverless + 1 IHM ; un seul gate de validation groupé |
| Validation groupée (#2→#4) | 2026-12-03 | Code + tests + doc A + B + C | ✅ GO | A : 62be32e, 884aa1d, 762154a (`fix/npe-operation-sans-sscategorie`). B : f6961f9, cc0a23e, fc30923 + ce journal (`fix/openapi-definition`). C1 (IHM `fix/ihm-013-message-503-auth`) : b32edf0, 79e259c, 653f6ef, b909c73, cc5dfd4 (docstrings), e0ec052 (journal 013). Rapports : `008_reports/TA_2_TESTS_REPORT.md`, `008_reports/TB_2_TESTS_REPORT.md` |
