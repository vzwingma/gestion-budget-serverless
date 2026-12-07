package io.github.vzwingma.finances.budget.serverless.services.comptes.api.enums;

import io.github.vzwingma.finances.budget.services.communs.contrats.ComptesContrat;

/**
 * Enum des URL d'API : les chemins délèguent au contrat partagé {@link ComptesContrat} (serveur et clients REST), les rôles restent propres au service.
 *
 * @author vzwingma
 */
public class ComptesAPIEnum {

    public static final String PARAM_ID_COMPTE = ComptesContrat.PARAM_ID_COMPTE;
    /**
     * Comptes
     */
    public static final String COMPTES_BASE = ComptesContrat.COMPTES_BASE;
    public static final String COMPTES_LIST = "/tous";
    public static final String COMPTES_ID = ComptesContrat.COMPTES_ID;
    /**
     * Roles
     */
    public static final String COMPTES_ROLE = "USER_COMPTES";


    private ComptesAPIEnum() {
        // Constructeur privé pour une classe enum
    }

}
