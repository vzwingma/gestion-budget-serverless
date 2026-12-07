package io.github.vzwingma.finances.budget.services.communs.observabilite;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Extraction du Root de l'en-tête {@code X-Amzn-Trace-Id} par {@link TraceAws} : nominal, absent, malformé, injection CR/LF, longueur max.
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

    @Test
    void extract_nominal_rootSeulOuAvecParentEtSampled() {
        assertEquals(ROOT, TraceAws.extractAwsTraceRoot("Root=" + ROOT));
        assertEquals(ROOT, TraceAws.extractAwsTraceRoot("Root=" + ROOT + ";Parent=53995c3f42cd8ad8;Sampled=1"));
        assertEquals(ROOT, TraceAws.extractAwsTraceRoot("Parent=53995c3f42cd8ad8; Root=" + ROOT + ";Sampled=1"), "Root non en première position, espaces tolérés");
    }

    @Test
    void extract_enTeteAbsentOuVide_null() {
        assertNull(TraceAws.extractAwsTraceRoot(null));
        assertNull(TraceAws.extractAwsTraceRoot(""));
    }

    @Test
    void extract_sansRoot_null() {
        assertNull(TraceAws.extractAwsTraceRoot("Parent=53995c3f42cd8ad8;Sampled=1"));
    }

    @Test
    void extract_rootMalforme_null() {
        assertNull(TraceAws.extractAwsTraceRoot("Root="));
        assertNull(TraceAws.extractAwsTraceRoot("Root=abc"));
        assertNull(TraceAws.extractAwsTraceRoot("Root=2-67891233-abcdef012345678901234567"), "version != 1");
        assertNull(TraceAws.extractAwsTraceRoot("Root=1-6789123-abcdef012345678901234567"), "epoch trop court");
        assertNull(TraceAws.extractAwsTraceRoot("Root=1-67891233-abcdef01234567890123456"), "identifiant trop court");
        assertNull(TraceAws.extractAwsTraceRoot("Root=1-67891233-abcdef0123456789012345678"), "identifiant trop long");
        assertNull(TraceAws.extractAwsTraceRoot("Root=1-67891233-ghijkl012345678901234567"), "caractères non hexadécimaux");
    }

    @Test
    void extract_majuscules_refusees() {
        assertNull(TraceAws.extractAwsTraceRoot("Root=1-67891233-ABCDEF012345678901234567"), "hexadécimal minuscule uniquement");
    }

    @Test
    void extract_crLf_refuse() {
        String crlf = "\r\n";
        assertNull(TraceAws.extractAwsTraceRoot("Root=" + ROOT + crlf + "X-Injecte: 1"));
        assertEquals(ROOT, TraceAws.extractAwsTraceRoot("Root=" + ROOT + "\n"), "LF en bordure retire par strip() : Root retourne propre");
        assertNull(TraceAws.extractAwsTraceRoot("Root=1-67891233-abcdef01234567" + crlf + "8901234567"));
    }
}
