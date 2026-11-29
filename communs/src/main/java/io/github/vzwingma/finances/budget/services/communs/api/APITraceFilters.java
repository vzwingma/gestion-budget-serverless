package io.github.vzwingma.finances.budget.services.communs.api;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;
import org.jboss.resteasy.reactive.server.SimpleResourceInfo;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

/**
 * Filtres de trace des requêtes et réponses (journal DEBUG + ligne {@code [HTTP-METRIC]}), mutualisés pour les
 * 4 services (AP004 T2.1, ADR-009). Ils étaient auparavant déclarés dans chaque ressource ; le comportement est
 * inchangé : délégation à {@link AbstractAPIInterceptors} (donc à {@code HttpMetricsRecorder}).
 * <p>
 * Ordre : priorité par défaut (USER), identique à celle de l'ancienne déclaration dans les ressources et à celle de
 * {@code JwtSecurityFilter}. Aucune dépendance fonctionnelle entre les deux : le jeton est validé en amont par
 * {@code quarkus-oidc} ; ce filtre ne fait que mémoriser l'heure de début puis journaliser.
 */
@ApplicationScoped
public class APITraceFilters extends AbstractAPIInterceptors {

    @Override
    @ServerRequestFilter(preMatching = true)
    public void preMatchingFilter(ContainerRequestContext requestContext) {
        super.preMatchingFilter(requestContext);
    }

    /**
     * {@link SimpleResourceInfo} est fourni par RESTEasy Reactive (classe + nom de méthode connus au build) :
     * pas de réflexion, sûr en image native.
     */
    @Override
    @ServerResponseFilter
    public void postMatchingFilter(ContainerResponseContext responseContext, SimpleResourceInfo resourceInfo) {
        super.postMatchingFilter(responseContext, resourceInfo);
    }
}
