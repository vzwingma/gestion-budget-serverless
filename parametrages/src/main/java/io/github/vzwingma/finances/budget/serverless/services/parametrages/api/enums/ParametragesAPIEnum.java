package io.github.vzwingma.finances.budget.serverless.services.parametrages.api.enums;

import io.github.vzwingma.finances.budget.services.communs.contrats.ParametragesContrat;

/**
 * Enum des URL d'API : les chemins délèguent au contrat partagé {@link ParametragesContrat} (serveur et clients REST).
 *
 * @author vzwingma
 */
public class ParametragesAPIEnum {

    public static final String PARAM_ID_CATEGORIE = ParametragesContrat.PARAM_ID_CATEGORIE;
    /**
     * Paramétrages
     */
    public static final String PARAMS_BASE = ParametragesContrat.PARAMS_BASE;
    public static final String PARAMS_CATEGORIES = ParametragesContrat.PARAMS_CATEGORIES;
    public static final String PARAMS_CATEGORIE_ID = ParametragesContrat.PARAMS_CATEGORIE_ID;

    private ParametragesAPIEnum() {
        // Constructeur privé pour une classe enum
    }
}
