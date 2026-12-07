package io.github.vzwingma.finances.budget.services.communs.observabilite;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Longueur maximale de l'en-tête {@code X-Amzn-Trace-Id} de {@link TraceAws} (constante de visibilité package).
 */
class TestTraceAws {

    private static final String ROOT = "1-67891233-abcdef012345678901234567";

    @Test
    void extract_longueurMaximale256_acceptee_257_refusee() {
        String padding256 = "Root=" + ROOT + ";Parent=" + "x".repeat(256);
        String exactement256 = padding256.substring(0, TraceAws.AWS_TRACE_HEADER_MAX_LENGTH);
        assertEquals(256, exactement256.length());
        assertEquals(ROOT, TraceAws.extractAwsTraceRoot(exactement256));

        String trop = padding256.substring(0, TraceAws.AWS_TRACE_HEADER_MAX_LENGTH + 1);
        assertNull(TraceAws.extractAwsTraceRoot(trop), "au-delà de 256 caractères l'en-tête est ignoré, même avec un Root valide");
    }
}
