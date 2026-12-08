package io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation;

/**
 * Niveau d'alerte d'une réserve (ADR-014), calculé par l'API à partir de la consommation de la sous-catégorie.
 */
public enum ReserveAlerteEnum {
    /** Consommation sous le seuil de pré-alerte */
    AUCUNE,
    /** Consommation supérieure ou égale au seuil de pré-alerte (80 %), sans dépassement */
    PRE_ALERTE,
    /** Consommation supérieure au montant de la réserve (le restant est alors 0) */
    DEPASSEMENT
}
