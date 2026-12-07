package io.github.vzwingma.finances.budget.serverless.services.operations.spi;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IComptesDistantPort;
import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.rest.client.inject.RestClient;

/**
 * Adaptateur du port {@link IComptesDistantPort} vers le client REST {@link IComptesRestClient}.
 * Délégation pure : retry, cache, traduction des erreurs et métriques restent portés par le client REST.
 */
@ApplicationScoped
public class ComptesServiceAdapter implements IComptesDistantPort {

    @Inject
    @RestClient
    IComptesRestClient comptesRestClient;

    @Override
    public Uni<CompteBancaire> getCompteById(String idCompte) {
        return comptesRestClient.getCompteById(idCompte);
    }
}
