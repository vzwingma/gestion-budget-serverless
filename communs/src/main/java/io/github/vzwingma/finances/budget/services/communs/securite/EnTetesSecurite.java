package io.github.vzwingma.finances.budget.services.communs.securite;

/**
 * En-têtes HTTP de sécurité partagés entre l'exposition REST et les clients inter-services.
 */
public final class EnTetesSecurite {

    /** En-tête portant la clé API */
    public static final String HTTP_HEADER_API_KEY = "X-Api-Key";

    private EnTetesSecurite() {
        // constantes uniquement
    }
}
