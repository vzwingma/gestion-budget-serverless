package io.github.vzwingma.finances.budget.services.communs.observabilite;

import java.util.regex.Pattern;

/**
 * Trace AWS (X-Ray) partagée entre l'exposition REST et les clients inter-services (AP004 T3.2b, ADR-010).
 */
public final class TraceAws {

    /** En-tête posé par l'API Gateway / ALB, propagé aux appels inter-services. */
    public static final String HTTP_HEADER_AMZN_TRACE_ID = "X-Amzn-Trace-Id";
    /** Clé MDC de l'identifiant de trace AWS (affichée par le format de log : {@code %X{awsTraceId}}). */
    public static final String MDC_AWS_TRACE_ID = "awsTraceId";
    /** Longueur maximale acceptée pour l'en-tête entrant : au-delà, il est ignoré. */
    static final int AWS_TRACE_HEADER_MAX_LENGTH = 256;
    private static final String AWS_TRACE_ROOT_PREFIX = "Root=";
    /** Format strict du {@code Root} AWS X-Ray : version 1, epoch hexadécimal sur 8 caractères, identifiant sur 24 caractères. */
    private static final Pattern AWS_TRACE_ROOT_PATTERN = Pattern.compile("^1-[0-9a-f]{8}-[0-9a-f]{24}$");

    private TraceAws() {
        // utilitaire
    }

    /**
     * Extrait le {@code Root=} de l'en-tête {@code X-Amzn-Trace-Id} ({@code Root=1-...;Parent=...;Sampled=1}).
     *
     * @param header valeur brute de l'en-tête (non fiable)
     * @return le {@code Root} s'il respecte le format {@code 1-xxxxxxxx-xxxxxxxxxxxxxxxxxxxxxxxx} (hexadécimal minuscule),
     * sinon {@code null} (en-tête absent, trop long ou invalide, y compris avec CR/LF). La valeur brute n'est jamais journalisée.
     */
    public static String extractAwsTraceRoot(String header) {
        if (header == null || header.length() > AWS_TRACE_HEADER_MAX_LENGTH) {
            return null;
        }
        for (String part : header.split(";")) {
            String element = part.strip();
            if (element.startsWith(AWS_TRACE_ROOT_PREFIX)) {
                String root = element.substring(AWS_TRACE_ROOT_PREFIX.length());
                // matches() exige la correspondance complète : un saut de ligne final est refusé
                return AWS_TRACE_ROOT_PATTERN.matcher(root).matches() ? root : null;
            }
        }
        return null;
    }
}
