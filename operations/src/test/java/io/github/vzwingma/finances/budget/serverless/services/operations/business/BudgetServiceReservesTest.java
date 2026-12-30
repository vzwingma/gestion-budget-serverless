package io.github.vzwingma.finances.budget.serverless.services.operations.business;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.BudgetMensuel;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationEtatEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationPeriodiciteEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationTypeEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.ReserveAlerteEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IComptesDistantPort;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IOperationsRepository;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IParametragesDistantPort;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.MockDataBudgets;
import io.github.vzwingma.finances.budget.serverless.services.operations.utils.BudgetDataUtils;
import io.github.vzwingma.finances.budget.services.communs.data.model.SsCategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.BadParametersException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.ConflictException;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.Month;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/**
 * Réserves mensuelles (plan 013, ADR-014) : validation à l'écriture, unicité, solde, reconduction.
 */
class BudgetServiceReservesTest {

    private static final String SS_CAT = "ss-carburant";
    private final Clock clock = Clock.fixed(Instant.parse("2026-07-10T10:15:30Z"), ZoneOffset.UTC);

    private BudgetService budgetService;
    private IOperationsRepository repo;
    private IParametragesDistantPort parametrages;

    @BeforeEach
    void setup() {
        repo = mock(IOperationsRepository.class);
        IComptesDistantPort comptes = mock(IComptesDistantPort.class);
        parametrages = mock(IParametragesDistantPort.class);
        OperationsService operationsService = spy(new OperationsService());
        operationsService.setDataOperationsProvider(repo);
        operationsService.setClock(clock);
        budgetService = spy(new BudgetService());
        budgetService.setDataOperationsProvider(repo);
        budgetService.setComptesService(comptes);
        budgetService.setOperationsAppProvider(operationsService);
        budgetService.setParametragesService(parametrages);
        budgetService.setClock(clock);
        when(comptes.getCompteById(anyString())).thenReturn(Uni.createFrom().item(MockDataBudgets.getCompteC1()));
        when(repo.sauvegardeBudgetMensuel(any(BudgetMensuel.class))).thenReturn(Uni.createFrom().item(new BudgetMensuel()));
    }

    private BudgetMensuel budget() {
        BudgetMensuel budget = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        budget.getListeOperations().clear();
        when(repo.chargeBudgetMensuel(anyString())).thenReturn(Uni.createFrom().item(budget));
        return budget;
    }

    private void ssCategorieAutorisee(boolean autorisee) {
        SsCategorieOperations ss = new SsCategorieOperations(SS_CAT);
        ss.setReserveAutorisee(autorisee);
        when(parametrages.getSsCategorieParId(SS_CAT)).thenReturn(Uni.createFrom().item(ss));
    }

    private static LigneOperation ligne(String id, double valeur, OperationEtatEnum etat, boolean reserve) {
        LigneOperation op = new LigneOperation();
        op.setId(id);
        op.setLibelle("op " + id);
        op.setTypeOperation(OperationTypeEnum.DEPENSE);
        op.setValeur(valeur);
        op.setEtat(etat);
        LigneOperation.Categorie cat = new LigneOperation.Categorie();
        cat.setId("cat-transport");
        op.setCategorie(cat);
        LigneOperation.SsCategorie ss = new LigneOperation.SsCategorie();
        ss.setId(SS_CAT);
        op.setSsCategorie(ss);
        if (reserve) {
            op.setReserve(new LigneOperation.Reserve());
        }
        return op;
    }

