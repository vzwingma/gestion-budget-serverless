package io.github.vzwingma.finances.budget.serverless.services.operations.api;

import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.MockControleProprietaire;
import io.github.vzwingma.finances.budget.serverless.services.operations.api.enums.OperationsAPIEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.BudgetService;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.OperationsService;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.BudgetMensuel;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.ProjectionBudgetSoldes;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.MockDataBudgets;
import io.github.vzwingma.finances.budget.services.communs.api.security.AbstractAPISecurityFilter;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.HttpHeaders;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.containsStringIgnoringCase;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;


@QuarkusTest
class BudgetsResourceTest {

    @Inject
    BudgetService budgetService;

    @Inject
    ObjectMapper objectMapper;

    @BeforeAll
    static void init() {
        QuarkusMock.installMockForType(mock(BudgetService.class), BudgetService.class);
        QuarkusMock.installMockForType(mock(OperationsService.class), OperationsService.class);
        MockControleProprietaire.installerToujoursProprietaire();
    }

    @Test
    void testInfoEndpoint() {
        given()
                .when().get(OperationsAPIEnum.BUDGET_BASE + "/_info")
                .then()
                .statusCode(200)
                .body(containsStringIgnoringCase("rations"));
    }

    /**
     * POST Set Actif OperationsApiUrlEnum.BUDGET_ETAT
     */
    @Test
    void testSetEtatActif() {
        // Init des données
        when(budgetService.setBudgetActif(anyString(), anyBoolean()))
                .thenReturn(Uni.createFrom().item(MockDataBudgets.getBudgetActifCompteC1et1operationPrevue()));
        // Test
        String url = OperationsAPIEnum.BUDGET_BASE
                + OperationsAPIEnum.BUDGET_ETAT.replace(OperationsAPIEnum.PARAM_ID_BUDGET, "1") + "?actif=true";

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                    .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                    .header(HttpHeaders.CONTENT_TYPE, "application/json")
                    .header(HttpHeaders.ACCEPT, "application/json")
                .body("{}")
                .when().post(url)
                .then()
                .statusCode(200)
                .body(Matchers.containsString("true"));
    }

    /**
     * Test OperationsApiUrlEnum.BUDGET_ETAT
     */
    @Test
    void testIsActifOK() {
        // Init des données
        when(budgetService.isBudgetMensuelActif(anyString()))
                .thenReturn(Uni.createFrom().item(Boolean.TRUE));
        // Test
        String url = OperationsAPIEnum.BUDGET_BASE
                + OperationsAPIEnum.BUDGET_ETAT.replace(OperationsAPIEnum.PARAM_ID_BUDGET, "1")
                + "?actif=true";

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when()
                .get(url)
                .then()
                .statusCode(200)
                .body(Matchers.containsString("true"));
    }

