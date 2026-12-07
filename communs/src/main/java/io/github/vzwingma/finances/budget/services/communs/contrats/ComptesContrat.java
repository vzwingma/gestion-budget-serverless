package io.github.vzwingma.finances.budget.services.communs.contrats;

/**
 * Contrat d'URL du service {@code comptes}, partagé par le serveur ({@code ComptesAPIEnum}) et ses clients REST.
 * Les noms de paramètres de chemin sont figés : la liaison dépend du nom ({@code @RestPath} côté serveur, paramètre homonyme côté client).
 */
public final class ComptesContrat {

    /** Nom canonique du paramètre de chemin : identifiant du compte */
    public static final String PARAM_ID_COMPTE = "idCompte";
    /** Chemin de base du service */
    public static final String COMPTES_BASE = "/comptes/v2";
    /** Chemin d'un compte : {@code /{idCompte}} */
    public static final String COMPTES_ID = "/{" + PARAM_ID_COMPTE + "}";

    private ComptesContrat() {
        // Constantes uniquement
    }
}