    @Test
    void creationReserve_autorisee_soldeFinDeMoisUtiliseLeRestant() {
        BudgetMensuel budget = budget();
        ssCategorieAutorisee(true);
        budget.getListeOperations().add(ligne("A", -120D, OperationEtatEnum.REALISEE, false));
        double soldeAvant = budget.getSoldes().getSoldeAtFinMoisPrecedent();

        BudgetMensuel resultat = budgetService.createOperationInBudget(budget.getId(), ligne("R", -300D, OperationEtatEnum.PREVUE, true), "u").await().indefinitely();

        LigneOperation reserve = resultat.getListeOperations().stream().filter(o -> o.getReserve() != null).findFirst().orElseThrow();
        assertEquals(180D, reserve.getReserve().getRestant());
        assertEquals(ReserveAlerteEnum.AUCUNE, reserve.getReserve().getAlerte());
        // solde fin de mois = solde précédent + opération (-120) + restant de la réserve (-180)
        assertEquals(soldeAvant - 300D, resultat.getSoldes().getSoldeAtFinMoisCourant(), 0.001);
        // solde à date : la réserve n'est jamais réalisée
        assertEquals(soldeAvant - 120D, resultat.getSoldes().getSoldeAtMaintenant(), 0.001);
        assertEquals(-300D, resultat.getTotauxParSSCategories().get(SS_CAT).getTotalAtFinMoisCourant(), 0.001);
    }

    @Test
    void creationReserve_sousCategorieNonAutorisee_refusee() {
        budget();
        ssCategorieAutorisee(false);
        CompletionException e = assertThrows(CompletionException.class,
                () -> budgetService.createOperationInBudget("C1_2022_01", ligne("R", -300D, OperationEtatEnum.PREVUE, true), "u").await().indefinitely());
        assertInstanceOf(BadParametersException.class, e.getCause());
    }

    @Test
    void creationReserve_sousCategorieInconnue_refusee() {
        budget();
        when(parametrages.getSsCategorieParId(SS_CAT)).thenReturn(Uni.createFrom().nullItem());
        CompletionException e = assertThrows(CompletionException.class,
                () -> budgetService.createOperationInBudget("C1_2022_01", ligne("R", -300D, OperationEtatEnum.PREVUE, true), "u").await().indefinitely());
        assertInstanceOf(BadParametersException.class, e.getCause());
    }

    @Test
    void reserve_changementEtat_refuse() {
        budget();
        ssCategorieAutorisee(true);
        for (OperationEtatEnum etat : new OperationEtatEnum[]{OperationEtatEnum.REALISEE, OperationEtatEnum.REPORTEE, OperationEtatEnum.ANNULEE}) {
            CompletionException e = assertThrows(CompletionException.class,
                    () -> budgetService.createOperationInBudget("C1_2022_01", ligne("R", -300D, etat, true), "u").await().indefinitely());
            assertInstanceOf(BadParametersException.class, e.getCause());
        }
    }

    @Test
    void reserve_sansSousCategorie_refusee() {
        budget();
        LigneOperation reserve = ligne("R", -300D, OperationEtatEnum.PREVUE, true);
        reserve.setSsCategorie(null);
        CompletionException e = assertThrows(CompletionException.class,
                () -> budgetService.createOperationInBudget("C1_2022_01", reserve, "u").await().indefinitely());
        assertInstanceOf(BadParametersException.class, e.getCause());
    }

    @Test
    void deuxiemeReserve_memeSousCategorie_conflit_maisModificationDeLaMemeReserveOk() {
        BudgetMensuel budget = budget();
        ssCategorieAutorisee(true);
        budget.getListeOperations().add(ligne("R1", -300D, OperationEtatEnum.PREVUE, true));

        CompletionException e = assertThrows(CompletionException.class,
                () -> budgetService.createOperationInBudget(budget.getId(), ligne("R2", -200D, OperationEtatEnum.PREVUE, true), "u").await().indefinitely());
        assertInstanceOf(ConflictException.class, e.getCause());

        // modification de la réserve existante (changement de montant) : autorisée
        BudgetMensuel maj = budgetService.addOrUpdateOperationInBudget(budget.getId(), ligne("R1", -400D, OperationEtatEnum.PREVUE, true), "u").await().indefinitely();
        assertEquals(400D, maj.getListeOperations().stream().filter(o -> "R1".equals(o.getId())).findFirst().orElseThrow().getReserve().getRestant());
    }

