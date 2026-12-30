package io.github.vzwingma.finances.budget.serverless.services.operations.business;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IComptesDistantPort;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IControleProprietaireAppProvider;
import io.github.vzwingma.finances.budget.serverless.services.operations.utils.BudgetDataUtils;
import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.BudgetNotFoundException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.UserAccessForbiddenException;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Contrôle de propriété à partir de l'attribut {@code proprietaires} du compte (service comptes). Le login est comparé à
 * l'identique, comme dans l'IHM. Un compte sans propriétaire n'est accessible à personne.
 */
@ApplicationScoped
public class ControleProprietaireService implements IControleProprietaireAppProvider {

    private static final Logger LOGGER = LoggerFactory.getLogger(ControleProprietaireService.class);

    @Inject
    IComptesDistantPort comptesService;

    @Override
    public Uni<Boolean> estProprietaire(String idCompte, String utilisateur) {
        return comptesService.getCompteById(idCompte)
                .onItem().ifNull().failWith(() -> new DataNotFoundException("Compte bancaire " + idCompte + " non trouvé"))
                .map(compte -> estProprietaire(compte, utilisateur));
    }

    @Override
    public Uni<Void> verifierCompte(String idCompte, String utilisateur) {
        return estProprietaire(idCompte, utilisateur)
                .onItem().transformToUni(proprietaire -> {
                    if (Boolean.TRUE.equals(proprietaire)) {
                        return Uni.createFrom().voidItem();
                    }
                    LOGGER.warn("Accès refusé : l'utilisateur n'est pas propriétaire du compte {}", idCompte);
                    return Uni.createFrom().failure(new UserAccessForbiddenException("Seuls les propriétaires du compte peuvent accéder à ses budgets et à ses opérations"));
                });
    }

    @Override
    public Uni<Void> verifierBudget(String idBudget, String utilisateur) {
        try {
            return verifierCompte(BudgetDataUtils.getCompteFromBudgetId(idBudget), utilisateur);
        } catch (BudgetNotFoundException e) {
            return Uni.createFrom().failure(e);
        }
    }

    private static boolean estProprietaire(CompteBancaire compte, String utilisateur) {
        return utilisateur != null && compte.getProprietaires() != null
                && compte.getProprietaires().stream().anyMatch(proprietaire -> utilisateur.equals(proprietaire.getLogin()));
    }
}
