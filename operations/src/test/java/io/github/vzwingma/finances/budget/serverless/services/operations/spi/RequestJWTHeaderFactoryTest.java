package io.github.vzwingma.finances.budget.serverless.services.operations.spi;

import io.github.vzwingma.finances.budget.services.communs.api.security.AbstractAPISecurityFilter;
import io.github.vzwingma.finances.budget.services.communs.api.security.IJwtSecurityContext;
import io.github.vzwingma.finances.budget.services.communs.api.AbstractAPIInterceptors;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.slf4j.MDC;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AP004 T0.5 — {@link RequestJWTHeaderFactory} : propagation du jeton Bearer validé et de la clé API vers les autres services.
 */
class RequestJWTHeaderFactoryTest {

    private RequestJWTHeaderFactory factory;
    private IJwtSecurityContext securityContext;

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        factory = new RequestJWTHeaderFactory();
        securityContext = mock(IJwtSecurityContext.class);
        inject(securityContext);
    }

    private void inject(IJwtSecurityContext context) throws ReflectiveOperationException {
        Field f = RequestJWTHeaderFactory.class.getDeclaredField("securityContext");
        f.setAccessible(true);
        f.set(factory, context);
    }

    private MultivaluedMap<String, String> update() {
        return factory.update(new MultivaluedHashMap<>(), new MultivaluedHashMap<>());
    }

    @Test
    void jetonEtCleApi_propagesDansLesHeaders() {
        when(securityContext.getRawToken()).thenReturn("raw.jwt.token");
        when(securityContext.getApiKey()).thenReturn("KEY-123");

        MultivaluedMap<String, String> headers = update();

        assertEquals("Bearer raw.jwt.token", headers.getFirst(HttpHeaders.AUTHORIZATION));
        assertEquals("KEY-123", headers.getFirst(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY));
    }

    @Test
    void sansJeton_pasDeHeaderAuthorization() {
        when(securityContext.getRawToken()).thenReturn(null);
        when(securityContext.getApiKey()).thenReturn("KEY-123");

        MultivaluedMap<String, String> headers = update();

        assertNull(headers.getFirst(HttpHeaders.AUTHORIZATION), "aucun Bearer ne doit être inventé");
        assertEquals("KEY-123", headers.getFirst(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY));
    }

    @Test
    void jetonSansContenuBrut_pasDeHeaderAuthorization() {
        when(securityContext.getRawToken()).thenReturn(null);

        assertNull(update().getFirst(HttpHeaders.AUTHORIZATION), "pas de 'Bearer null'");
    }

    @Test
    void sansCleApi_pasDeHeaderCleApi() {
        when(securityContext.getRawToken()).thenReturn("t");
        when(securityContext.getApiKey()).thenReturn(null);

        MultivaluedMap<String, String> headers = update();

        assertEquals("Bearer t", headers.getFirst(HttpHeaders.AUTHORIZATION));
        assertNull(headers.getFirst(AbstractAPISecurityFilter.HTTP_HEADER_API_KEY));
    }

    @Test
    void contexteDeSecuriteNull_headersVides() throws ReflectiveOperationException {
        inject(null);

        assertTrue(update().isEmpty());
    }

    // ====== AP004 T3.3 (ADR-010) : propagation de la corrélation ======

    private static final String ROOT = "1-67891233-abcdef012345678901234567";

    @AfterEach
    void nettoieMdc() {
        MDC.remove(AbstractAPIInterceptors.MDC_AWS_TRACE_ID);
    }

    @Test
    void mdcValide_propageRootSeul_jamaisLEnteteBrut() {
        // Le MDC ne contient que le Root validé : Parent / Sampled de l'en-tête entrant ne sont jamais repropagés
        MDC.put(AbstractAPIInterceptors.MDC_AWS_TRACE_ID, ROOT);
        when(securityContext.getRawToken()).thenReturn("t");

        MultivaluedMap<String, String> headers = update();

        assertEquals("Root=" + ROOT, headers.getFirst(AbstractAPIInterceptors.HTTP_HEADER_AMZN_TRACE_ID));
        assertEquals(1, headers.get(AbstractAPIInterceptors.HTTP_HEADER_AMZN_TRACE_ID).size());
    }

    @Test
    void mdcAbsent_aucunEnteteDeCorrelation() {
        when(securityContext.getRawToken()).thenReturn("t");

        assertNull(update().getFirst(AbstractAPIInterceptors.HTTP_HEADER_AMZN_TRACE_ID));
    }

    @Test
    void mdcInvalide_aucunEnteteDeCorrelation_noteDeLInjection() {
        for (String invalide : new String[]{"nimportequoi", ROOT.toUpperCase(), ROOT + "\r\nX-Injecte: oui", "1-67891233-abcdef0123456789012345", "Root=" + ROOT + ";Parent=1"}) {
            MDC.put(AbstractAPIInterceptors.MDC_AWS_TRACE_ID, invalide);
            when(securityContext.getRawToken()).thenReturn("t");

            assertNull(update().getFirst(AbstractAPIInterceptors.HTTP_HEADER_AMZN_TRACE_ID), "valeur MDC invalide non propagée : " + invalide);
        }
    }

    @Test
    void mdcValide_contexteSecuriteNull_correlationQuandMemePropagee() throws ReflectiveOperationException {
        inject(null);
        MDC.put(AbstractAPIInterceptors.MDC_AWS_TRACE_ID, ROOT);

        MultivaluedMap<String, String> headers = update();

        assertEquals("Root=" + ROOT, headers.getFirst(AbstractAPIInterceptors.HTTP_HEADER_AMZN_TRACE_ID));
        assertNull(headers.getFirst(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void bearerIssuDeGetRawToken_etNonDeLEnteteEntrant() {
        // Le jeton propagé est celui de l'identité validée (getRawToken), pas un en-tête Authorization entrant
        MultivaluedHashMap<String, String> entrants = new MultivaluedHashMap<>();
        entrants.add(HttpHeaders.AUTHORIZATION, "Bearer jeton.entrant.non.valide");
        when(securityContext.getRawToken()).thenReturn("jeton.valide");

        MultivaluedMap<String, String> headers = factory.update(entrants, new MultivaluedHashMap<>());

        assertEquals("Bearer jeton.valide", headers.getFirst(HttpHeaders.AUTHORIZATION));
        verify(securityContext).getRawToken();
    }
}