    @Test
    void depassement_restantA0_alerte_nonBloquant() {
        BudgetMensuel budget = budget();
        ssCategorieAutorisee(true);
        budget.getListeOperations().add(ligne("R", -300D, OperationEtatEnum.PREVUE, true));

        BudgetMensuel resultat = budgetService.createOperationInBudget(budget.getId(), ligne("A", -350D, OperationEtatEnum.REALISEE, false), "u").await().indefinitely();

        LigneOperation reserve = resultat.getListeOperations().stream().filter(o -> o.getReserve() != null).findFirst().orElseThrow();
        assertEquals(0D, reserve.getReserve().getRestant());
        assertEquals(ReserveAlerteEnum.DEPASSEMENT, reserve.getReserve().getAlerte());
        // prévision de la sous-catégorie = max(réserve, opérations) = 350
        assertEquals(-350D, resultat.getTotauxParSSCategories().get(SS_CAT).getTotalAtFinMoisCourant(), 0.001);
    }

    @Test
    void clonageMoisSuivant_reserveReconduiteAIdentique() {
        LigneOperation reserve = ligne("R", -300D, OperationEtatEnum.PREVUE, true);
        reserve.getReserve().setRestant(42D);
        reserve.getReserve().setAlerte(ReserveAlerteEnum.DEPASSEMENT);

        LigneOperation clone = BudgetDataUtils.cloneOperationToMoisSuivant(reserve, clock);

        assertNotNull(clone.getReserve());
        assertNotSame(reserve.getReserve(), clone.getReserve());
        assertNull(clone.getReserve().getRestant());
        assertEquals(ReserveAlerteEnum.AUCUNE, clone.getReserve().getAlerte());
        assertEquals(-300D, clone.getValeur());
        assertEquals(OperationEtatEnum.PREVUE, clone.getEtat());
        assertNotEquals(reserve.getId(), clone.getId());
        assertEquals(SS_CAT, clone.getSsCategorie().getId());
    }

    private static LigneOperation reservePeriodique(OperationPeriodiciteEnum periode, int prochaineEcheance, OperationEtatEnum etat) {
        LigneOperation reserve = ligne("R", -300D, etat, true);
        LigneOperation.Mensualite mensualite = new LigneOperation.Mensualite();
        mensualite.setPeriode(periode);
        mensualite.setProchaineEcheance(prochaineEcheance);
        reserve.setMensualite(mensualite);
        return reserve;
    }

    /** Ouvre le mois suivant un budget contenant la seule opération donnée (le budget précédent est clos au passage). */
    private BudgetMensuel ouvrirMoisSuivant(LigneOperation operation) {
        BudgetMensuel precedent = budget();
        precedent.getListeOperations().add(operation);
        when(repo.chargeDernierBudgetAvant(anyString(), any(Month.class), anyInt())).thenReturn(Uni.createFrom().item(precedent));
        Month moisSuivant = precedent.getMois().plus(1);
        int annee = Month.JANUARY.equals(moisSuivant) ? precedent.getAnnee() + 1 : precedent.getAnnee();
        return budgetService.initNewBudget(MockDataBudgets.getCompteC1(), moisSuivant, annee).await().indefinitely();
    }

    @Test
    void moisSuivant_reservePonctuelleOuMensuelle_reconduiteUneSeuleFois() {
        for (LigneOperation reserve : List.of(
                ligne("R", -300D, OperationEtatEnum.PREVUE, true),
                reservePeriodique(OperationPeriodiciteEnum.PONCTUELLE, -1, OperationEtatEnum.PREVUE),
                reservePeriodique(OperationPeriodiciteEnum.MENSUELLE, 1, OperationEtatEnum.PREVUE))) {
            List<LigneOperation> operations = ouvrirMoisSuivant(reserve).getListeOperations();

            assertEquals(1, operations.size());
            assertNotNull(operations.getFirst().getReserve());
            assertEquals(OperationEtatEnum.PREVUE, operations.getFirst().getEtat());
            assertEquals(-300D, operations.getFirst().getValeur());
        }
    }

