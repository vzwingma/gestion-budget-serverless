package io.github.vzwingma.finances.budget.serverless.services.operations.spi;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IParametragesDistantPort;
import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.model.SsCategorieOperations;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.util.List;

/**
 * Adaptateur du port {@link IParametragesDistantPort} vers le client REST {@link IParametragesRestClient}.
 * Délégation pure : retry, cache, traduction des erreurs et métriques restent portés par le client REST.
 */
@ApplicationScoped
public class ParametragesServiceAdapter implements IParametragesDistantPort {

    @Inject
    @RestClient
    IParametragesRestClient parametragesRestClient;

    @Override
    public Uni<SsCategorieOperations> getSsCategorieParId(String idCategorie) {
        return parametragesRestClient.getSsCategorieParId(idCategorie);
    }

    @Override
    public Uni<List<CategorieOperations>> getCategories() {
        return parametragesRestClient.getCategories();
    }
}
