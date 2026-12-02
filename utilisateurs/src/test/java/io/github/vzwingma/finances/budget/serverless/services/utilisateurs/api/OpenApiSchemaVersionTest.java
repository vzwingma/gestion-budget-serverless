package io.github.vzwingma.finances.budget.serverless.services.utilisateurs.api;

import io.quarkus.test.junit.QuarkusTest;
import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * AP004 T2.7 : le schéma OpenAPI réellement servi par {@code /q/openapi} porte la version de l'application, et jamais
 * le littéral non résolu {@code ${quarkus.application.version}}.
 * <p>
 * AP008 TB.2 : le schéma porte aussi titre, description, contact, licence et tags configurés via
 * {@code quarkus.smallrye-openapi.info-*} et {@code @Tag} (et non l'ancienne {@code @OpenAPIDefinition} ignorée).
 */
@QuarkusTest
class OpenApiSchemaVersionTest {

    @Test
    void schemaOpenApi_infoVersion_estLaVersionDeLApplication() {
        String versionApplication = ConfigProvider.getConfig().getValue("quarkus.application.version", String.class);
        assertNotNull(versionApplication);
        assertFalse(versionApplication.contains("${"), versionApplication);

        given().accept("application/json")
                .when().get("/q/openapi")
                .then().statusCode(200)
                .body("info.version", equalTo(versionApplication))
                .body("info.version", not(containsString("${")))
                .body("info.version", not(equalTo("${quarkus.application.version}")));
    }

    @Test
    void schemaOpenApi_info_titreDescriptionContactLicence() {
        given().accept("application/json")
                .when().get("/q/openapi")
                .then().statusCode(200)
                .body("info.title", equalTo("Gestion de Budgets : µService des utilisateurs"))
                .body("info.description", equalTo("API du service d'utilisateurs"))
                .body("info.contact.name", equalTo("Vincent Zwingmann"))
                .body("info.contact.email", equalTo("vincent.zwingmann@github.com"))
                .body("info.license.name", equalTo("Apache 2.0"))
                .body("info.license.url", equalTo("https://www.apache.org/licenses/LICENSE-2.0.html"));
    }

    @Test
    void schemaOpenApi_tags_globauxEtOperationTaguee() {
        given().accept("application/json")
                .when().get("/q/openapi")
                .then().statusCode(200)
                .body("tags.name", hasItems("application", "operations"))
                // au moins une opération (chemin + verbe) porte le tag du module
                .body("paths.collect { p -> p.value.collect { v -> v.value instanceof Map ? v.value.tags : null } }.flatten()",
                        hasItem("operations"));
    }
}
