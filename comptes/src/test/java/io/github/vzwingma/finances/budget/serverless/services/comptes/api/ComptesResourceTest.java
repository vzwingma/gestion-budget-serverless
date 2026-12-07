package io.github.vzwingma.finances.budget.serverless.services.comptes.api;

import io.github.vzwingma.finances.budget.serverless.services.comptes.api.enums.ComptesAPIEnum;
import io.github.vzwingma.finances.budget.serverless.services.comptes.business.ComptesService;
import io.github.vzwingma.finances.budget.serverless.services.comptes.test.data.MockDataComptes;
import io.github.vzwingma.finances.budget.services.communs.api.security.AbstractAPISecurityFilter;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.HttpHeaders;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.when;
import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.containsStringIgnoringCase;

@QuarkusTest
class ComptesResourceTest {

    // Mock injecté par CDI — à utiliser pour les stubs Mockito (pattern identique à BudgetsResourceTest)
    @Inject
    ComptesService comptesService;

    // Reference directe au mock (le bean injecte est un proxy : verify() exige le mock lui-meme)
    private static ComptesService mockComptesService;

    @BeforeAll
    static void init() {
        mockComptesService = mock(ComptesService.class);
        QuarkusMock.installMockForType(mockComptesService, ComptesService.class);
    }

    
    @Test
    void testInfoEndpoint() {
        given()
                .when().get(ComptesAPIEnum.COMPTES_BASE + "/_info")
                .then()
                .statusCode(200)
                .body(containsStringIgnoringCase("comptes"));
    }

    @Test
    void testGetComptesUtilisateur() {
        when(comptesService.getComptesUtilisateur(anyString()))
                .thenReturn(Uni.createFrom().item(MockDataComptes.getListeComptes()));

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(ComptesAPIEnum.COMPTES_BASE + ComptesAPIEnum.COMPTES_LIST)
                .then()
                .statusCode(200);
    }

    @Test
    void testGetComptesUtilisateurVide() {
        when(comptesService.getComptesUtilisateur(anyString()))
                .thenReturn(Uni.createFrom().item(List.of()));

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(ComptesAPIEnum.COMPTES_BASE + ComptesAPIEnum.COMPTES_LIST)
                .then()
                .statusCode(200);
    }

    @Test
    void testGetCompteUtilisateur() {
        when(comptesService.getCompteById(eq("C1"), anyString()))
                .thenReturn(Uni.createFrom().item(MockDataComptes.getCompte1()));

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(ComptesAPIEnum.COMPTES_BASE + "/C1")
                .then()
                .statusCode(200);
    }

    @Test
    void testGetCompteUtilisateurIntrouvable() {
        when(comptesService.getCompteById(eq("INCONNU"), anyString()))
                .thenReturn(Uni.createFrom().failure(new DataNotFoundException("Compte non trouvé")));

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(ComptesAPIEnum.COMPTES_BASE + "/INCONNU")
                .then()
                .statusCode(404);
    }

    @Test
    void testGetCompteUtilisateur_variableDeCheminTransmiseAuService() {
        when(comptesService.getCompteById(eq("ID-P-URL-42"), anyString()))
                .thenReturn(Uni.createFrom().item(MockDataComptes.getCompte1()));

        given()
                .header(HttpHeaders.AUTHORIZATION, getTestJWTAuthHeader())
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(ComptesAPIEnum.COMPTES_BASE + "/ID-P-URL-42")
                .then()
                .statusCode(200);

        ArgumentCaptor<String> idCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockComptesService).getCompteById(idCaptor.capture(), anyString());
        assertEquals("ID-P-URL-42", idCaptor.getValue(), "@RestPath idCompte doit recevoir la valeur du chemin");
        assertFalse(idCaptor.getValue().contains("{") || idCaptor.getValue().contains("}"), "pas de template litteral");
    }

    // ---- helpers ----

    private String getTestJWTAuthHeader() {
        return JwtTestSupport.signedBearer("toto.toto@world.com");
    }
}
