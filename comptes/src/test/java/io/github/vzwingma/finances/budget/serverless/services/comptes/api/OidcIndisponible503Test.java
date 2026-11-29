package io.github.vzwingma.finances.budget.serverless.services.comptes.api;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AP004 T4.0-e (T4.3) : discovery OIDC en <b>connexion refusée</b> (aucun serveur n'écoute) : 503 au corps générique, sans aucun détail
 * technique (hôte, port, exception). Rendu permanent (vérifié temporairement par DEVon à l'implémentation).
 * <p>
 * Contient aussi le test de nettoyage du MDC {@code awsTraceId} (T3.3, décision 👤) : après un 503 OIDC sur une requête portant un
 * {@code X-Amzn-Trace-Id}, la requête suivante, sans en-tête, ne porte aucun {@code awsTraceId}.
 *
 * @author QALvin
 */
@QuarkusTest
@TestProfile(OidcIndisponible503Test.Profile.class)
class OidcIndisponible503Test {

    private static final String ROOT = "1-67891233-abcdef012345678901234567";

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return OidcIndisponibleSupport.overrides("http://127.0.0.1:" + OidcIndisponibleSupport.portFerme());
        }
    }

    @BeforeAll
    static void init() {
        OidcColdStartSupport.mockService();
    }

    @Test
    void discoveryConnexionRefusee_503_corpsGenerique_sansDetail() {
        Response reponse = assertTimeoutPreemptively(Duration.ofSeconds(30), () -> OidcIndisponibleSupport.requeteProtegee(null));

        assertEquals(503, reponse.statusCode(), "discovery injoignable => 503, jamais 401 (jeton non en cause) ni 500");
        String corps = reponse.asString();
        assertEquals(OidcIndisponibleSupport.MESSAGE_503, corps);
        for (String fuite : new String[]{"127.0.0.1", "Connection refused", "Exception", "discovery", "java.", "io.quarkus", "stack"}) {
            assertFalse(corps.contains(fuite), "le corps ne doit exposer aucun détail technique (" + fuite + ") : " + corps);
        }
        assertTrue(reponse.contentType().startsWith("text/plain"), reponse.contentType());
    }

    @Test
    void discoveryConnexionRefusee_chaqueRequeteProtegee_reste503() {
        // pas d'état « cassé » persistant : la panne est constatée à chaque requête
        assertEquals(503, OidcIndisponibleSupport.requeteProtegee(null).statusCode());
        assertEquals(503, OidcIndisponibleSupport.requeteProtegee(null).statusCode());
    }

    @Test
    void mdcNettoyeApresUn503Oidc_laRequeteSuivanteSansEnteteNAPasDeAwsTraceId() {
        try (OidcIndisponibleSupport.CaptureMdc capture = new OidcIndisponibleSupport.CaptureMdc()) {
            // Témoin positif : une requête publique AVEC en-tête valide voit bien son awsTraceId dans les traces des intercepteurs
            given().header("X-Amzn-Trace-Id", "Root=" + ROOT + ";Parent=53995c3f42cd8ad8;Sampled=1")
                    .when().get(OidcIndisponibleSupport.URL_INFO_PUBLIQUE).then().statusCode(200);
            assertTrue(capture.mdcDesTraces().contains(ROOT), "témoin : awsTraceId=" + ROOT + " attendu dans les traces : " + capture.mdcDesTraces());

            // 503 OIDC sur une requête qui porte un X-Amzn-Trace-Id
            assertEquals(503, OidcIndisponibleSupport.requeteProtegee("Root=" + ROOT + ";Sampled=1").statusCode());

            // Requête suivante, sans en-tête : aucune trace ne doit porter un awsTraceId résiduel
            capture.vide();
            given().when().get(OidcIndisponibleSupport.URL_INFO_PUBLIQUE).then().statusCode(200);

            assertFalse(capture.mdcDesTraces().isEmpty(), "les intercepteurs doivent avoir tracé la requête suivante (DEBUG)");
            for (String mdc : capture.mdcDesTraces()) {
                assertNull(mdc, "awsTraceId résiduel après un 503 OIDC : " + capture.mdcDesTraces());
            }
        }
    }
}
