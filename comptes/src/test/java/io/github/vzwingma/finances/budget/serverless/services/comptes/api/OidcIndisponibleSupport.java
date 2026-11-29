package io.github.vzwingma.finances.budget.serverless.services.comptes.api;

import io.github.vzwingma.finances.budget.serverless.services.comptes.api.enums.ComptesAPIEnum;
import io.github.vzwingma.finances.budget.services.communs.api.AbstractAPIInterceptors;
import io.github.vzwingma.finances.budget.services.communs.api.security.AbstractAPISecurityFilter;
import io.restassured.response.Response;
import jakarta.ws.rs.core.HttpHeaders;
import org.jboss.logmanager.ExtLogRecord;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static io.restassured.RestAssured.given;

/**
 * Outils communs aux tests d'indisponibilité du fournisseur OIDC (AP004 T4.0-e, T4.3) : 503 permanent sur discovery refusée, DNS inconnu
 * et timeout, et lecture du MDC {@code awsTraceId} des traces de {@link AbstractAPIInterceptors}.
 */
final class OidcIndisponibleSupport {

    static final String URL_PROTEGEE = ComptesAPIEnum.COMPTES_BASE + ComptesAPIEnum.COMPTES_LIST;
    static final String URL_INFO_PUBLIQUE = ComptesAPIEnum.COMPTES_BASE + "/_info";
    static final String MESSAGE_503 = "Service d'authentification momentanément indisponible";

    private OidcIndisponibleSupport() {
    }

    /** Configuration : discovery obligatoire (aucune clé publique locale) vers {@code authServerUrl} */
    static Map<String, String> overrides(String authServerUrl) {
        return Map.of(
                "quarkus.oidc.auth-server-url", authServerUrl,
                "quarkus.oidc.discovery-enabled", "true",
                "quarkus.oidc.public-key", "",
                "quarkus.oidc.connection-timeout", "2S",
                "quarkus.oidc.connection-delay", "2S");
    }

    /** @return un port TCP local sur lequel plus personne n'écoute (connexion refusée) */
    static int portFerme() {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Requête protégée avec un jeton valide (et, si non nul, l'en-tête de corrélation fourni) */
    static Response requeteProtegee(String enTeteTraceAws) {
        var requete = given().header(HttpHeaders.AUTHORIZATION, OidcTokenForge.bearer(jetonValide()))
                .header(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY, "123");
        if (enTeteTraceAws != null) {
            requete = requete.header(AbstractAPIInterceptors.HTTP_HEADER_AMZN_TRACE_ID, enTeteTraceAws);
        }
        return requete.when().get(URL_PROTEGEE).then().extract().response();
    }

    static String jetonValide() {
        Map<String, Object> header = OidcTokenForge.rs256Header();
        header.put("kid", LocalOidcServer.KID);
        return OidcTokenForge.sign(header, OidcTokenForge.validClaims());
    }

    /** Capture des traces de {@link AbstractAPIInterceptors} avec la valeur du MDC {@code awsTraceId} au moment de l'émission */
    static final class CaptureMdc extends Handler implements AutoCloseable {

        /** Valeur du MDC (null si absent) de chaque trace émise par les intercepteurs */
        private final List<String> mdcDesTraces = new CopyOnWriteArrayList<>();
        private final Logger logger = Logger.getLogger(AbstractAPIInterceptors.class.getName());

        CaptureMdc() {
            logger.addHandler(this);
        }

        @Override
        public void publish(LogRecord logRecord) {
            if (logRecord instanceof ExtLogRecord ext) {
                // CopyOnWriteArrayList accepte null : l'absence de MDC est une valeur significative
                mdcDesTraces.add(ext.getMdc(AbstractAPIInterceptors.MDC_AWS_TRACE_ID));
            }
        }

        List<String> mdcDesTraces() {
            // List.copyOf refuserait les null (absence de MDC)
            return new java.util.ArrayList<>(mdcDesTraces);
        }

        void vide() {
            mdcDesTraces.clear();
        }

        @Override
        public void flush() {
            // rien à vider
        }

        @Override
        public void close() {
            logger.removeHandler(this);
        }
    }
}
