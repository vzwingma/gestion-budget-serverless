package io.github.vzwingma.finances.budget.serverless.services.operations.api;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Updates;
import io.github.vzwingma.finances.budget.serverless.services.operations.api.enums.OperationsAPIEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.BudgetMensuel;
import io.github.vzwingma.finances.budget.serverless.services.operations.spi.OperationDatabaseAdaptor;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.aval.FauxAval;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.aval.ProfilMongoFauxAval;
import io.github.vzwingma.finances.budget.services.communs.api.security.AbstractAPISecurityFilter;
import io.quarkus.mongodb.reactive.ReactiveMongoClient;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.HttpHeaders;
import org.bson.Document;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.Month;
import java.util.ArrayList;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * AP004 T4.2-V (T4.3, ADR-011) : de bout en bout contre un vrai MongoDB (Testcontainers, CI) et un faux service comptes : la réponse JSON d'un
 * {@code GET /budgets/v2/query} ne contient jamais le champ {@code version} du verrou optimiste, même quand le document en base porte une
 * version élevée ; un GET sur un budget existant n'écrit pas (version inchangée).
 *
 * @author QALvin
 */
@QuarkusTest
@TestProfile(ProfilMongoFauxAval.class)
class BudgetRestVersionMongoTest {

    private static final int PORT_COMPTES = FauxAval.port(FauxAval.PROP_PORT_COMPTES);
    /** Compte servi par le faux service comptes ; l'année distingue ce test des autres budgets de la base */
    private static final String COMPTE = "C1";
    private static final int ANNEE = 2101;
    /** Autre année : le mois précédent y est absent (un GET ne ferme alors aucun budget existant) */
    private static final int ANNEE_AUTRE = 2103;

    @Inject
    OperationDatabaseAdaptor adaptor;

    @Inject
    ReactiveMongoClient mongoClient;

    @ConfigProperty(name = "quarkus.mongodb.database")
    String nomBase;

    private FauxAval avalComptes;

    @AfterEach
    void teardown() {
        if (avalComptes != null) {
            avalComptes.close();
        }
    }

    private Response get(int mois, int annee) {
        return given().header(HttpHeaders.AUTHORIZATION, OidcTokenForge.bearer(OidcTokenForge.valid(OidcTokenForge.validClaims())))
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "cle-api-test")
                .when().get(OperationsAPIEnum.BUDGET_BASE + OperationsAPIEnum.BUDGET_QUERY + "?idCompte=" + COMPTE + "&mois=" + mois + "&annee=" + annee)
                .then().extract().response();
    }

    private Document documentBrut(String idBudget) {
        return mongoClient.getDatabase(nomBase).getCollection("budgets", Document.class).find(Filters.eq("_id", idBudget)).collect().first().await().indefinitely();
    }

    @Test
    void getBudget_jsonSansChampVersion_memeSiLeDocumentPorteUneVersionElevee_etAucuneEcriture() throws IOException {
        avalComptes = FauxAval.demarrer(PORT_COMPTES, n -> 200, "{\"id\":\"C1\",\"libelle\":\"Compte\",\"actif\":true,\"proprietaires\":[{\"login\":\"" + OidcTokenForge.VALID_EMAIL + "\"}]}", 0);
        BudgetMensuel budget = new BudgetMensuel();
        budget.setNewBudget(true);
        budget.setIdCompteBancaire(COMPTE);
        budget.setMois(Month.MARCH);
        budget.setAnnee(ANNEE);
        budget.setId(BudgetMensuel.getBudgetId(COMPTE, Month.MARCH, ANNEE));
        budget.setActif(true);
        budget.setDateMiseAJour(LocalDateTime.of(2026, 1, 1, 0, 0));
        budget.setListeOperations(new ArrayList<>());
        adaptor.sauvegardeBudgetMensuel(budget).await().indefinitely();
        mongoClient.getDatabase(nomBase).getCollection("budgets", Document.class)
                .updateOne(Filters.eq("_id", budget.getId()), Updates.set("version", 7L)).await().indefinitely();

        Response reponse = get(3, ANNEE);

        assertEquals(200, reponse.statusCode(), reponse.asString());
        String json = reponse.asString();
        assertFalse(json.contains("\"version\""), "la version du verrou optimiste ne doit jamais sortir dans le JSON : " + json);
        assertEquals(budget.getId(), reponse.jsonPath().getString("id"));
        assertNotNull(reponse.jsonPath().getList("listeOperations"), "contrat inchangé : " + json);
        // le GET n'a pas réécrit le budget existant (M-1 absent : report inchangé)
        assertEquals(7L, ((Number) documentBrut(budget.getId()).get("version")).longValue());
    }

    @Test
    void getBudgetNouveau_cree_jsonSansChampVersion_versionZeroEnBase() throws IOException {
        avalComptes = FauxAval.demarrer(PORT_COMPTES, n -> 200, "{\"id\":\"C1\",\"libelle\":\"Compte\",\"actif\":true,\"proprietaires\":[{\"login\":\"" + OidcTokenForge.VALID_EMAIL + "\"}]}", 0);

        Response reponse = get(1, ANNEE_AUTRE);

        assertEquals(200, reponse.statusCode(), reponse.asString());
        assertFalse(reponse.asString().contains("\"version\""), reponse.asString());
        Document enBase = documentBrut(BudgetMensuel.getBudgetId(COMPTE, Month.JANUARY, ANNEE_AUTRE));
        assertEquals(0L, ((Number) enBase.get("version")).longValue(), "un budget créé par un GET démarre à la version 0");

        // second GET : aucune écriture
        assertEquals(200, get(1, ANNEE_AUTRE).statusCode());
        assertEquals(0L, ((Number) documentBrut(BudgetMensuel.getBudgetId(COMPTE, Month.JANUARY, ANNEE_AUTRE)).get("version")).longValue());
    }
}
