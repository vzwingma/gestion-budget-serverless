package io.github.vzwingma.finances.budget.services.communs.api;

import io.github.vzwingma.finances.budget.services.communs.api.metrics.HttpMetricsRecorder;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AP004 T3.3 (T4.3) : corrélation inter-Lambdas par {@code X-Amzn-Trace-Id} (ADR-010). Extraction stricte du {@code Root}, pose et
 * retrait du MDC {@code awsTraceId} par {@link AbstractAPIInterceptors}, y compris quand l'instrumentation des métriques échoue.
 *
 * @author QALvin
 */
class TestAbstractAPIInterceptorsCorrelation {

    private static final String ROOT = "1-67891233-abcdef012345678901234567";
    private static final String HEADER = "Root=" + ROOT + ";Parent=53995c3f42cd8ad8;Sampled=1";

    private static final class Interceptors extends AbstractAPIInterceptors {
    }

    private Interceptors interceptors;
    private ContainerRequestContext requestContext;
    private ContainerResponseContext responseContext;

    @BeforeEach
    void setUp() {
        MDC.remove(AbstractAPIInterceptors.MDC_AWS_TRACE_ID);
        interceptors = new Interceptors();
        requestContext = mock(ContainerRequestContext.class);
        UriInfo uriInfo = mock(UriInfo.class);
        when(uriInfo.getPath()).thenReturn("/api/v1/test");
        when(requestContext.getUriInfo()).thenReturn(uriInfo);
        when(requestContext.getMethod()).thenReturn("GET");
        responseContext = mock(ContainerResponseContext.class);
        when(responseContext.getStatus()).thenReturn(200);
        when(responseContext.getStatusInfo()).thenReturn(Response.Status.OK);
    }

    @AfterEach
    void tearDown() {
        MDC.remove(AbstractAPIInterceptors.MDC_AWS_TRACE_ID);
    }

    // ====== extractAwsTraceRoot ======

    @Test
    void extract_nominal_retourneLeRoot() {
        assertEquals(ROOT, AbstractAPIInterceptors.extractAwsTraceRoot(HEADER));
    }

    @Test
    void extract_rootSeul_retourneLeRoot() {
        assertEquals(ROOT, AbstractAPIInterceptors.extractAwsTraceRoot("Root=" + ROOT));
    }

    @Test
    void extract_rootNonPremierSegment_retourneLeRoot() {
        assertEquals(ROOT, AbstractAPIInterceptors.extractAwsTraceRoot("Self=1-aaaaaaaa-bbbbbbbbbbbbbbbbbbbbbbbb; Root=" + ROOT + ";Sampled=1"));
    }

    @ParameterizedTest(name = "[{index}] rejeté : {0}")
    @NullSource
    @ValueSource(strings = {
            "",
            "Parent=53995c3f42cd8ad8;Sampled=1",
            "Root=",
            "Root=1-67891233-ABCDEF012345678901234567",
            "Root=1-6789123-abcdef012345678901234567",
            "Root=1-67891233-abcdef01234567890123456",
            "Root=1-67891233-abcdef0123456789012345678",
            "Root=2-67891233-abcdef012345678901234567",
            "Root=1-6789123g-abcdef012345678901234567",
            "Root=abc",
            "root=1-67891233-abcdef012345678901234567"
    })
    void extract_invalideOuAbsent_retourneNull(String header) {
        assertNull(AbstractAPIInterceptors.extractAwsTraceRoot(header));
    }

    @ParameterizedTest(name = "[{index}] injection CR/LF rejetée")
    @ValueSource(strings = {
            "Root=1-67891233-abcdef012345678901234567\r\nX-Injecte: oui",
            "Root=1-67891233-abcdef0123456789012345\r\n67",
            "Root=1-67891233-abcdef012345678901234567\rSampled=1",
            "Root=\n1-67891233-abcdef012345678901234567"
    })
    void extract_crLf_retourneNull(String header) {
        assertNull(AbstractAPIInterceptors.extractAwsTraceRoot(header));
    }

    @Test
    void extract_sautDeLigneFinalEnBordDeSegment_valeurRetourneeSansCrLf() {
        // Un CR/LF en bordure de segment est retiré par strip() ; la valeur retournée est toujours le Root validé, sans caractère de contrôle
        String root = AbstractAPIInterceptors.extractAwsTraceRoot("Root=" + ROOT + "\n");
        assertEquals(ROOT, root);
        assertEquals(-1, root.indexOf('\n'));
        assertEquals(-1, root.indexOf('\r'));
    }