    @Test
    void testIsActifNOK() {
        // Init des données
        when(budgetService.isBudgetMensuelActif(anyString()))
                .thenReturn(Uni.createFrom().item(Boolean.FALSE));
        // Test
        String url = OperationsAPIEnum.BUDGET_BASE
                + OperationsAPIEnum.BUDGET_ETAT.replace(OperationsAPIEnum.PARAM_ID_BUDGET, "1")
                + "?actif=true";

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader()).header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when()
                .get(url)
                .then()
                .statusCode(200)
                .body(Matchers.containsString("false"));
    }

    @Test
    void testIsActifParametreAbsent_estRefuse() {
        String url = OperationsAPIEnum.BUDGET_BASE
                + OperationsAPIEnum.BUDGET_ETAT.replace(OperationsAPIEnum.PARAM_ID_BUDGET, "1");

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(url)
                .then().statusCode(400);
    }

    @Test
    void testIsActifParametreFalse_estRefuse() {
        String url = OperationsAPIEnum.BUDGET_BASE
                + OperationsAPIEnum.BUDGET_ETAT.replace(OperationsAPIEnum.PARAM_ID_BUDGET, "1") + "?actif=false";

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(url)
                .then().statusCode(400);
    }

    @Test
    void testGetBudgetsUtilisateurById() {
        // Init des données
        when(budgetService.getBudgetMensuel(anyString()))
                .thenReturn(Uni.createFrom().item(MockDataBudgets.getBudgetActifCompteC1et1operationPrevue()));
        // Test
        String url = OperationsAPIEnum.BUDGET_BASE
                + OperationsAPIEnum.BUDGET_ID.replace(OperationsAPIEnum.PARAM_ID_BUDGET, "1");

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader()).header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when()
                .get(url)
                .then()
                .statusCode(200)
                .body(Matchers.containsString("TEST1"));
    }

    @Test
    void budgetRetourneDatesLisiblesEtConserveLeursValeurs() {
        BudgetMensuel budget = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        LocalDateTime miseAJour = LocalDateTime.of(2026, 2, 11, 12, 34, 56);
        LocalDateTime creation = LocalDateTime.of(2026, 2, 10, 9, 8, 7);
        LocalDateTime modification = LocalDateTime.of(2026, 2, 11, 10, 11, 12);
        budget.setDateMiseAJour(miseAJour);
        LigneOperation operation = budget.getListeOperations().getFirst();
        operation.getAutresInfos().setDateCreate(creation);
        operation.getAutresInfos().setDateMaj(modification);
        operation.getAutresInfos().setDateOperation(LocalDate.of(2026, 2, 10));
        operation.setMensualite(new LigneOperation.Mensualite());
        operation.getMensualite().setDateFin(LocalDate.of(2026, 12, 31));
        // Le service métier est mocké ; la sérialisation HTTP Quarkus reste réelle.
        when(budgetService.getBudgetMensuel(anyString())).thenReturn(Uni.createFrom().item(budget));

        var response = given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(OperationsAPIEnum.BUDGET_BASE
                        + OperationsAPIEnum.BUDGET_ID.replace(OperationsAPIEnum.PARAM_ID_BUDGET, "1"))
                .then().statusCode(200).extract().response();

        BudgetMensuel relu = objectMapper.readValue(response.asString(), BudgetMensuel.class);
        assertEquals(miseAJour, relu.getDateMiseAJour());
        assertEquals(creation, relu.getListeOperations().getFirst().getAutresInfos().getDateCreate());
        assertEquals(modification, relu.getListeOperations().getFirst().getAutresInfos().getDateMaj());
        assertEquals("2026-02-11T12:34:56", response.jsonPath().getString("dateMiseAJour"));
        assertEquals("2026-02-10T09:08:07", response.jsonPath().getString("listeOperations[0].autresInfos.dateCreate"));
        assertEquals("2026-02-11T10:11:12", response.jsonPath().getString("listeOperations[0].autresInfos.dateMaj"));
        assertEquals("2026-02-10", response.jsonPath().getString("listeOperations[0].autresInfos.dateOperation"));
        assertEquals("2026-12-31", response.jsonPath().getString("listeOperations[0].mensualite.dateFin"));
    }

    @Test
    void datesJsonSontDeserialiseesAvecNullEtChampsAbsents() {
        String json = """
                {"mois":"FEBRUARY","annee":2026,"idCompteBancaire":"C1",
                 "listeOperations":[
                   {"autresInfos":{"dateOperation":"2026-02-10"},
                    "mensualite":{"dateFin":"2026-12-31"}},
                   {"autresInfos":{"dateOperation":null},"mensualite":{"dateFin":null}},
                   {"autresInfos":{},"mensualite":{}}
                 ]}
                """;

        BudgetMensuel budget = objectMapper.readValue(json, BudgetMensuel.class);

        LigneOperation operation = budget.getListeOperations().getFirst();
        assertEquals(LocalDate.of(2026, 2, 10), operation.getAutresInfos().getDateOperation());
        assertEquals(LocalDate.of(2026, 12, 31), operation.getMensualite().getDateFin());
        for (int i = 1; i < 3; i++) {
            assertNull(budget.getListeOperations().get(i).getAutresInfos().getDateOperation());
            assertNull(budget.getListeOperations().get(i).getMensualite().getDateFin());
        }
    }


    @Test
    void testGetBudgetsUtilisateurByParams() {
        // Init des données
        when(budgetService.getBudgetMensuel(anyString(), any(Month.class), anyInt()))
                .thenReturn(Uni.createFrom().item(MockDataBudgets.getBudgetActifCompteC1et1operationPrevue()));
        // Test
        String url = OperationsAPIEnum.BUDGET_BASE
                + OperationsAPIEnum.BUDGET_QUERY + "?idCompte=1&mois=1&annee=2020";

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader()).header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(url)
                .then()
                .statusCode(200)
                .body(Matchers.containsString("TEST1"));
    }

    @Test
    void testGetBudgetSoldes() {
        ProjectionBudgetSoldes projection = new ProjectionBudgetSoldes();
        projection.setIdCompteBancaire("C1");
        projection.setAnnee(2022);
        projection.setMois(Month.JANUARY);
        projection.getSoldes().setSoldeAtFinMoisCourant(123.45D);

        when(budgetService.getSoldesBudgetMensuel(anyString(), any(Month.class), anyInt()))
                .thenReturn(Multi.createFrom().item(projection));

        String url = OperationsAPIEnum.BUDGET_BASE
                + OperationsAPIEnum.BUDGET_SOLDES + "?idCompte=1&mois=1&annee=2022";

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader()).header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(url)
                .then()
                .statusCode(200)
                .body(Matchers.containsString("C1"));
    }



    @Test
    void testGetBudgetSoldes_erreurMongo_503() {
        when(budgetService.getSoldesBudgetMensuel(anyString(), any(), any()))
                .thenReturn(Multi.createFrom().failure(new com.mongodb.MongoTimeoutException("timeout")));

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader()).header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(OperationsAPIEnum.BUDGET_BASE + OperationsAPIEnum.BUDGET_SOLDES + "?idCompte=1&annee=2022")
                .then()
                .statusCode(503);
    }

    @Test
    void testGetBudgetSoldes_aucunBudget_200() {
        when(budgetService.getSoldesBudgetMensuel(anyString(), any(), any()))
                .thenReturn(Multi.createFrom().empty());

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader()).header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(OperationsAPIEnum.BUDGET_BASE + OperationsAPIEnum.BUDGET_SOLDES + "?idCompte=1&annee=2022")
                .then()
                .statusCode(200);
    }

    @Test
    void testGetIntervalleBudgets_erreurMongo_503() {
        when(budgetService.getiIntervalleBudgets(anyString()))
                .thenReturn(Uni.createFrom().failure(new com.mongodb.MongoTimeoutException("timeout")));

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader()).header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(OperationsAPIEnum.BUDGET_BASE + OperationsAPIEnum.BUDGET_INTERVALLES + "?idCompte=1")
                .then()
                .statusCode(503);
    }

    @Test
    void testGetBudgetsUtilisateurByParamsKO() {
        // Test
        String url = OperationsAPIEnum.BUDGET_BASE + OperationsAPIEnum.BUDGET_QUERY;

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader()).header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(url)
                .then()
                .statusCode(400);
    }


    @Test
    void testReinitBudget() {
        // Init des données
        when(budgetService.reinitialiserBudgetMensuel(anyString()))
                .thenReturn(Uni.createFrom().item(MockDataBudgets.getBudgetActifCompteC1et1operationPrevue()));
        // Test
        String url = OperationsAPIEnum.BUDGET_BASE
                + OperationsAPIEnum.BUDGET_ID.replace(OperationsAPIEnum.PARAM_ID_BUDGET, "1");

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().delete(url)
                .then()
                .statusCode(200)
                .body(Matchers.containsString("TEST1"));
    }


    /**
     * AP008 TA.2 : POST d'une opération sans {@code ssCategorie} → 200 (et non 500), l'opération est transmise au service
     * avec une sous-catégorie absente. Le service est mocké (comme les autres tests REST) : la tolérance métier est
     * couverte dans BudgetServiceTest.
     */
    @Test
    void testCreateOperationSansSsCategorie_200() {
        // Capture de l'opération reçue par le service (le bean injecté est un proxy : pas de verify direct)
        java.util.concurrent.atomic.AtomicReference<LigneOperation> operationRecue = new java.util.concurrent.atomic.AtomicReference<>();
        when(budgetService.createOperationInBudget(anyString(), any(LigneOperation.class), anyString()))
                .thenAnswer(invocation -> {
                    operationRecue.set(invocation.getArgument(1));
                    return Uni.createFrom().item(MockDataBudgets.getBudgetActifCompteC1et1operationPrevue());
                });
        String url = OperationsAPIEnum.BUDGET_BASE
                + OperationsAPIEnum.BUDGET_OPERATION.replace(OperationsAPIEnum.PARAM_ID_BUDGET, "C1_2022_01");
        String json = """
                {"libelle":"SansSsCategorie","categorie":{"id":"CAT1","libelle":"Cat"},
                 "typeOperation":"DEPENSE","etat":"REALISEE","valeur":-50}
                """;

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .header(HttpHeaders.ACCEPT, "application/json")
                .body(json)
                .when().post(url)
                .then()
                .statusCode(200)
                .body(Matchers.containsString("TEST1"));

        assertNotNull(operationRecue.get(), "Le service doit avoir été appelé");
        assertNull(operationRecue.get().getSsCategorie(), "ssCategorie absente transmise telle quelle au service");
        assertEquals("CAT1", operationRecue.get().getCategorie().getId());
    }

    private String getTestJWTAuthHeader() {
        return JwtTestSupport.signedBearer("toto.toto@world.com");
    }


}
