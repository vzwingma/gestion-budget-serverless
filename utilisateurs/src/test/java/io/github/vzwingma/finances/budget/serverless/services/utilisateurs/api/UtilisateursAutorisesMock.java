package io.github.vzwingma.finances.budget.serverless.services.utilisateurs.api;

import io.github.vzwingma.finances.budget.services.communs.api.security.IUtilisateursAutorises;
import io.github.vzwingma.finances.budget.services.communs.api.security.UtilisateursIndisponiblesException;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Remplace, dans tous les {@code @QuarkusTest} du module, la lecture de la collection {@code utilisateurs} :
 * tout email est autorisé, sauf {@link #EMAIL_INCONNU} (refusé) et {@link #EMAIL_BASE_INDISPONIBLE} (liste illisible).
 */
@Mock
@ApplicationScoped
public class UtilisateursAutorisesMock implements IUtilisateursAutorises {

    static final String EMAIL_INCONNU = "inconnu@world.com";
    static final String EMAIL_BASE_INDISPONIBLE = "base.indisponible@world.com";

    @Override
    public Uni<Boolean> estAutorise(String email) {
        if (EMAIL_BASE_INDISPONIBLE.equals(email)) {
            return Uni.createFrom().failure(new UtilisateursIndisponiblesException(new IllegalStateException("base injoignable")));
        }
        return Uni.createFrom().item(!EMAIL_INCONNU.equals(email));
    }
}