    @Test
    void extract_pasDeSegmentRootExploitableApresUnSegmentInvalide_retourneNull() {
        // Le premier segment Root= est le seul considéré : un Root invalide n'est pas « corrigé » par un second Root valide
        assertNull(AbstractAPIInterceptors.extractAwsTraceRoot("Root=INVALIDE;Root=" + ROOT));
    }

    @Test
    void extract_segmentsMultiples_premierRootValideGagne() {
        assertEquals(ROOT, AbstractAPIInterceptors.extractAwsTraceRoot("Root=" + ROOT + ";Root=1-aaaaaaaa-bbbbbbbbbbbbbbbbbbbbbbbb"));
    }

    @Test
    void extract_longueurMaximale256_acceptee_257_refusee() {
        String padding256 = "Root=" + ROOT + ";Parent=" + "x".repeat(256);
        String exactement256 = padding256.substring(0, AbstractAPIInterceptors.AWS_TRACE_HEADER_MAX_LENGTH);
        assertEquals(256, exactement256.length());
        assertEquals(ROOT, AbstractAPIInterceptors.extractAwsTraceRoot(exactement256));

        String trop = padding256.substring(0, AbstractAPIInterceptors.AWS_TRACE_HEADER_MAX_LENGTH + 1);
        assertNull(AbstractAPIInterceptors.extractAwsTraceRoot(trop), "au-delà de 256 caractères l'en-tête est ignoré, même avec un Root valide");
    }

    @Test
    void extract_plusDe256Caracteres_retourneNull() {
        assertNull(AbstractAPIInterceptors.extractAwsTraceRoot(HEADER + ";Pad=" + "z".repeat(300)));
    }

    // ====== preMatchingFilter / postMatchingFilter : MDC ======

    @Test
    void preMatching_enteteValide_poseLeMdc() {
        when(requestContext.getHeaderString(AbstractAPIInterceptors.HTTP_HEADER_AMZN_TRACE_ID)).thenReturn(HEADER);

        interceptors.preMatchingFilter(requestContext);

        assertEquals(ROOT, MDC.get(AbstractAPIInterceptors.MDC_AWS_TRACE_ID));
    }

    @Test
    void preMatching_enteteAbsent_pasDeMdc() {
        interceptors.preMatchingFilter(requestContext);

        assertNull(MDC.get(AbstractAPIInterceptors.MDC_AWS_TRACE_ID));
    }

    @Test
    void preMatching_enteteInvalide_retireUnMdcResiduel_neJournalisePasLaValeurBrute() {
        // Conteneur Lambda réutilisé : un MDC résiduel d'une invocation précédente ne doit pas survivre à une requête sans Root valide
        MDC.put(AbstractAPIInterceptors.MDC_AWS_TRACE_ID, "residuel");
        when(requestContext.getHeaderString(AbstractAPIInterceptors.HTTP_HEADER_AMZN_TRACE_ID)).thenReturn("Root=oups\r\nforge");

        interceptors.preMatchingFilter(requestContext);

        assertNull(MDC.get(AbstractAPIInterceptors.MDC_AWS_TRACE_ID));
    }

    @Test
    void preMatching_secondeRequete_remplaceLeMdc() {
        MDC.put(AbstractAPIInterceptors.MDC_AWS_TRACE_ID, "1-00000000-000000000000000000000000");
        when(requestContext.getHeaderString(AbstractAPIInterceptors.HTTP_HEADER_AMZN_TRACE_ID)).thenReturn(HEADER);

        interceptors.preMatchingFilter(requestContext);

        assertEquals(ROOT, MDC.get(AbstractAPIInterceptors.MDC_AWS_TRACE_ID));
    }

    @Test
    void postMatching_retireLeMdc() {
        MDC.put(AbstractAPIInterceptors.MDC_AWS_TRACE_ID, ROOT);

        interceptors.postMatchingFilter(responseContext);

        assertNull(MDC.get(AbstractAPIInterceptors.MDC_AWS_TRACE_ID));
    }

    @Test
    void postMatching_metriquesEnErreur_retireQuandMemeLeMdc() {
        HttpMetricsRecorder metriques = mock(HttpMetricsRecorder.class);
        doThrow(new IllegalStateException("métriques en panne")).when(metriques).logMetric(any(), org.mockito.ArgumentMatchers.anyInt());
        interceptors.httpMetrics = metriques;
        MDC.put(AbstractAPIInterceptors.MDC_AWS_TRACE_ID, ROOT);

        assertThrows(IllegalStateException.class, () -> interceptors.postMatchingFilter(responseContext));

        assertNull(MDC.get(AbstractAPIInterceptors.MDC_AWS_TRACE_ID), "le MDC ne doit jamais fuiter vers l'invocation suivante (finally)");
    }
}
