package io.github.vzwingma.finances.budget.services.communs.api.security;

import io.quarkus.oidc.OIDCException;
import io.quarkus.security.AuthenticationFailedException;
import io.vertx.core.http.HttpServerResponse;
import io.vertx.ext.web.Route;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AP004 T4.0-e (T4.3) : {@link OidcIndisponibleFailureHandler} : détection de l'indisponibilité du fournisseur OIDC (chaîne de causes,
 * profondeur maximale, erreur de transport hors {@code quarkus-oidc}) et réponse 503 générique. Le comportement HTTP réel (discovery
 * refusée, DNS inconnu, timeout, jetons invalides en 401) est couvert par les tests {@code OidcIndisponible*} et {@code OidcJetonInvalide*} du module comptes.
 *
 * @author QALvin
 */
class TestOidcIndisponibleFailureHandler {

    /** Pile d'appels simulant une erreur levée depuis le code quarkus-oidc */
    private static <T extends Throwable> T depuisQuarkusOidc(T erreur) {
        erreur.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("io.quarkus.oidc.runtime.OidcProviderClient", "getJsonWebKeySet", "OidcProviderClient.java", 42)});
        return erreur;
    }

    private static <T extends Throwable> T horsQuarkusOidc(T erreur) {
        erreur.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("com.exemple.AutreClient", "appel", "AutreClient.java", 1)});
        return erreur;
    }

    // ====== isOidcIndisponible ======

    @Test
    void null_nonConcerne() {
        assertFalse(OidcIndisponibleFailureHandler.isOidcIndisponible(null));
    }

    @Test
    void oidcException_directe_concernee() {
        assertTrue(OidcIndisponibleFailureHandler.isOidcIndisponible(new OIDCException("discovery")));
    }

    @Test
    void oidcException_enCauseProfonde_concernee() {
        Throwable chaine = new RuntimeException("a", new IllegalStateException("b", new RuntimeException("c", new OIDCException("d"))));
        assertTrue(OidcIndisponibleFailureHandler.isOidcIndisponible(chaine));
    }

    @Test
    void oidcException_auDelaDeLaProfondeurMax_nonConcernee() {
        Throwable chaine = new OIDCException("trop profonde");
        for (int i = 0; i < 10; i++) {
            chaine = new RuntimeException("niveau " + i, chaine);
        }
        // 10 enveloppes + l'OIDCException au rang 11 : la recherche s'arrête à 10 niveaux (protège des chaînes pathologiques)
        assertFalse(OidcIndisponibleFailureHandler.isOidcIndisponible(chaine));
    }

    @Test
    void oidcException_aLaProfondeurMaxMoinsUn_concernee() {
        Throwable chaine = new OIDCException("limite");
        for (int i = 0; i < 9; i++) {
            chaine = new RuntimeException("niveau " + i, chaine);
        }
        assertTrue(OidcIndisponibleFailureHandler.isOidcIndisponible(chaine));
    }

    @Test
    void causeCirculaire_neBouclePas() {
        RuntimeException boucle = new RuntimeException("boucle") {
            @Override
            public synchronized Throwable getCause() {
                return this;
            }
        };
        assertFalse(OidcIndisponibleFailureHandler.isOidcIndisponible(boucle));
    }

    @Test
    void jetonInvalide_authenticationFailed_nonConcerne() {
        // Jeton forgé / expiré / non signé : 401, jamais 503
        assertFalse(OidcIndisponibleFailureHandler.isOidcIndisponible(new AuthenticationFailedException("jeton invalide")));
        assertFalse(OidcIndisponibleFailureHandler.isOidcIndisponible(new AuthenticationFailedException(new RuntimeException("signature"))));
    }

    @Test
    void erreurTransport_depuisQuarkusOidc_concernee() {
        assertTrue(OidcIndisponibleFailureHandler.isOidcIndisponible(depuisQuarkusOidc(new ConnectException("Connection refused"))));
        assertTrue(OidcIndisponibleFailureHandler.isOidcIndisponible(depuisQuarkusOidc(new UnknownHostException("hote-inconnu"))));
        assertTrue(OidcIndisponibleFailureHandler.isOidcIndisponible(depuisQuarkusOidc(new SocketTimeoutException("lecture"))));
        assertTrue(OidcIndisponibleFailureHandler.isOidcIndisponible(depuisQuarkusOidc(new TimeoutException("delai"))));
    }

    @Test
    void erreurTransport_nomContenantTimeout_depuisQuarkusOidc_concernee() {
        // ex. io.vertx.core.http.impl.NoStackTraceTimeoutException : détectée par son nom de classe
        class ConnectionTimeoutSpecifique extends RuntimeException {
        }
        assertTrue(OidcIndisponibleFailureHandler.isOidcIndisponible(depuisQuarkusOidc(new ConnectionTimeoutSpecifique())));
    }

    @Test
    void erreurTransport_enveloppeeDansUneCause_depuisQuarkusOidc_concernee() {
        Throwable chaine = new RuntimeException("enveloppe", depuisQuarkusOidc(new ConnectException("refusée")));
        assertTrue(OidcIndisponibleFailureHandler.isOidcIndisponible(chaine));
    }

    @Test
    void erreurTransport_horsQuarkusOidc_nonConcernee() {
        // Une erreur réseau d'un autre composant (ex. client REST aval, Mongo) ne doit pas être prise pour une panne OIDC
        assertFalse(OidcIndisponibleFailureHandler.isOidcIndisponible(horsQuarkusOidc(new ConnectException("Connection refused"))));
        assertFalse(OidcIndisponibleFailureHandler.isOidcIndisponible(horsQuarkusOidc(new UnknownHostException("x"))));
        assertFalse(OidcIndisponibleFailureHandler.isOidcIndisponible(horsQuarkusOidc(new SocketTimeoutException("x"))));
        assertFalse(OidcIndisponibleFailureHandler.isOidcIndisponible(horsQuarkusOidc(new TimeoutException("x"))));
    }

    @Test
    void erreurNonReseau_depuisQuarkusOidc_nonConcernee() {
        assertFalse(OidcIndisponibleFailureHandler.isOidcIndisponible(depuisQuarkusOidc(new IllegalArgumentException("autre"))));
    }

    // ====== traite : réponse HTTP ======

    private static RoutingContext contexte(Throwable echec, boolean reponseTerminee, boolean entetesEcrits) {
        RoutingContext ctx = mock(RoutingContext.class);
        HttpServerResponse reponse = mock(HttpServerResponse.class, Answers.RETURNS_SELF);
        when(reponse.ended()).thenReturn(reponseTerminee);
        when(reponse.headWritten()).thenReturn(entetesEcrits);
        when(ctx.response()).thenReturn(reponse);
        when(ctx.failure()).thenReturn(echec);
        return ctx;
    }

    @Test
    void traite_oidcIndisponible_503_corpsGenerique_sansDetail() {
        RoutingContext ctx = contexte(new OIDCException("discovery http://secret.interne:8080 corps={\"error\":\"x\"}"), false, false);

        OidcIndisponibleFailureHandler.traite(ctx);

        verify(ctx.response()).setStatusCode(503);
        verify(ctx.response()).end("Service d'authentification momentanément indisponible");
        // aucun message d'exception, aucune URL dans le corps
        verify(ctx.response(), never()).end("discovery http://secret.interne:8080 corps={\"error\":\"x\"}");
        verify(ctx, never()).next();
    }

    @Test
    void traite_oidcIndisponible_logClassesSansMessagesDesCauses() {
        List<String> messages = new ArrayList<>();
        Handler capture = new Handler() {
            @Override
            public void publish(LogRecord logRecord) {
                messages.add(logRecord instanceof ExtLogRecord ext
                        ? ext.getFormattedMessage() : new SimpleFormatter().formatMessage(logRecord));
            }

            @Override
            public void flush() {
                // La capture en mémoire ne nécessite pas de vidage.
            }

            @Override
            public void close() {
                // Aucun périphérique à fermer pour cette capture.
            }
        };
        Logger logger = Logger.getLogger(OidcIndisponibleFailureHandler.class.getName());
        Level niveauInitial = logger.getLevel();
        logger.setLevel(Level.ALL);
        logger.addHandler(capture);
        try {
            Throwable echec = new IllegalStateException("secret-cause", new OIDCException("secret-discovery"));
            OidcIndisponibleFailureHandler.traite(contexte(echec, false, false));
        } finally {
            logger.removeHandler(capture);
            logger.setLevel(niveauInitial);
        }

        assertTrue(messages.stream().anyMatch(message -> message.contains(OIDCException.class.getName())
                && message.contains(IllegalStateException.class.getName())), "les classes des causes doivent être journalisées");
        assertTrue(messages.stream().noneMatch(message -> message.contains("secret-discovery") || message.contains("secret-cause")),
                "les messages techniques ne doivent pas apparaître dans les logs");
    }

    @Test
    void traite_autreEchec_delegueALaChaine() {
        RoutingContext ctx = contexte(new IllegalStateException("autre"), false, false);

        OidcIndisponibleFailureHandler.traite(ctx);

        verify(ctx).next();
        verify(ctx.response(), never()).setStatusCode(anyInt());
        verify(ctx.response(), never()).end(anyString());
    }

    @Test
    void traite_echecNul_delegueALaChaine() {
        RoutingContext ctx = contexte(null, false, false);

        OidcIndisponibleFailureHandler.traite(ctx);

        verify(ctx).next();
    }

    @Test
    void traite_reponseDejaTerminee_delegueALaChaine() {
        RoutingContext ctx = contexte(new OIDCException("x"), true, false);

        OidcIndisponibleFailureHandler.traite(ctx);

        verify(ctx).next();
        verify(ctx.response(), never()).setStatusCode(anyInt());
    }

    @Test
    void traite_entetesDejaEcrits_delegueALaChaine() {
        RoutingContext ctx = contexte(new OIDCException("x"), false, true);

        OidcIndisponibleFailureHandler.traite(ctx);

        verify(ctx).next();
        verify(ctx.response(), never()).setStatusCode(anyInt());
    }

    @Test
    void enregistre_poseLeGestionnaireDEchecSurLeRouteur() {
        Router routeur = mock(Router.class);
        Route route = mock(Route.class);
        when(routeur.route()).thenReturn(route);

        new OidcIndisponibleFailureHandler().enregistre(routeur);

        verify(route).failureHandler(any());
    }
}
