package io.github.vzwingma.finances.budget.serverless.services.comptes.api;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * AP004 T4.0-e (T4.3) : discovery OIDC vers un <b>hôte injoignable</b> (adresse {@code 192.0.2.1}, plage TEST-NET-1 réservée par la RFC 5737 :
 * jamais routée). Selon le réseau de la machine, la connexion expire (délai de connexion) ou est rejetée immédiatement : dans les deux cas
 * 503 au corps générique, sans l'adresse, dans une fenêtre bornée. Rendu permanent (vérifié temporairement par DEVon à l'implémentation).
 *
 * @author QALvin
 */
@QuarkusTest
@TestProfile(OidcIndisponibleHoteInjoignableTest.Profile.class)
class OidcIndisponibleHoteInjoignableTest {

    static final String HOTE_INJOIGNABLE = "192.0.2.1";

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return OidcIndisponibleSupport.overrides("http://" + HOTE_INJOIGNABLE + ":81");
        }
    }

    @BeforeAll
    static void init() {
        OidcColdStartSupport.mockService();
    }

    @Test
    void hoteInjoignable_503_corpsGenerique_sansAdresse() {
        Response reponse = assertTimeoutPreemptively(Duration.ofSeconds(40), () -> OidcIndisponibleSupport.requeteProtegee(null));

        assertEquals(503, reponse.statusCode(), "hôte OIDC injoignable => 503, jamais 401 ni 500");
        assertEquals(OidcIndisponibleSupport.MESSAGE_503, reponse.asString());
        assertFalse(reponse.asString().contains(HOTE_INJOIGNABLE), "l'adresse du fournisseur ne doit pas fuiter");
    }
}
