package io.github.vzwingma.finances.budget.services.communs.contrats;

/**
 * Contrat d'URL du service {@code parametrages}, partagé par le serveur ({@code ParametragesAPIEnum}) et ses clients REST.
 * Les noms de paramètres de chemin sont figés : la liaison dépend du nom ({@code @RestPath} côté serveur, paramètre homonyme côté client).
 */
public final class ParametragesContrat {

    /** Nom canonique du paramètre de chemin : identifiant de la catégorie ou sous-catégorie */
    public static final String PARAM_ID_CATEGORIE = "idCategorie";
    /** Chemin de base du service */
    public static final String PARAMS_BASE = "/parametres/v2";
    /** Chemin des catégories */
    public static final String PARAMS_CATEGORIES = "/categories";
    /** Chemin d'une catégorie : {@code /{idCategorie}} */
    public static final String PARAMS_CATEGORIE_ID = "/{" + PARAM_ID_CATEGORIE + "}";

    private ParametragesContrat() {
        // Constantes uniquement
    }
}
