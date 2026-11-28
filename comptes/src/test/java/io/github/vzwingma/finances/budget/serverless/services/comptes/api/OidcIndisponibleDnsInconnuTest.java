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
 * AP004 T4.0-e (T4.3) : discovery OIDC vers un <b>nom d'hôte inconnu</b> (domaine réservé {@code .invalid}, RFC 2606 : jamais résolu) :
 * 503 au corps générique, sans le nom d'hôte. Rendu permanent (vérifié temporairement par DEVon à l'implémentation).
 *
 * @author QALvin
 */
@QuarkusTest
@TestProfile(OidcIndisponibleDnsInconnuTest.Profile.class)
class OidcIndisponibleDnsInconnuTest {

    static final String HOTE_INCONNU = "fournisseur-oidc-inexistant.invalid";

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return OidcIndisponibleSupport.overrides("http://" + HOTE_INCONNU);
        }
    }

    @BeforeAll
    static void init() {
        OidcColdStartSupport.mockService();
    }

    @Test
    void dnsInconnu_503_corpsGenerique_sansNomDHote() {
        Response reponse = assertTimeoutPreemptively(Duration.ofSeconds(40), () -> OidcIndisponibleSupport.requeteProtegee(null));

        assertEquals(503, reponse.statusCode(), "hôte OIDC inconnu => 503, jamais 401 ni 500");
        assertEquals(OidcIndisponibleSupport.MESSAGE_503, reponse.asString());
        assertFalse(reponse.asString().contains(HOTE_INCONNU), "le nom d'hôte du fournisseur ne doit pas fuiter");
        assertFalse(reponse.asString().contains("UnknownHost"));
    }
}
