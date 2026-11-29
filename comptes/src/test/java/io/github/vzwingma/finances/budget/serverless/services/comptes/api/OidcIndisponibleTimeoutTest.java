package io.github.vzwingma.finances.budget.serverless.services.comptes.api;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * AP004 T4.0-e (T4.3) : discovery OIDC face à un serveur qui <b>accepte la connexion TCP mais ne répond jamais</b> (réponse bloquée).
 * Attendu : 503 au corps générique dans une fenêtre bornée.
 * <p>
 * <b>Défaut corrigé (T4.3-bis)</b> : {@code quarkus.oidc.connection-timeout} ne borne que la connexion TCP ; sans borne, la requête restait pendante
 * (&gt; 140 s mesurés) puis la Lambda sortait en 504. {@code OidcRequestTimeoutFilter} borne désormais chaque requête OIDC ({@code budget.oidc.request-timeout},
 * 3 s) et l'échec est converti en 503 par {@code OidcIndisponibleFailureHandler}. Les cas « connexion refusée », « hôte injoignable » et « DNS inconnu »
 * sont couverts par les autres tests {@code OidcIndisponible*}.
 *
 * @author QALvin
 */
@QuarkusTest
@TestProfile(OidcIndisponibleTimeoutTest.Profile.class)
class OidcIndisponibleTimeoutTest {

    /** Serveur TCP muet : le noyau accepte les connexions (backlog), personne ne lit ni ne répond */
    private static final ServerSocket SERVEUR_MUET = demarrerServeurMuet();

    private static ServerSocket demarrerServeurMuet() {
        try {
            return new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return OidcIndisponibleSupport.overrides("http://127.0.0.1:" + SERVEUR_MUET.getLocalPort());
        }
    }

    @BeforeAll
    static void init() {
        OidcColdStartSupport.mockService();
    }

    @Test
    void discoveryEnTimeout_503_corpsGenerique_sansBlocage() {
        Response reponse = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> OidcIndisponibleSupport.requeteProtegee(null));

        assertEquals(503, reponse.statusCode(), "discovery sans réponse => 503, jamais 401 ni 500");
        assertEquals(OidcIndisponibleSupport.MESSAGE_503, reponse.asString());
        assertFalse(reponse.asString().contains("127.0.0.1"));
        assertFalse(reponse.asString().toLowerCase().contains("timeout"));
    }
}
