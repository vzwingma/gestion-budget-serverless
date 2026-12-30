package io.github.vzwingma.finances.budget.serverless.services.operations.api;

import io.github.vzwingma.finances.budget.serverless.services.operations.api.enums.OperationsAPIEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.BudgetAdminService;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.BudgetService;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.aval.FauxAval;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.aval.ProfilFauxAvalTimeoutsReels;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.MockDataBudgets;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.core.HttpHeaders;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.time.Month;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Chaque endpoint, contrôle de propriété réel et faux service comptes en HTTP : 403 et aucun appel métier pour un non-propriétaire.
 */
@QuarkusTest
@TestProfile(ProfilFauxAvalTimeoutsReels.class)
class ProprieteComptesEndToEndTest {

    private static final int PORT_COMPTES = FauxAval.port(FauxAval.PROP_PORT_COMPTES);
    private static final String OPERATION = "{\"libelle\":\"Op\",\"etat\":\"PREVUE\",\"typeOperation\":\"DEPENSE\",\"valeur\":-5}";

    private BudgetService service;
    private BudgetAdminService admin;
    private FauxAval avalComptes;

    @BeforeEach
    void setUp() {
        service = mock(BudgetService.class);
        admin = mock(BudgetAdminService.class);
        QuarkusMock.installMockForType(service, BudgetService.class);
        QuarkusMock.installMockForType(admin, BudgetAdminService.class);
    }

    @AfterEach
    void tearDown() {
        avalComptes.close();
    }

    private void compteDe(String login) throws IOException {
        avalComptes = FauxAval.demarrer(PORT_COMPTES, n -> 200,
                "{\"id\":\"C1\",\"libelle\":\"Compte\",\"actif\":true,\"proprietaires\":[{\"login\":\"" + login + "\"}]}", 0);
    }

    private static int statut(String methode, String chemin, String corps) {
        var requete = given().header(HttpHeaders.AUTHORIZATION, OidcTokenForge.bearer(OidcTokenForge.valid(OidcTokenForge.validClaims())))
                .header(HttpHeaders.CONTENT_TYPE, "application/json");
        if (corps != null) {
            requete = requete.body(corps);
        }
        return requete.when().request(methode, OperationsAPIEnum.BUDGET_BASE + chemin).then().extract().statusCode();
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "GET,/C1_2026_01,", "DELETE,/C1_2026_01,", "GET,/C1_2026_01/etat?actif=true,", "POST,/C1_2026_01/etat?actif=false,",
            "GET,/soldes?idCompte=C1,", "GET,/soldes?idCompte=C1&annee=2026,", "GET,/soldes?idCompte=C1&annee=2026&mois=1,",
            "GET,/intervalles?idCompte=C1,", "GET,/compte/C1/operations/libelles,",
            "POST,/C1_2026_01/operations,op", "POST,/C1_2026_01/operations/op1,op", "DELETE,/C1_2026_01/operations/op1,",
            "POST,/C1_2026_01/operations/versCompte/C2,op", "POST,/admin/compte/C1/operations/libelles/override,libelles"
    })
    void nonProprietaire_403_sansAppelMetier(String methode, String chemin, String corps) throws IOException {
        compteDe("autre@world.com");
        String json = corps == null ? null : "op".equals(corps) ? OPERATION : "[{\"avant\":\"a\",\"apres\":\"b\"}]";
        assertEquals(403, statut(methode, chemin, json));
        verifyNoInteractions(service, admin);
    }

    @Test
    void proprietaire_modifieEtReinitialise_200() throws IOException {
        compteDe(OidcTokenForge.VALID_EMAIL);
        when(service.reinitialiserBudgetMensuel("C1_2026_01")).thenReturn(Uni.createFrom().item(MockDataBudgets.getBudgetActifCompteC1et1operationPrevue()));
        when(service.addOrUpdateOperationInBudget(eq("C1_2026_01"), any(), anyString())).thenReturn(Uni.createFrom().item(MockDataBudgets.getBudgetActifCompteC1et1operationPrevue()));
        when(service.getSoldesBudgetMensuel("C1", null, null)).thenReturn(Multi.createFrom().empty());
        assertEquals(200, statut("DELETE", "/C1_2026_01", null));
        assertEquals(200, statut("POST", "/C1_2026_01/operations/op1", OPERATION));
        assertEquals(200, statut("GET", "/soldes?idCompte=C1", null));
    }

    @Test
    void virementDepuisSonCompte_versUnAutreCompte_seulLeCompteSourceEstControle() throws IOException {
        compteDe(OidcTokenForge.VALID_EMAIL);
        when(service.createNouvelleOperationVirementInterne(eq("C1_2026_01"), any(), eq("C2"), eq(OidcTokenForge.VALID_EMAIL)))
                .thenReturn(Uni.createFrom().item(MockDataBudgets.getBudgetActifCompteC1et1operationPrevue()));
        assertEquals(200, statut("POST", "/C1_2026_01/operations/versCompte/C2", OPERATION));
        assertEquals(1, avalComptes.appels(), "seule la lecture du compte source (contrôle) est faite ici");
    }

    @Test
    void consultationParUnNonProprietaire_virementsRecusSeulement() throws IOException {
        compteDe("autre@world.com");
        when(service.getVirementsRecus("C1", Month.JANUARY, 2026)).thenReturn(Uni.createFrom().item(MockDataBudgets.getBudgetActifCompteC1et1operationPrevue()));
        assertEquals(200, statut("GET", "/query?idCompte=C1&mois=1&annee=2026", null));
        verify(service, never()).getBudgetMensuel(anyString(), any(), anyInt());
    }
}