    @Test
    void moisSuivant_reserveAnnuelle_planifieeSansImpactSurLeSolde() {
        BudgetMensuel suivant = ouvrirMoisSuivant(reservePeriodique(OperationPeriodiciteEnum.ANNUELLE, 12, OperationEtatEnum.PREVUE));
        budgetService.recalculSoldes(suivant);

        // une seule ligne : la réserve non consommée n'est pas reportée « en retard »
        assertEquals(1, suivant.getListeOperations().size());
        LigneOperation reserve = suivant.getListeOperations().getFirst();
        assertNotNull(reserve.getReserve());
        assertEquals(OperationEtatEnum.PLANIFIEE, reserve.getEtat());
        assertEquals(OperationPeriodiciteEnum.ANNUELLE, reserve.getMensualite().getPeriode());
        assertEquals(11, reserve.getMensualite().getProchaineEcheance());
        assertEquals(suivant.getSoldes().getSoldeAtFinMoisPrecedent(), suivant.getSoldes().getSoldeAtFinMoisCourant(), 0.001);

        // hors échéance, une dépense de la sous-catégorie ne consomme pas la réserve
        suivant.getListeOperations().add(ligne("A", -350D, OperationEtatEnum.REALISEE, false));
        budgetService.recalculSoldes(suivant);
        assertEquals(300D, reserve.getReserve().getRestant());
        assertEquals(ReserveAlerteEnum.AUCUNE, reserve.getReserve().getAlerte());
    }

    @Test
    void moisSuivant_reserveAnnuelleAEcheance_redevientPrevue() {
        BudgetMensuel suivant = ouvrirMoisSuivant(reservePeriodique(OperationPeriodiciteEnum.ANNUELLE, 1, OperationEtatEnum.PLANIFIEE));
        budgetService.recalculSoldes(suivant);

        assertEquals(1, suivant.getListeOperations().size());
        LigneOperation reserve = suivant.getListeOperations().getFirst();
        assertEquals(OperationEtatEnum.PREVUE, reserve.getEtat());
        assertEquals(12, reserve.getMensualite().getProchaineEcheance());
        assertEquals(300D, reserve.getReserve().getRestant());
        assertEquals(suivant.getSoldes().getSoldeAtFinMoisPrecedent() - 300D, suivant.getSoldes().getSoldeAtFinMoisCourant(), 0.001);
    }

    @Test
    void reservePlanifiee_modificationAcceptee_seulementSiPeriodique() {
        BudgetMensuel budget = budget();
        ssCategorieAutorisee(true);
        budget.getListeOperations().add(reservePeriodique(OperationPeriodiciteEnum.ANNUELLE, 11, OperationEtatEnum.PLANIFIEE));

        BudgetMensuel maj = budgetService.addOrUpdateOperationInBudget(budget.getId(),
                reservePeriodique(OperationPeriodiciteEnum.ANNUELLE, 11, OperationEtatEnum.PLANIFIEE), "u").await().indefinitely();
        assertEquals(OperationEtatEnum.PLANIFIEE, maj.getListeOperations().getFirst().getEtat());

        for (LigneOperation refusee : List.of(
                ligne("R", -300D, OperationEtatEnum.PLANIFIEE, true),
                reservePeriodique(OperationPeriodiciteEnum.MENSUELLE, 1, OperationEtatEnum.PLANIFIEE))) {
            CompletionException e = assertThrows(CompletionException.class,
                    () -> budgetService.addOrUpdateOperationInBudget(budget.getId(), refusee, "u").await().indefinitely());
            assertInstanceOf(BadParametersException.class, e.getCause());
        }
    }

    @Test
    void operationNormale_inchangee_sansReserve() {
        BudgetMensuel budget = budget();
        BudgetMensuel resultat = budgetService.createOperationInBudget(budget.getId(), ligne("A", -50D, OperationEtatEnum.PREVUE, false), "u").await().indefinitely();
        assertNull(resultat.getListeOperations().getFirst().getReserve());
        assertEquals(Month.JANUARY, resultat.getMois());
    }
}
