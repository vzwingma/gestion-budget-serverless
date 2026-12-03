# TA.2 — Tests NPE opération sans sous-catégorie (QALvin)

**Statut :** DONE — branche `fix/npe-operation-sans-sscategorie` (code TA.1 inchangé, sha256 vérifié identique après mutation)

## Tests ajoutés (+4, operations : 394 -> 398)
| Classe | Test | Vérifie |
|---|---|---|
| `BudgetDataUtilsTest` | `testIsSsCategorieRemboursable` | null, id null -> false ; id remboursable -> true ; id non remboursable -> false |
| `BudgetServiceTest` | `testCreateOperationSansSsCategorie_succesSansAppelRemboursement` | création OK ; `getSsCategorieParId` jamais appelé ; soldes (-50 / 73), total catégorie présent, absente des totaux sous-catégorie et type |
| `BudgetServiceTest` | `testUpdateOperationSansSsCategorie_succesSansAppelRemboursement` | modification (même id) OK, remplacement sans doublon, aucun appel paramétrage, soldes -50 / -50 |
| `BudgetsResourceTest` | `testCreateOperationSansSsCategorie_200` | POST JSON sans `ssCategorie` -> 200 ; service reçoit `ssCategorie == null` |

## Preuves
- `mvn -B -Psonar,ci-sans-mongo clean verify -pl operations -am` : BUILD SUCCESS (communs 289, 1 ignoré préexistant ; operations 398, 0 échec, 0 ignoré).
- `mvn -B -Pci-sans-mongo clean install` racine : BUILD SUCCESS (6 modules).
- JaCoCo `BudgetDataUtils` : LINE 135/144 couvertes, BRANCH 70/96, METHOD 25/25 ; `isSsCategorieRemboursable` : LINE 4/4, BRANCH 4/4.
- Régression : garde null retirée temporairement -> 3 tests rouges (NPE `Cannot invoke ...Categorie.getId() because "sousCategorieOperation" is null`) : `BudgetDataUtilsTest.testIsSsCategorieRemboursable`, `BudgetServiceTest.testCreateOperationSansSsCategorie_succesSansAppelRemboursement`, `BudgetServiceTest.testUpdateOperationSansSsCategorie_succesSansAppelRemboursement`. Fichier restauré : sha256 identique (`f7121d4d...ff53981`), `cmp` identique, retest vert.

## Limites / notes
- Le test REST mocke `BudgetService` (comme les tests existants) : il reste vert sans la garde (mutation) ; il prouve la désérialisation sans `ssCategorie` + 200 + transmission. La non-régression NPE est portée par les tests `BudgetService` (service réel, dépendances mockées).
- Ports : `BindException` sur 8081 à 2 reprises (JVM surefire d'une autre session, PID 44744) ; builds relancés après libération du port.
- Fichier parasite hors worktree créé par erreur : `gestion-budget-workspace/scratch_verify.log` (log mvn) ; à supprimer par le 👤 (suppression interdite aux agents).
