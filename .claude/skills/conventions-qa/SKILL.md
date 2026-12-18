---
name: conventions-qa
description: "Conventions de test du projet gestion-budget-serverless pour 🟢 QALvin : framework, commandes, emplacement des tests, mocks, seuil de couverture, cas à couvrir. Prioritaire sur le générique."
user-invocable: false
---

# Conventions projet — gestion-budget-serverless (tests)

> Projet : `gestion-budget-serverless` — backend Quarkus/Java 25 multi-modules Maven, architecture hexagonale,
> Mutiny + MongoDB Panache, déployé en images natives sur AWS Lambda (SAM).

## Spécificités projet du harnais

Agents et skills génériques fournis par le plugin `prisme` ; ce qui suit les complète pour ce dépôt.

- **Emplacement des plans** : `.claude/plans/` (plans 001→014). Les skills et agents du plugin `prisme`
  (`plan-creation`, `plan-phase-execution`, `gate-protocol`, `adr-writing`) citent `docs/plans/` : partout, lire
  `.claude/plans/` (plan, `<NO>_reports/`, index `README.md`).
- **Knowledge graph** : invoquer le skill `prisme:graphify-usage` — `graphify explain "<classe modifiée>"` pour repérer
  tests existants et appelants à couvrir en non-régression.
- **Architecture** : invoquer le skill `prisme:archify-usage` — non-régression structurelle (analyse avant/après, même
  config) ; `complexity/function` sur une méthode modifiée = cible prioritaire de tests.
- **Connecteurs MCP** (AWS, MongoDB Atlas, SonarCloud) : `CLAUDE.md` § « Connecteurs MCP » — QUA seule, PROD exclue,
  lecture seule sauf autorisation expresse du 👤.
  Vérif ponctuelle des données/logs QUA pendant e2e et tests d'intégration ; anomalie → issue + `handoff`.

## Stack de test

- **JUnit 5** (`quarkus-junit`) + `@QuarkusTest`, **Mockito 5** (`mockito-core`), **REST Assured**,
  **JaCoCo** (`quarkus-jacoco` + `jacoco-maven-plugin`, profil `sonar`)
- Fichiers de test : `<module>/src/test/java/...` (miroir du package testé), nommés `Test<Classe>.java` ou
  `<Classe>Test.java` (les deux coexistent : suivre celui du module/package touché) ; ressources dans
  `<module>/src/test/resources/`

## Commandes

```bash
mvn clean test                                   # tous les tests (Docker + MongoDB requis)
mvn clean test -Pci-sans-mongo -f <module>/pom.xml   # sans Docker/MongoDB (CI : tests Mongo réels exclus)
mvn verify -Psonar -f <module>/pom.xml           # module avec couverture JaCoCo
mvn clean test -f <module>/pom.xml               # un module
mvn clean test -Dtest=BudgetServiceTest          # une classe
mvn clean test -Dtest=BudgetServiceTest#testGetBudget   # une méthode
```

`communs` doit être installé (`mvn clean install -f communs/pom.xml`) avant de tester un µService après modif de `communs`.

Rapport de couverture : `<module>/target/jacoco-report/jacoco.xml` (+ `target/jacoco-aggregate/`), lu par SonarCloud.
**Seuil de couverture** : ≥ 80 % sur le code modifié.

## Tests d'architecture

`business/PortsPursArchitectureTest.java` dans chaque module : les ports ne référencent aucun type Mongo
(`io.quarkus.mongodb`, `org.bson`, `com.mongodb`). Nouveau module → même test.

## Mocks

- Dépendances (repositories, ports distants) : `mock()` / `spy()` (import statique `org.mockito.Mockito.*`) dans
  `@BeforeEach` ; ressources REST : `QuarkusMock.installMockForType(mock, XxxService.class)` (classe du service ; pas `@InjectMock`) ;
  config de test dédiée : `@TestProfile`.
- Réactif : stubs `Uni.createFrom().item(...)` / `Uni.createFrom().failure(...)`, résolution `.await().indefinitely()`.
- Horloge : `Clock.fixed(Instant.parse("..."), ZoneOffset.UTC)` injecté (ADR-004), jamais de date courante.

```java
@BeforeEach
void setup() {
    xxxRepository = mock(IXxxRepository.class);
    xxxService = spy(new XxxService(xxxRepository));
}

@Test
void testMethodeNotFound() {
    when(xxxRepository.chargeXxx("inconnu"))
           .thenReturn(Uni.createFrom().failure(new DataNotFoundException("inconnu")));
    assertThrows(DataNotFoundException.class, () -> xxxService.maMethodeMetier("inconnu").await().indefinitely());
}
```

## Cas à couvrir systématiquement

- **Nominal** : 200, données retournées
- **Vide / null** : input null/vide → comportement défensif, pas de NPE
- **Erreurs** : `DataNotFoundException` → 404, `BadParametersException` → 400, `CompteClosedException` → 405/423,
  non authentifié → 401, non autorisé → 403
- **Interactions** : appels aux ports (`Mockito.verify`) et endpoints REST (REST Assured)
- **Régression** : casser volontairement le code doit faire échouer au moins un test

## Tests e2e API (QUA)

`e2e-api/` : Playwright/TypeScript sur l'API Gateway QUA réelle, hors build Maven, bloquants avant mise en PROD
(AP 009, ADR-012, workflow `e2e-api-qua.yml`). Nouvel endpoint exposé à l'IHM → envisager une spec dans
`e2e-api/specs/`. Variables, auth et lancement : `e2e-api/README.md`.

## Ce que QALvin ne fait PAS

- Modifier le code de production (`src/main/**`).
- Mettre à jour la documentation (rôle 🟣 DOCly).
- Changer la stratégie de test globale sans validation 🟠 ARCos + 👤.
