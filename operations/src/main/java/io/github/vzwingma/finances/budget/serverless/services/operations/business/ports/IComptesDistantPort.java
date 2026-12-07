package io.github.vzwingma.finances.budget.serverless.services.operations.business.ports;

import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.smallrye.mutiny.Uni;

/**
 * Port sortant : accès aux comptes bancaires exposés par le service distant {@code comptes}.
 * Implémenté par un adaptateur du SPI ; le métier ne dépend d'aucune technologie de transport.
 */
public interface IComptesDistantPort {

    /**
     * Recherche du compte
     *
     * @param idCompte id du Compte
     * @return compte correspondant. Échecs : 404 -> DataNotFoundException ; 401, 403, 429, 5xx,
     * connexion, timeout -> ServiceDistantIndisponibleException (503).
     */
    Uni<CompteBancaire> getCompteById(String idCompte);
}
