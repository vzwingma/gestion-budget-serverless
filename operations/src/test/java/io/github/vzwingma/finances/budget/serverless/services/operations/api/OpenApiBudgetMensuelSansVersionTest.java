package io.github.vzwingma.finances.budget.serverless.services.operations.api;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;

/**
 * AP004 T4.2-V (T4.3, ADR-011) : le schéma OpenAPI réellement servi par {@code /q/openapi} est inchangé par l'ajout de la {@code version}
 * de verrou optimiste : le schéma {@code BudgetMensuel} ne l'expose pas (le contrat IHM est identique à celui d'avant le verrou).
 *
 * @author QALvin
 */
@QuarkusTest
class OpenApiBudgetMensuelSansVersionTest {

    @Test
    void schemaBudgetMensuel_neExposePasLaVersion_etGardeSesChampsHistoriques() {
        given().accept("application/json")
                .when().get("/q/openapi")
                .then().statusCode(200)
                .body("components.schemas.BudgetMensuel.properties", not(hasKey("version")))
                .body("components.schemas.BudgetMensuel.properties", hasKey("id"))
                .body("components.schemas.BudgetMensuel.properties", hasKey("mois"))
                .body("components.schemas.BudgetMensuel.properties", hasKey("annee"))
                .body("components.schemas.BudgetMensuel.properties", hasKey("actif"))
                .body("components.schemas.BudgetMensuel.properties", hasKey("dateMiseAJour"))
                .body("components.schemas.BudgetMensuel.properties", hasKey("idCompteBancaire"))
                .body("components.schemas.BudgetMensuel.properties", hasKey("listeOperations"))
                .body("components.schemas.BudgetMensuel.properties", hasKey("soldes"));
    }
}
