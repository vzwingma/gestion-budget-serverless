package io.github.vzwingma.finances.budget.services.communs.api.security;

import io.quarkus.security.AuthenticationFailedException;
import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.SecurityIdentityAugmentor;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

/**
 * Complète l'identité issue de {@code quarkus-oidc} (signature, {@code aud}, {@code exp} déjà validés par l'extension) :
 * <ul>
 *   <li>contrôle explicite de l'issuer Google (égalité stricte, deux formes acceptées) : l'extension est configurée avec
 *   {@code quarkus.oidc.token.issuer=any} car Google émet des {@code id_token} avec {@code accounts.google.com} ou
 *   {@code https://accounts.google.com} alors que la discovery n'annonce que la seconde ;</li>
 *   <li>exigence d'un claim {@code email} non vide et {@code email_verified} à {@code true} (booléen ou chaîne) ;</li>
 *   <li>attribution des rôles applicatifs ({@code app.security.roles}) aux seuls utilisateurs autorisés, c'est-à-dire présents
 *   dans la collection {@code utilisateurs} ({@link IUtilisateursAutorises}). Un autre compte Google reste authentifié mais sans
 *   rôle : 403 sur les endpoints {@code @RolesAllowed}. Liste illisible : 503, jamais d'accès par défaut.</li>
 * </ul>
 */
@ApplicationScoped
public class JwtRolesAugmentor implements SecurityIdentityAugmentor {

    private static final Logger LOG = LoggerFactory.getLogger(JwtRolesAugmentor.class);

    static final Set<String> GOOGLE_ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");

    @ConfigProperty(name = "app.security.roles", defaultValue = "USER_COMPTES,USER_OPERATIONS,USER_UTILISATEURS")
    Set<String> roles;

    @Inject
    IUtilisateursAutorises utilisateursAutorises;

    @Override
    public Uni<SecurityIdentity> augment(SecurityIdentity identity, AuthenticationRequestContext context) {
        if (identity.isAnonymous() || !(identity.getPrincipal() instanceof JsonWebToken jwt)) {
            return Uni.createFrom().item(identity);
        }
        String iss = jwt.getIssuer();
        if (iss == null || !GOOGLE_ISSUERS.contains(iss)) {
            LOG.warn("Token refusé : issuer inattendu");
            return Uni.createFrom().failure(new AuthenticationFailedException("Issuer invalide"));
        }
        String email = emailOf(jwt.getClaim("email"));
        if (email == null) {
            LOG.warn("Token refusé : claim email absent");
            return Uni.createFrom().failure(new AuthenticationFailedException("Email absent"));
        }
        if (!isEmailVerified(jwt.getClaim("email_verified"))) {
            LOG.warn("Token refusé : email non vérifié");
            return Uni.createFrom().failure(new AuthenticationFailedException("Email non vérifié"));
        }
        return utilisateursAutorises.estAutorise(email)
                .map(autorise -> {
                    if (!Boolean.TRUE.equals(autorise)) {
                        // L'email n'est pas journalisé : donnée personnelle d'un tiers
                        LOG.warn("Accès refusé : compte Google absent de la liste des utilisateurs autorisés");
                        return identity;
                    }
                    return QuarkusSecurityIdentity.builder(identity).addRoles(roles).build();
                });
    }

    /**
     * L'email doit être une valeur non nulle, non vide et non blanche ({@code JsonValue.NULL} et {@code JsonString} vide refusés).
     *
     * @return l'email du jeton, ou {@code null} s'il est absent ou vide
     */
    private static String emailOf(Object claim) {
        if (claim == null || JsonValue.NULL.equals(claim)) {
            return null;
        }
        String value = claim instanceof JsonString js ? js.getString() : claim.toString();
        return value.isBlank() ? null : value;
    }

    /**
     * Google peut émettre {@code email_verified} en booléen ou en chaîne : les formes {@code true} sont acceptées
     * ({@code Boolean.TRUE}, chaîne "true", {@code JsonValue.TRUE}, {@code JsonString} "true"). Tout le reste est refusé.
     */
    private static boolean isEmailVerified(Object claim) {
        if (Boolean.TRUE.equals(claim) || JsonValue.TRUE.equals(claim)) {
            return true;
        }
        if (claim instanceof JsonString js) {
            return "true".equals(js.getString());
        }
        return claim instanceof CharSequence cs && "true".contentEquals(cs);
    }
}
