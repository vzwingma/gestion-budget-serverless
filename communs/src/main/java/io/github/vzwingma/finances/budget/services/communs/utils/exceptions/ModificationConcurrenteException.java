package io.github.vzwingma.finances.budget.services.communs.utils.exceptions;

import java.io.Serial;

/**
 * Modification concurrente d'une ressource (verrou optimiste, AP004 T4.2-V, ADR-011) : une autre requête a modifié la ressource
 * entre sa lecture et son écriture. Répond 409, avec un message distinct de celui du doublon d'identifiant d'opération
 * ({@link ConflictException}), sans détail technique (ni identifiant, ni version).
 */
public class ModificationConcurrenteException extends ConflictException {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Message exposé à l'appelant. */
    public static final String MESSAGE = "Modification concurrente : le budget a été modifié par une autre requête. Veuillez réessayer.";

    public ModificationConcurrenteException() {
        super(MESSAGE);
    }
}
