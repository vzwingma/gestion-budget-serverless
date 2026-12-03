# TB.2 — Tests OpenAPI (plan 008, Phase B) — rapport QALvin

**Statut :** DONE (branche `fix/openapi-definition`, code TB.1 = f6961f9)

## Fichiers modifiés (tests uniquement)
- `comptes/.../services/comptes/api/OpenApiSchemaVersionTest.java`
- `operations/.../services/operations/api/OpenApiSchemaVersionTest.java`
- `parametrages/.../serverless/api/OpenApiSchemaVersionTest.java`
- `utilisateurs/.../services/utilisateurs/api/OpenApiSchemaVersionTest.java`

## Tests ajoutés (+2 par module, via `GET /q/openapi` JSON)
1. `schemaOpenApi_info_titreDescriptionContactLicence` : `info.title` exact du module, `info.description`, `info.contact.name/email` (Vincent Zwingmann / vincent.zwingmann@github.com), `info.license.name/url` (Apache 2.0 / apache.org LICENSE-2.0).
2. `schemaOpenApi_tags_globauxEtOperationTaguee` : `tags.name` contient `application` + tag module ; au moins une opération (`paths.*.*.tags`) porte le tag du module.
   `info.version` = `quarkus.application.version` : test existant conservé.

| Module | info.title | info.description | tag module |
|---|---|---|---|
| comptes | Gestion de Budgets : µService de comptes | API du service de comptes | operations |
| operations | Gestion de Budgets : µService d'opérations | API du service de budgets | operations |
| parametrages | Gestion de Budgets : µService de paramétrages | API du service de budgets | parametrages |
| utilisateurs | Gestion de Budgets : µService des utilisateurs | API du service d'utilisateurs | operations |

## Preuves
`mvn -B -Pci-sans-mongo clean install` (racine) : BUILD SUCCESS, aucun BindException.
| Module | Avant | Après |
|---|---|---|
| communs | 289 (1 skip) | 289 (1 skip) |
| parametrages | 95 | 97 |
| utilisateurs | 93 | 95 |
| comptes | 170 | 172 |
| operations | 394 | 396 |
OpenApiSchemaVersionTest : 3 tests verts dans chacun des 4 modules. Aucun test ignoré ajouté.

## Détection de régression
Mutation : `quarkus.smallrye-openapi.info-title` commenté dans `parametrages/src/main/resources/application.properties`.
Résultat : `schemaOpenApi_info_titreDescriptionContactLicence` ROUGE — `JSON path info.title doesn't match. Expected: Gestion de Budgets : µService de paramétrages / Actual: parametrages API`.
Restauration : copie byte-à-byte (`cmp` identique, sha256 OK). Relance ensuite verte (3/3). Mutation contact (communs) non jouée (info-title suffit, demande « ou »).

## Code/config de production
Inchangés (seule mutation temporaire ci-dessus, restaurée à l'identique).

```yaml
handoff:
  agent: QALvin
  task: TB.2
  status: done
  branch: fix/openapi-definition
  files: [4 x OpenApiSchemaVersionTest.java]
  tests: {communs: "289/1skip", parametrages: 97, utilisateurs: 95, comptes: 172, operations: 396}
  regression_proof: "info-title retiré (parametrages) -> test rouge, restauré identique"
  risks: []
  next: DOCly (docs/ARCHITECTURE.md config OpenAPI) puis gate groupé
```
