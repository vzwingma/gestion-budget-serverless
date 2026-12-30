package io.github.vzwingma.finances.budget.serverless.services.operations.utils;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationEtatEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.ReserveAlerteEnum;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Calcul des réserves mensuelles (ADR-014, plan 013).
 * <ul>
 *     <li>consommation d'une sous-catégorie = - Σ valeurs des opérations réalisées et prévues de la sous-catégorie, hors réserve</li>
 *     <li>restant = max(0, montant de la réserve - consommation)</li>
 *     <li>valeur effective de la réserve dans les soldes = restant, avec le signe de la réserve (dépense : négatif)</li>
 *     <li>alerte : DEPASSEMENT si consommation &gt; montant ; PRE_ALERTE si consommation &ge; 80 % du montant</li>
 * </ul>
 * Aucun blocage : le dépassement ramène le restant à 0.
 * Une réserve périodique hors échéance (planifiée) n'est pas consommée : restant = montant, sans alerte.
 */
public final class ReserveUtils {

    /** Seuil de pré-alerte : part du montant de la réserve consommée */
    public static final double SEUIL_PRE_ALERTE = 0.8;

    private ReserveUtils() {
        // utilitaire
    }

    /**
     * @param operation opération
     * @return true si l'opération est une réserve
     */
    public static boolean isReserve(LigneOperation operation) {
        return operation != null && operation.getReserve() != null;
    }

    /**
     * Réserve qui n'est active que certains mois (trimestrielle, semestrielle, annuelle). Une réserve ponctuelle ou mensuelle est active tous les mois.
     *
     * @param operation opération
     * @return true si l'opération est une réserve dont la période dépasse un mois
     */
    public static boolean isReservePeriodique(LigneOperation operation) {
        return isReserve(operation) && operation.getMensualite() != null && operation.getMensualite().getPeriode() != null
                && operation.getMensualite().getPeriode().getNbMois() > 1;
    }

    /**
     * Calcule le restant et l'alerte de chaque réserve de la liste (mise à jour du sous-objet {@code reserve}).
     *
     * @param operations opérations du budget
     * @return valeur effective (prise en compte dans les soldes et totaux) de chaque réserve, par id d'opération
     */
    public static Map<String, Double> calculReserves(List<LigneOperation> operations) {
        Map<String, Double> valeursEffectives = new HashMap<>();
        if (operations == null) {
            return valeursEffectives;
        }
        Map<String, Double> consommations = new HashMap<>();
        for (LigneOperation op : operations) {
            if (!isReserve(op) && op.getSsCategorie() != null && op.getSsCategorie().getId() != null && op.getValeur() != null
                    && (OperationEtatEnum.REALISEE.equals(op.getEtat()) || OperationEtatEnum.PREVUE.equals(op.getEtat()))) {
                consommations.merge(op.getSsCategorie().getId(), -op.getValeur(), Double::sum);
            }
        }
        for (LigneOperation op : operations) {
            if (isReserve(op)) {
                double valeur = op.getValeur() != null ? op.getValeur() : 0D;
                double montant = Math.abs(valeur);
                double consommation = !OperationEtatEnum.PLANIFIEE.equals(op.getEtat()) && op.getSsCategorie() != null && op.getSsCategorie().getId() != null
                        ? consommations.getOrDefault(op.getSsCategorie().getId(), 0D) : 0D;
                double restant = arrondi(Math.max(0D, montant - consommation));
                op.getReserve().setRestant(restant);
                op.getReserve().setAlerte(alerte(montant, consommation));
                valeursEffectives.put(op.getId(), valeur < 0 ? -restant : restant);
            }
        }
        return valeursEffectives;
    }

    private static ReserveAlerteEnum alerte(double montant, double consommation) {
        if (consommation > montant) {
            return ReserveAlerteEnum.DEPASSEMENT;
        }
        if (montant > 0 && consommation >= SEUIL_PRE_ALERTE * montant) {
            return ReserveAlerteEnum.PRE_ALERTE;
        }
        return ReserveAlerteEnum.AUCUNE;
    }

    private static double arrondi(double valeur) {
        return BigDecimal.valueOf(valeur).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
