package io.github.vzwingma.finances.budget.serverless.services.operations.spi;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IComptesDistantPort;
import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Adaptateur du port {@link IComptesDistantPort} vers le client REST {@link IComptesRestClient}.
 * Retry, traduction des erreurs et métriques restent portés par le client REST.
 * <p>
 * Portée requête : un compte déjà lu avec succès est réutilisé jusqu'à la fin de la requête HTTP. Le contrôle de propriété, qui
 * précède chaque cas d'usage, n'ajoute donc pas de second appel au service comptes. Un échec n'est jamais conservé.
 */
@RequestScoped
public class ComptesServiceAdapter implements IComptesDistantPort {

    @Inject
    @RestClient
    IComptesRestClient comptesRestClient;

    private final Map<String, CompteBancaire> comptesLus = Collections.synchronizedMap(new HashMap<>());

    @Override
    public Uni<CompteBancaire> getCompteById(String idCompte) {
        CompteBancaire dejaLu = comptesLus.get(idCompte);
        if (dejaLu != null) {
            return Uni.createFrom().item(dejaLu);
        }
        return comptesRestClient.getCompteById(idCompte)
                .onItem().ifNotNull().invoke(compte -> comptesLus.put(idCompte, compte));
    }
}
