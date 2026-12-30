package io.github.vzwingma.finances.budget.services.communs.api.security;

/**
 * La liste des utilisateurs autorisés n'a pas pu être lue (base injoignable, timeout). Traduite en 503 par
 * {@link OidcIndisponibleFailureHandler} : ni accès accordé, ni 401/403 qui déconnecterait l'utilisateur côté IHM.
 */
public class UtilisateursIndisponiblesException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UtilisateursIndisponiblesException(Throwable cause) {
        super("Liste des utilisateurs autorisés indisponible", cause);
    }
}
