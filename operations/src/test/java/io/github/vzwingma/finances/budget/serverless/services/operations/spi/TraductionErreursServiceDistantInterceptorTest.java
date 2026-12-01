package io.github.vzwingma.finances.budget.serverless.services.operations.spi;

import io.github.vzwingma.finances.budget.serverless.services.operations.spi.TraductionErreursServiceDistantInterceptor.Echec;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.quarkus.arc.ArcInvocationContext;
import io.quarkus.cache.CacheResult;
import jakarta.interceptor.InvocationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AP004 T2.4 : classement des échecs sans réponse HTTP (connexion, timeout, autre).
 * Le comportement avec le vrai client REST est couvert par {@link ServicesDistantsResilienceQuarkusTest}.
 */
class TraductionErreursServiceDistantInterceptorTest {

    /** Équivalent du ConnectTimeoutException de Netty : une ConnectException dont le nom se termine par TimeoutException */
    static class ConnectTimeoutException extends ConnectException {
        ConnectTimeoutException(String message) {
            super(message);
        }
    }

    static class HttpClosedException extends RuntimeException {
    }

    static class FermetureHttpVertx extends io.vertx.core.http.HttpClosedException {
        FermetureHttpVertx() {
            super("closed");
        }
    }

    @Test
    void connexionHttpFermee_reconnaitLeTypeVertxEtSesSousClasses() {
        assertEquals(Echec.CONNEXION, TraductionErreursServiceDistantInterceptor.classer(
                new ProcessingException(new io.vertx.core.http.HttpClosedException("closed"))));
        assertEquals(Echec.CONNEXION, TraductionErreursServiceDistantInterceptor.classer(new FermetureHttpVertx()));
        assertEquals(Echec.AUTRE, TraductionErreursServiceDistantInterceptor.classer(new HttpClosedException()));
    }

    @Test
    void connexionRefusee_enveloppee_estUneErreurDeConnexion() {
        assertEquals(Echec.CONNEXION, TraductionErreursServiceDistantInterceptor.classer(new ProcessingException(new ConnectException("refused"))));
    }

    @Test
    void hoteInconnu_estUneErreurDeConnexion() {
        assertEquals(Echec.CONNEXION, TraductionErreursServiceDistantInterceptor.classer(new ProcessingException(new UnknownHostException("x"))));
    }

    @Test
    void timeoutDeLecture_estUnTimeout() {
        assertEquals(Echec.TIMEOUT, TraductionErreursServiceDistantInterceptor.classer(new ProcessingException(new TimeoutException("4000 ms"))));
        assertEquals(Echec.TIMEOUT, TraductionErreursServiceDistantInterceptor.classer(new SocketTimeoutException("read")));
    }

    @Test
    void timeoutDeConnexion_estUnTimeout_doncJamaisRejoue() {
        assertEquals(Echec.TIMEOUT, TraductionErreursServiceDistantInterceptor.classer(new ProcessingException(new ConnectTimeoutException("1500 ms"))));
    }

    @Test
    void autresErreurs_traverseesInchangees() {
        assertEquals(Echec.AUTRE, TraductionErreursServiceDistantInterceptor.classer(new IllegalStateException("bug")));
        assertEquals(Echec.AUTRE, TraductionErreursServiceDistantInterceptor.classer(new WebApplicationException(Response.status(418).build())));
        assertEquals(Echec.AUTRE, TraductionErreursServiceDistantInterceptor.classer(new ProcessingException("désérialisation")));
    }

    @Test
    void exceptionMetier_neEstJamaisReclassee() {
        assertEquals(Echec.AUTRE, TraductionErreursServiceDistantInterceptor.classer(new DataNotFoundException("404")));
    }

    @Test
    void cible_luedansLaLiaison() {
        ArcInvocationContext ctx = mock(ArcInvocationContext.class);
        when(ctx.getInterceptorBinding(TraductionErreursServiceDistant.class)).thenReturn(liaison("comptes", "POST"));
        assertEquals(new TraductionErreursServiceDistantInterceptor.Cible("comptes", "POST"), TraductionErreursServiceDistantInterceptor.cible(ctx));
    }

    @Test
    void cible_repliSurLibelleParDefaut_siErreurDeReflexionOuDeLiaison() {
        for (Throwable defaillance : new Throwable[]{new NoClassDefFoundError("x"), new LinkageError("x"),
                new ExceptionInInitializerError("x"), new IllegalStateException("x")}) {
            ArcInvocationContext ctx = mock(ArcInvocationContext.class);
            when(ctx.getInterceptorBinding(any())).thenAnswer(i -> {
                throw defaillance;
            });
            assertEquals(TraductionErreursServiceDistantInterceptor.Cible.INCONNUE, TraductionErreursServiceDistantInterceptor.cible(ctx), defaillance.toString());
        }
    }

    @Test
    void cible_repliSurLibelleParDefaut_siContexteNonArcOuLiaisonAbsente() {
        assertEquals(TraductionErreursServiceDistantInterceptor.Cible.INCONNUE, TraductionErreursServiceDistantInterceptor.cible(mock(InvocationContext.class)));
        assertEquals(TraductionErreursServiceDistantInterceptor.Cible.INCONNUE, TraductionErreursServiceDistantInterceptor.cible(mock(ArcInvocationContext.class)));
    }

    @Test
    void cible_neMasquePasUneErreurFataleDeLaJvm() {
        ArcInvocationContext ctx = mock(ArcInvocationContext.class);
        when(ctx.getInterceptorBinding(any())).thenAnswer(i -> {
            throw new OutOfMemoryError("x");
        });
        assertThrows(OutOfMemoryError.class, () -> TraductionErreursServiceDistantInterceptor.cible(ctx));
    }

    @Test
    void cible_neMasquePasUneErreurAssertion() {
        ArcInvocationContext ctx = mock(ArcInvocationContext.class);
        when(ctx.getInterceptorBinding(any())).thenAnswer(i -> {
            throw new AssertionError("x");
        });
        assertThrows(AssertionError.class, () -> TraductionErreursServiceDistantInterceptor.cible(ctx));
    }

    @Test
    void traceCacheMiss_neCassePasLAppel_siLiaisonIllisible() throws Exception {
        Logger logger = Logger.getLogger(TraductionErreursServiceDistantInterceptor.class.getName());
        Level niveauInitial = logger.getLevel();
        logger.setLevel(Level.ALL);
        try {
            for (Throwable defaillance : new Throwable[]{new IllegalStateException("x"), new NoClassDefFoundError("x")}) {
                ArcInvocationContext ctx = mock(ArcInvocationContext.class);
                when(ctx.getInterceptorBinding(TraductionErreursServiceDistant.class)).thenReturn(liaison("comptes", "GET"));
                when(ctx.getInterceptorBinding(CacheResult.class)).thenAnswer(i -> {
                    throw defaillance;
                });
                when(ctx.proceed()).thenReturn("resultat");
                assertEquals("resultat", new TraductionErreursServiceDistantInterceptor().traduire(ctx));
            }
        } finally {
            logger.setLevel(niveauInitial);
        }
    }

    private static TraductionErreursServiceDistant liaison(String client, String methode) {
        return new TraductionErreursServiceDistant() {
            @Override
            public String client() {
                return client;
            }

            @Override
            public String method() {
                return methode;
            }

            @Override
            public Class<? extends java.lang.annotation.Annotation> annotationType() {
                return TraductionErreursServiceDistant.class;
            }
        };
    }
}
