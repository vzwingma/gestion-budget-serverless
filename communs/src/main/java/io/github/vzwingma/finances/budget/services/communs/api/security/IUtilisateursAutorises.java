package io.github.vzwingma.finances.budget.services.communs.api.security;

import io.smallrye.mutiny.Uni;

/**
 * Liste des utilisateurs autorisés à utiliser l'application : un compte Google authentifié mais absent de cette liste
 * n'obtient aucun rôle applicatif (voir {@link JwtRolesAugmentor}).
 */
public interface IUtilisateursAutorises {

    /**
     * @param email email vérifié du jeton Google
     * @return {@code true} si l'utilisateur est autorisé, {@code false} sinon ; échec {@link UtilisateursIndisponiblesException}
     * si la liste ne peut pas être lue (jamais d'autorisation par défaut)
     */
    Uni<Boolean> estAutorise(String email);
}
