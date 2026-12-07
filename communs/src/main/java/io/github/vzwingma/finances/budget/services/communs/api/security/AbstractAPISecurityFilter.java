package io.github.vzwingma.finances.budget.services.communs.api.security;

import io.github.vzwingma.finances.budget.services.communs.securite.EnTetesSecurite;
import io.github.vzwingma.finances.budget.services.communs.securite.JwtSecurityContext;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.inject.Inject;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.UriInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;



/**
 * Filtre HTTP des API : expose au contexte applicatif l'identité validée par {@code quarkus-oidc} (ADR-005) et la clé API.
 * La validation du jeton (signature, iss, aud, exp, rotation JWKS) est entièrement déléguée à l'extension.
 */
public abstract class AbstractAPISecurityFilter implements ContainerRequestFilter {


    /** En-tête portant la clé API (délègue à {@link EnTetesSecurite}). */
    public static final String HTTP_HEADER_API_KEY = EnTetesSecurite.HTTP_HEADER_API_KEY;
    private final Logger logger = LoggerFactory.getLogger(AbstractAPISecurityFilter.class);

    @Inject
    JwtSecurityContext securityContext;


    /**
     * Identité authentifiée par {@code quarkus-oidc} (signature, iss, aud, exp validés par l'extension).
     */
    @Inject
    SecurityIdentity identity;

    /**
     * Filtre de sécurité sur JWT
     *
     * @param requestContext requête
     */
    @Override
    public void filter(ContainerRequestContext requestContext) {
        String apiKey = requestContext.getHeaders().getFirst(HTTP_HEADER_API_KEY);
        boolean isInfoPath = isInfoPath(requestContext);

        if (identity != null && !identity.isAnonymous()) {
            securityContext.setIdentity(identity);
        }
        else {
            if (isInfoPath) {
                logger.debug("Aucune identité authentifiée. Accès anonyme.");
            } else {
                logger.warn("Aucune identité authentifiée. Accès anonyme.");
            }
        }
        if(apiKey == null || apiKey.isEmpty()){
            if (isInfoPath) {
                logger.debug("Clé API non trouvée");
            } else {
                logger.warn("Clé API non trouvée");
            }
        }
        else {
            securityContext.setApiKey(apiKey);
        }
        // Le SecurityContext JAX-RS reste celui de Quarkus (SecurityIdentity, @RolesAllowed) : ne pas le surcharger
    }

    /**
     * @param requestContext requête
     * @return true si le chemin de la requête se termine par {@code /_info} (endpoint public, accès anonyme attendu)
     */
    private static boolean isInfoPath(ContainerRequestContext requestContext) {
        UriInfo uriInfo = requestContext.getUriInfo();
        String path = uriInfo != null ? uriInfo.getPath() : null;
        return path != null && path.endsWith(InfoPublicTenantResolver.INFO_PATH_SUFFIX);
    }
}
