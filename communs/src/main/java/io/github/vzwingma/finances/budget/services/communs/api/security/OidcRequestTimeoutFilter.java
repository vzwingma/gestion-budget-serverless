package io.github.vzwingma.finances.budget.services.communs.api.security;

import io.quarkus.arc.Unremovable;
import io.quarkus.oidc.common.OidcEndpoint;
import io.quarkus.oidc.common.OidcRequestFilter;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;

/**
 * Configure un délai de connexion et d'inactivité pour les requêtes HTTP du client OIDC (discovery, JWKS, ...)
 * vers le fournisseur (AP004 T4.3-bis,
 * {@code BUG-AP004-T4.3-OIDC-TIMEOUT}).
 * <p>
 * {@code quarkus.oidc.connection-timeout} ne s'applique qu'à l'établissement de la connexion TCP
 * ({@code OidcCommonUtils.setHttpClientOptions} -> {@code HttpClientOptions.setConnectTimeout}) ; aucune propriété standard de
 * {@code quarkus-oidc} 4.0.1 ne limite l'attente de la réponse. Un fournisseur qui accepte la connexion sans répondre bloquait
 * donc l'authentification jusqu'au timeout de la Lambda (15 s, 504 de l'API Gateway). Ce filtre pose
 * {@code HttpRequest.timeout(...)} : ce délai couvre la connexion et l'inactivité, mais ne garantit pas de limite
 * totale si des données continuent d'arriver. L'échec produit est traité par {@link OidcIndisponibleFailureHandler}
 * (503 générique).
 * <p>
 * {@code @Unremovable} : le bean n'est injecté nulle part ({@code quarkus-oidc} le retrouve par {@code Arc.container().listAll}), ArC le supprimerait sinon.
 * Aucune réflexion (bean CDI découvert à la construction), aucun log, aucun accès au corps de la requête ou de la réponse.
 */
@ApplicationScoped
@Unremovable
@OidcEndpoint(OidcEndpoint.Type.ALL)
public class OidcRequestTimeoutFilter implements OidcRequestFilter {

    /** Délai de connexion et d'inactivité : cohérent avec {@code quarkus.oidc.connection-timeout} (3 s). */
    private final long timeoutMs;

    OidcRequestTimeoutFilter(@ConfigProperty(name = "budget.oidc.request-timeout", defaultValue = "3S") Duration timeout) {
        this.timeoutMs = timeout.toMillis();
    }

    @Override
    public Uni<Void> filter(OidcRequestFilterContext context) {
        return Uni.createFrom().item(() -> {
            context.request().timeout(timeoutMs);
            return (Void) null;
        });
    }
}
