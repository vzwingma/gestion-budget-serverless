package io.github.vzwingma.finances.budget.serverless.services.operations.business.ports;

import io.smallrye.mutiny.Uni;

/**
 * Contrôle de propriété des comptes : seuls les propriétaires d'un compte (attribut {@code proprietaires}) accèdent à ses budgets
 * et à ses opérations. Le compte de destination d'un virement intercompte n'est volontairement pas soumis à ce contrôle.
 */
public interface IControleProprietaireAppProvider {

    /**
     * @param idCompte    id du compte
     * @param utilisateur login (email) de l'utilisateur authentifié
     * @return vrai si l'utilisateur fait partie des propriétaires du compte. Compte introuvable ou illisible : échec (404, 503)
     */
    Uni<Boolean> estProprietaire(String idCompte, String utilisateur);

    /**
     * @param idCompte    id du compte
     * @param utilisateur login (email) de l'utilisateur authentifié
     * @return terminé si l'utilisateur est propriétaire du compte, sinon échec {@code UserAccessForbiddenException} (403)
     */
    Uni<Void> verifierCompte(String idCompte, String utilisateur);

    /**
     * Même contrôle que {@link #verifierCompte}, sur le compte déduit de l'id du budget.
     *
     * @param idBudget    id du budget
     * @param utilisateur login (email) de l'utilisateur authentifié
     * @return terminé si l'utilisateur est propriétaire. Id de budget mal formé : échec {@code BudgetNotFoundException} (404)
     */
    Uni<Void> verifierBudget(String idBudget, String utilisateur);
}
