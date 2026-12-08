package io.github.vzwingma.finances.budget.serverless.services.operations.utils;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationEtatEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.ReserveAlerteEnum;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Règle de calcul des réserves (ADR-014) : exemples chiffrés validés (réserve de 300).
 */
class ReserveUtilsTest {

    private static LigneOperation op(String id, String ssCat, double valeur, OperationEtatEnum etat, boolean reserve) {
        LigneOperation o = new LigneOperation();
        o.setId(id);
        LigneOperation.SsCategorie ss = new LigneOperation.SsCategorie();
        ss.setId(ssCat);
        o.setSsCategorie(ss);
        o.setValeur(valeur);
        o.setEtat(etat);
        if (reserve) {
            o.setReserve(new LigneOperation.Reserve());
        }
        return o;
    }

    private static LigneOperation reserve300() {
        return op("R", "S1", -300D, OperationEtatEnum.PREVUE, true);
    }

    @Test
    void sansDepense_restantEgalAuMontant() {
        LigneOperation r = reserve300();
        Map<String, Double> v = ReserveUtils.calculReserves(List.of(r));
        assertEquals(300D, r.getReserve().getRestant());
        assertEquals(ReserveAlerteEnum.AUCUNE, r.getReserve().getAlerte());
        assertEquals(-300D, v.get("R"));
    }

    @Test
    void depensesRealiseesEtPrevues_decomptees_autresSousCategoriesIgnorees() {
        LigneOperation r = reserve300();
        List<LigneOperation> ops = List.of(r,
                op("A", "S1", -70D, OperationEtatEnum.REALISEE, false),
                op("B", "S1", -50D, OperationEtatEnum.PREVUE, false),
                op("C", "S1", -999D, OperationEtatEnum.ANNULEE, false),
                op("D", "S2", -200D, OperationEtatEnum.REALISEE, false));
        Map<String, Double> v = ReserveUtils.calculReserves(ops);
        assertEquals(180D, r.getReserve().getRestant());
        assertEquals(ReserveAlerteEnum.AUCUNE, r.getReserve().getAlerte());
        // prévision de la sous-catégorie = ops (-120) + réserve (-180) = -300
        assertEquals(-180D, v.get("R"));
    }

    @Test
    void preAlerteA80Pourcent() {
        LigneOperation r = reserve300();
        ReserveUtils.calculReserves(List.of(r, op("A", "S1", -240D, OperationEtatEnum.REALISEE, false)));
        assertEquals(60D, r.getReserve().getRestant());
        assertEquals(ReserveAlerteEnum.PRE_ALERTE, r.getReserve().getAlerte());
    }

    @Test
    void depassement_restantA0_alerte_prevision350() {
        LigneOperation r = reserve300();
        Map<String, Double> v = ReserveUtils.calculReserves(List.of(r, op("A", "S1", -350D, OperationEtatEnum.REALISEE, false)));
        assertEquals(0D, r.getReserve().getRestant());
        assertEquals(ReserveAlerteEnum.DEPASSEMENT, r.getReserve().getAlerte());
        assertEquals(0D, Math.abs(v.get("R")));
    }

    @Test
    void consommationExactementEgale_restant0_sansDepassement() {
        LigneOperation r = reserve300();
        ReserveUtils.calculReserves(List.of(r, op("A", "S1", -300D, OperationEtatEnum.REALISEE, false)));
        assertEquals(0D, r.getReserve().getRestant());
        assertEquals(ReserveAlerteEnum.PRE_ALERTE, r.getReserve().getAlerte());
    }

    @Test
    void listeNulle_ouSansReserve() {
        assertTrue(ReserveUtils.calculReserves(null).isEmpty());
        assertTrue(ReserveUtils.calculReserves(List.of(op("A", "S1", -10D, OperationEtatEnum.PREVUE, false))).isEmpty());
        assertFalse(ReserveUtils.isReserve(null));
    }
}
