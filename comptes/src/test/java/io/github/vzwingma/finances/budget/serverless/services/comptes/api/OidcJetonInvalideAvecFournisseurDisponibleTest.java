package io.github.vzwingma.finances.budget.serverless.services.comptes.api;

import io.github.vzwingma.finances.budget.services.communs.api.security.AbstractAPISecurityFilter;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.ws.rs.core.HttpHeaders;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * AP004 T4.0-e (T4.3) : avec un fournisseur OIDC <b>disponible</b> (discovery + JWKS réels sur faux serveur local), un jeton forgé,
 * expiré ou non signé reste un <b>401</b> : le gestionnaire d'indisponibilité ne doit jamais transformer un jeton invalide en 503.
 * Le jeton valide donne 200 (témoin : le fournisseur répond bien).
 *
 * @author QALvin
 */
@QuarkusTest
@TestProfile(OidcJetonInvalideAvecFournisseurDisponibleTest.Profile.class)
class OidcJetonInvalideAvecFournisseurDisponibleTest {

    public static class Profile implements QuarkusTestProfile {
        static final LocalOidcServer SERVER = new LocalOidcServer(false);

        @Override
        public Map<String, String> getConfigOverrides() {
            return OidcColdStartSupport.overrides(SERVER);
        }
    }

    @BeforeAll
    static void init() {
        OidcColdStartSupport.mockService();
    }

    private static int statut(String jeton) {
        return assertTimeoutPreemptively(Duration.ofSeconds(30), () -> given()
                .header(HttpHeaders.AUTHORIZATION, OidcTokenForge.bearer(jeton)).header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(OidcIndisponibleSupport.URL_PROTEGEE).then().extract().statusCode());
    }

    private static Map<String, Object> enTete() {
        Map<String, Object> header = OidcTokenForge.rs256Header();
        header.put("kid", LocalOidcServer.KID);
        return header;
    }

    @Test
    void jetonValide_200_temoin() {
        assertEquals(200, statut(OidcTokenForge.sign(enTete(), OidcTokenForge.validClaims())));
    }

    @Test
    void jetonForge_signeParUneAutreCle_401() {
        assertEquals(401, statut(OidcTokenForge.sign(enTete(), OidcTokenForge.validClaims(), OidcTokenForge.otherPrivateKey())));
    }

    @Test
    void jetonExpire_401() {
        Map<String, Object> claims = OidcTokenForge.validClaims();
        claims.put("exp", JwtTestSupport.epochSecondsIn(Duration.ofHours(-1)));
        assertEquals(401, statut(OidcTokenForge.sign(enTete(), claims)));
    }

    @Test
    void jetonNonSigne_401() {
        assertEquals(401, statut(OidcTokenForge.unsigned(enTete(), OidcTokenForge.validClaims())));
    }

    @Test
    void jetonAbsent_401() {
        assertEquals(401, given().header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123")
                .when().get(OidcIndisponibleSupport.URL_PROTEGEE).then().extract().statusCode());
    }
}
