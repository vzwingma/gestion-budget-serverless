package io.github.vzwingma.finances.budget.serverless.services.operations.spi;

import io.github.vzwingma.finances.budget.services.communs.contrats.ComptesContrat;
import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.annotation.RegisterProvider;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * Client REST MicroProfile du service {@code comptes} (détail technique du SPI ; le métier dépend du port {@code IComptesDistantPort}).
 */
@Produces("application/json")
@Path(ComptesContrat.COMPTES_BASE)
@RegisterRestClient(configKey = "comptes-service")
@RegisterClientHeaders(RequestJWTHeaderFactory.class)
@RegisterProvider(ComptesRestClientMetricsFilter.class)
@RegisterProvider(ServicesDistantsResponseExceptionMapper.class)
public interface IComptesRestClient {

    /**
     * Recherche du compte
     *
     * @param idCompte id du Compte
     * @return compte correspondant. Échecs : 404 -> DataNotFoundException ; 401, 403, 429, 5xx,
     * connexion, timeout -> ServiceDistantIndisponibleException (503). Un seul retry, sur connexion refusée et 429/502/503/504.
     */
    @GET
    @TraductionErreursServiceDistant(client = "comptes", method = "GET")
    @Path(ComptesContrat.COMPTES_ID)
    @Retry(maxRetries = 1, delay = 200, jitter = 100, retryOn = ServiceDistantTransitoireException.class)
    Uni<CompteBancaire> getCompteById(String idCompte);
}
