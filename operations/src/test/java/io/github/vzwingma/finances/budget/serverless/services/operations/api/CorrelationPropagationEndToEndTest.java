package io.github.vzwingma.finances.budget.serverless.services.operations.api;

import io.github.vzwingma.finances.budget.serverless.services.operations.api.enums.OperationsAPIEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.aval.FauxAval;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.aval.ProfilFauxAvalTimeoutsReels;
import io.github.vzwingma.finances.budget.services.communs.api.AbstractAPIInterceptors;
import io.github.vzwingma.finances.budget.services.communs.api.security.AbstractAPISecurityFilter;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.ws.rs.core.HttpHeaders;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * AP004 T3.3 (T4.3, décision 👤) : propagation de bout en bout de la corrélation {@code X-Amzn-Trace-Id}. Une vraie requête HTTP de l'IHM
 * sur {@code GET /budgets/v2/query} ({@code @QuarkusTest}, filtres, {@code BudgetService} et client REST comptes réels, jeton OIDC valide)
 * atteint un faux service comptes ({@link FauxAval}) : l'en-tête reçu par l'aval prouve que le MDC {@code awsTraceId} posé par
 * {@code AbstractAPIInterceptors} est bien lu par {@code RequestJWTHeaderFactory} sur le chemin réel (thread / contexte Vert.x compris).
 * <p>
 * L'aval répond 404 : l'appel à comptes précède toute lecture MongoDB, ces cas n'ont pas besoin de base.
 *
 * @author QALvin
 */
@QuarkusTest
@TestProfile(ProfilFauxAvalTimeoutsReels.class)
class CorrelationPropagationEndToEndTest {

    private static final int PORT_COMPTES = FauxAval.port(FauxAval.PROP_PORT_COMPTES);
    private static final String URL = OperationsAPIEnum.BUDGET_BASE + OperationsAPIEnum.BUDGET_QUERY + "?idCompte=C1&mois=1&annee=2026";
    private static final String ROOT = "1-67891233-abcdef012345678901234567";
    private static final String TRACE = AbstractAPIInterceptors.HTTP_HEADER_AMZN_TRACE_ID;

    private FauxAval avalComptes;

    @AfterEach
    void teardown() {
        if (avalComptes != null) {
            avalComptes.close();
        }
    }

    private int requete(String enTeteTrace, String bearer) {
        var requete = given().header(HttpHeaders.AUTHORIZATION, bearer).header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "cle-api-test");
        if (enTeteTrace != null) {
            requete = requete.header(TRACE, enTeteTrace);
        }
        return requete.when().get(URL).then().extract().statusCode();
    }

    private static String bearer() {
        return OidcTokenForge.bearer(OidcTokenForge.valid(OidcTokenForge.validClaims()));
    }

    @Test
    void enteteEntrantValide_avalRecoitLeRootSeul_avecJetonEtCleApi() throws IOException {
        avalComptes = FauxAval.demarrer(PORT_COMPTES, n -> 404, "", 0);
        String bearer = bearer();

        assertEquals(404, requete("Root=" + ROOT + ";Parent=53995c3f42cd8ad8;Sampled=1", bearer));

        assertEquals(1, avalComptes.appels());
        assertEquals("Root=" + ROOT, avalComptes.dernierEntete(TRACE), "l'aval reçoit le Root validé du MDC, jamais l'en-tête brut (Parent / Sampled)");
        assertEquals(List.of("Root=" + ROOT), avalComptes.dernieresValeursEntete(TRACE));
        // Les autres en-têtes de propagation restent inchangés par la corrélation
        assertEquals(bearer, avalComptes.dernierEntete(HttpHeaders.AUTHORIZATION));
        assertEquals("cle-api-test", avalComptes.dernierEntete(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY));
    }

    @Test
    void sansEnteteEntrant_avalNeRecoitAucuneCorrelation() throws IOException {
        avalComptes = FauxAval.demarrer(PORT_COMPTES, n -> 404, "", 0);

        assertEquals(404, requete(null, bearer()));

        assertEquals(1, avalComptes.appels());
        assertNull(avalComptes.dernierEntete(TRACE));
    }

    @Test
    void requeteSansEnteteApresUneRequeteAvecEntete_pasDeFuiteDuMdc() throws IOException {
        avalComptes = FauxAval.demarrer(PORT_COMPTES, n -> 404, "", 0);

        assertEquals(404, requete("Root=" + ROOT + ";Sampled=1", bearer()));
        assertEquals("Root=" + ROOT, avalComptes.dernierEntete(TRACE));

        assertEquals(404, requete(null, bearer()));

        assertEquals(2, avalComptes.appels());
        assertNull(avalComptes.dernierEntete(TRACE), "le Root de la requête précédente ne doit pas fuiter vers la suivante (conteneur Lambda réutilisé)");
    }

    @Test
    void enteteEntrantInvalide_jamaisPropage() throws IOException {
        avalComptes = FauxAval.demarrer(PORT_COMPTES, n -> 404, "", 0);

        for (String invalide : new String[]{"Root=1-67891233-ABCDEF012345678901234567", "Root=nimportequoi;Sampled=1", "Parent=53995c3f42cd8ad8", "Root=1-6789-abc"}) {
            assertEquals(404, requete(invalide, bearer()), invalide);
            assertNull(avalComptes.dernierEntete(TRACE), "en-tête invalide non propagé : " + invalide);
        }
    }

    @Test
    void enteteEntrantTropLong_ignore() throws IOException {
        avalComptes = FauxAval.demarrer(PORT_COMPTES, n -> 404, "", 0);

        assertEquals(404, requete("Root=" + ROOT + ";Parent=" + "x".repeat(300), bearer()));

        assertNull(avalComptes.dernierEntete(TRACE));
    }
}
