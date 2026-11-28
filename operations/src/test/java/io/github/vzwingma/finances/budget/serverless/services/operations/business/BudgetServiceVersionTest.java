package io.github.vzwingma.finances.budget.serverless.services.operations.business;

import com.mongodb.MongoTimeoutException;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.BudgetMensuel;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationEtatEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IOperationsRepository;
import io.github.vzwingma.finances.budget.serverless.services.operations.spi.IComptesServiceProvider;
import io.github.vzwingma.finances.budget.serverless.services.operations.spi.IParametragesServiceProvider;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.MockDataBudgets;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.MockDataOperations;
import io.github.vzwingma.finances.budget.serverless.services.operations.utils.BudgetDataUtils;
import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.BudgetNotFoundException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.ConflictException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DonneeCorrompueException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.ModificationConcurrenteException;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.Month;
import java.time.ZoneOffset;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AP004 T4.2-V (T4.3, ADR-011) : relance bornée du cas d'usage complet sur conflit de version, {@code ConflitNonRelancable} du virement,
 * et écriture conditionnelle d'un GET ({@code sauvegardeSiNecessaire} : report M-1, nouveau budget, budget inactif, premier mois,
 * conflit servi par relecture). Dépôt, comptes et paramétrages mockés ; {@link OperationsService} réel.
 *
 * @author QALvin
 */
class BudgetServiceVersionTest {

    private BudgetService budgetService;
    private IOperationsRepository repository;
    private IComptesServiceProvider comptes;

    private final Clock clockFixe = Clock.fixed(Instant.parse("2026-07-10T10:15:30Z"), ZoneOffset.UTC);

    @BeforeEach
    void setup() {
        repository = mock(IOperationsRepository.class);
        comptes = mock(IComptesServiceProvider.class);

        OperationsService operationsService = spy(new OperationsService());
        operationsService.setDataOperationsProvider(repository);
        operationsService.setClock(clockFixe);

        budgetService = spy(new BudgetService());
        budgetService.setDataOperationsProvider(repository);
        budgetService.setComptesService(comptes);
        budgetService.setOperationsAppProvider(operationsService);
        budgetService.setParametragesService(mock(IParametragesServiceProvider.class));
        budgetService.setClock(clockFixe);

        when(comptes.getCompteById("C1")).thenReturn(Uni.createFrom().item(MockDataBudgets.getCompteC1()));
        when(comptes.getCompteById("C2")).thenReturn(Uni.createFrom().item(MockDataBudgets.getCompteC2()));
        when(repository.compenseOperation(any(), any(), any(), anyInt())).thenReturn(Uni.createFrom().voidItem());
    }

    private static Throwable erreur(Uni<?> uni) {
        Throwable erreur = assertThrows(Throwable.class, () -> uni.await().indefinitely());
        return erreur instanceof CompletionException && erreur.getCause() != null ? erreur.getCause() : erreur;
    }

    private static LigneOperation operation(String id) {
        LigneOperation operation = MockDataOperations.getOperationPrelevement();
        operation.setId(id);
        return operation;
    }

    private static String idBudgetC1() {
        return MockDataBudgets.getBudgetActifCompteC1et1operationPrevue().getId();
    }

    /** Chaque lecture renvoie un budget frais (comme une relecture en base) */
    private void relecturesFraiches() {
        when(repository.chargeBudgetMensuel(idBudgetC1())).thenAnswer(inv -> Uni.createFrom().item(MockDataBudgets.getBudgetActifCompteC1et1operationPrevue()));
    }

    /** Les {@code conflits} premières sauvegardes échouent en conflit de version, les suivantes réussissent */
    private AtomicInteger sauvegardesAvecConflits(int conflits) {
        AtomicInteger appels = new AtomicInteger();
        when(repository.sauvegardeBudgetMensuel(any(BudgetMensuel.class))).thenAnswer(inv -> appels.incrementAndGet() <= conflits
                ? Uni.createFrom().<BudgetMensuel>failure(new ModificationConcurrenteException())
                : Uni.createFrom().item(inv.<BudgetMensuel>getArgument(0)));
        return appels;
    }

    // ====== relance bornée : ajout / modification d'opération ======

    @Test
    void ajoutOperation_succesSansConflit_uneSeuleTentative() {
        relecturesFraiches();
        sauvegardesAvecConflits(0);

        budgetService.addOrUpdateOperationInBudget(idBudgetC1(), operation("op-neuve"), "user").await().indefinitely();

        verify(repository, times(1)).chargeBudgetMensuel(idBudgetC1());
        verify(repository, times(1)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void ajoutOperation_succesApresUnConflit_relecturePuisReecriture() {
        relecturesFraiches();
        sauvegardesAvecConflits(1);

        BudgetMensuel resultat = budgetService.addOrUpdateOperationInBudget(idBudgetC1(), operation("op-neuve"), "user").await().indefinitely();

        assertNotNull(resultat);
        assertTrue(resultat.getListeOperations().stream().anyMatch(op -> "op-neuve".equals(op.getId())), "l'opération est présente dans le budget écrit");
        // le cas d'usage complet est relancé : relecture comprise
        verify(repository, times(2)).chargeBudgetMensuel(idBudgetC1());
        verify(repository, times(2)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void ajoutOperation_succesApresDeuxConflits_deuxRelancesAutorisees() {
        relecturesFraiches();
        sauvegardesAvecConflits(2);

        budgetService.addOrUpdateOperationInBudget(idBudgetC1(), operation("op-neuve"), "user").await().indefinitely();

        assertEquals(BudgetService.MAX_RELANCES_CONFLIT, 2);
        verify(repository, times(3)).chargeBudgetMensuel(idBudgetC1());
        verify(repository, times(3)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void ajoutOperation_troisConflits_409_apresTroisTentativesExactement() {
        relecturesFraiches();
        sauvegardesAvecConflits(3);

        Throwable erreur = erreur(budgetService.addOrUpdateOperationInBudget(idBudgetC1(), operation("op-neuve"), "user"));

        assertInstanceOf(ModificationConcurrenteException.class, erreur, "409 après la tentative initiale + 2 relances");
        verify(repository, times(1 + BudgetService.MAX_RELANCES_CONFLIT)).chargeBudgetMensuel(idBudgetC1());
        verify(repository, times(1 + BudgetService.MAX_RELANCES_CONFLIT)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void ajoutOperation_conflitPersistant_neBouclePasALInfini() {
        relecturesFraiches();
        when(repository.sauvegardeBudgetMensuel(any(BudgetMensuel.class))).thenReturn(Uni.createFrom().failure(new ModificationConcurrenteException()));

        assertInstanceOf(ModificationConcurrenteException.class, erreur(budgetService.addOrUpdateOperationInBudget(idBudgetC1(), operation("op"), "user")));

        verify(repository, times(3)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void creationOperation_relanceSurBudgetFrais_idOperationConserve() {
        relecturesFraiches();
        sauvegardesAvecConflits(1);
        LigneOperation ligne = operation("7f1c2a3e-1b2c-4d5e-8f90-a1b2c3d4e5f6");

        BudgetMensuel resultat = budgetService.createOperationInBudget(idBudgetC1(), ligne, "user").await().indefinitely();

        assertEquals(1, resultat.getListeOperations().stream().filter(op -> ligne.getId().equals(op.getId())).count(), "pas de doublon après relance");
    }

    @Test
    void conflitDoublonId_conflictException_nEstJamaisRelance() {
        relecturesFraiches();
        ConflictException doublon = new ConflictException("doublon d'identifiant d'opération");
        when(repository.sauvegardeBudgetMensuel(any(BudgetMensuel.class))).thenReturn(Uni.createFrom().failure(doublon));

        Throwable erreur = erreur(budgetService.addOrUpdateOperationInBudget(idBudgetC1(), operation("op"), "user"));

        assertSame(doublon, erreur);
        assertFalse(erreur instanceof ModificationConcurrenteException);
        verify(repository, times(1)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
        verify(repository, times(1)).chargeBudgetMensuel(idBudgetC1());
    }

    @Test
    void erreurTechnique_nEstJamaisRelancee() {
        relecturesFraiches();
        MongoTimeoutException timeout = new MongoTimeoutException("timeout");
        when(repository.sauvegardeBudgetMensuel(any(BudgetMensuel.class))).thenReturn(Uni.createFrom().failure(timeout));

        assertSame(timeout, erreur(budgetService.addOrUpdateOperationInBudget(idBudgetC1(), operation("op"), "user")));

        verify(repository, times(1)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    // ====== relance bornée : autres cas d'usage d'écriture ======

    @Test
    void suppressionOperation_conflitPuisSucces_relue() {
        relecturesFraiches();
        sauvegardesAvecConflits(1);
        String idOperation = MockDataOperations.getOperationPrelevement().getId();

        BudgetMensuel resultat = budgetService.deleteOperationInBudget(idBudgetC1(), idOperation).await().indefinitely();

        assertTrue(resultat.getListeOperations().stream().noneMatch(op -> idOperation.equals(op.getId())));
        verify(repository, times(2)).chargeBudgetMensuel(idBudgetC1());
        verify(repository, times(2)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void changementEtatBudget_conflitPuisSucces_relue() {
        relecturesFraiches();
        sauvegardesAvecConflits(1);

        BudgetMensuel resultat = budgetService.setBudgetActif(idBudgetC1(), false).await().indefinitely();

        assertFalse(resultat.isActif());
        verify(repository, times(2)).chargeBudgetMensuel(idBudgetC1());
        verify(repository, times(2)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void changementEtatBudget_troisConflits_409() {
        relecturesFraiches();
        sauvegardesAvecConflits(10);

        assertInstanceOf(ModificationConcurrenteException.class, erreur(budgetService.setBudgetActif(idBudgetC1(), false)));
        verify(repository, times(3)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void reinitialisationBudget_conflitPuisSucces_versionRelueReportee() {
        BudgetMensuel existant = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        existant.setVersion(4L);
        existant.setNewBudget(false);
        when(repository.chargeBudgetMensuel(idBudgetC1())).thenAnswer(inv -> Uni.createFrom().item(existant));
        when(repository.chargeDernierBudgetAvant(anyString(), any(Month.class), anyInt())).thenReturn(Uni.createFrom().nullItem());
        AtomicInteger appels = sauvegardesAvecConflits(1);

        BudgetMensuel resultat = budgetService.reinitialiserBudgetMensuel(idBudgetC1()).await().indefinitely();

        assertEquals(2, appels.get());
        assertEquals(4L, resultat.getVersion(), "le budget réinitialisé reprend la version relue (écriture conditionnelle)");
        assertFalse(resultat.isNewBudget(), "une réinitialisation remplace le budget existant, elle ne le crée pas");
    }

    // ====== virement : ConflitNonRelancable ======

    private LigneOperation virement(String id) {
        LigneOperation operation = MockDataOperations.getOperationIntercompte();
        operation.setId(id);
        operation.setEtat(OperationEtatEnum.PREVUE);
        return operation;
    }

    private BudgetMensuel budgetSource;
    private BudgetMensuel budgetDestination;

    private void preparerVirement() {
        budgetSource = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        budgetDestination = MockDataBudgets.getBudgetActifCompteC2et0operationPrevue();
        when(repository.chargeBudgetMensuel(budgetSource.getId())).thenReturn(Uni.createFrom().item(budgetSource));
        when(repository.chargeBudgetMensuel(any(CompteBancaire.class), eq(Month.JANUARY), eq(2022))).thenReturn(Uni.createFrom().item(budgetDestination));
        when(repository.chargeBudgetMensuel(any(CompteBancaire.class), eq(Month.DECEMBER), eq(2021)))
                .thenReturn(Uni.createFrom().item(MockDataBudgets.getBudgetPrecedentCompteC1()));
        when(repository.sauvegardeBudgetMensuel(any(BudgetMensuel.class))).thenAnswer(inv -> Uni.createFrom().item(inv.<BudgetMensuel>getArgument(0)));
    }

    @Test
    void virement_conflitSurLaCible_compensationReussie_casDUsageRelance() {
        preparerVirement();
        // Destination : chargement du mois (ok), écriture de l'opération (conflit), puis 2e tentative : ok, ok
        when(repository.sauvegardeBudgetMensuel(budgetDestination)).thenReturn(
                Uni.createFrom().item(budgetDestination),
                Uni.createFrom().failure(new ModificationConcurrenteException()),
                Uni.createFrom().item(budgetDestination),
                Uni.createFrom().item(budgetDestination));

        BudgetMensuel resultat = budgetService.createOperationsVirementInterne(budgetSource.getId(), virement("virement-1"), "C2", "user").await().indefinitely();

        assertSame(budgetSource, resultat);
        // La source compensée (retrait) puis ré-écrite à la 2e tentative : le virement n'est jamais en double
        verify(repository, times(1)).compenseOperation(any(BudgetMensuel.class), eq("virement-1"), any(), anyInt());
        verify(repository, times(2)).chargeBudgetMensuel(budgetSource.getId());
        assertEquals(1, budgetSource.getListeOperations().stream().filter(op -> "virement-1".equals(op.getId())).count());
    }

    @Test
    void virement_conflitSurLaCible_compensationEchouee_409SansRelance() {
        preparerVirement();
        when(repository.sauvegardeBudgetMensuel(budgetDestination)).thenReturn(
                Uni.createFrom().item(budgetDestination),
                Uni.createFrom().failure(new ModificationConcurrenteException()));
        when(repository.compenseOperation(any(), any(), any(), anyInt())).thenReturn(Uni.createFrom().failure(new MongoTimeoutException("compensation en panne")));

        Throwable erreur = erreur(budgetService.createOperationsVirementInterne(budgetSource.getId(), virement("virement-1"), "C2", "user"));

        // 409 pour l'appelant, mais le cas d'usage n'est PAS relancé : l'écriture source reste enregistrée, la rejouer la dupliquerait
        assertInstanceOf(ModificationConcurrenteException.class, erreur);
        assertEquals(ModificationConcurrenteException.MESSAGE, ((ModificationConcurrenteException) erreur).getLibelle());
        verify(repository, times(1)).chargeBudgetMensuel(budgetSource.getId());
        verify(repository, times(1)).sauvegardeBudgetMensuel(budgetSource);
        verify(repository, times(1)).compenseOperation(any(BudgetMensuel.class), eq("virement-1"), any(), anyInt());
    }

    @Test
    void virement_erreurTechniqueSurLaCible_compensationEchouee_erreurOriginalePropagee_sansRelance() {
        preparerVirement();
        MongoTimeoutException timeout = new MongoTimeoutException("cible indisponible");
        when(repository.sauvegardeBudgetMensuel(budgetDestination)).thenReturn(Uni.createFrom().item(budgetDestination), Uni.createFrom().failure(timeout));
        when(repository.compenseOperation(any(), any(), any(), anyInt())).thenReturn(Uni.createFrom().failure(new IllegalStateException("compensation")));

        assertSame(timeout, erreur(budgetService.createOperationsVirementInterne(budgetSource.getId(), virement("virement-1"), "C2", "user")));

        verify(repository, times(1)).chargeBudgetMensuel(budgetSource.getId());
    }

    @Test
    void virement_conflitPersistantSurLaCible_409ApresTroisTentatives_chaqueSourceCompensee() {
        preparerVirement();
        // Chargement du mois (ok) puis conflit à chaque écriture de l'opération : le report M-1 déjà appliqué n'est plus réécrit aux relances
        when(repository.sauvegardeBudgetMensuel(budgetDestination)).thenReturn(Uni.createFrom().item(budgetDestination),
                Uni.createFrom().failure(new ModificationConcurrenteException()));

        assertInstanceOf(ModificationConcurrenteException.class, erreur(budgetService.createOperationsVirementInterne(budgetSource.getId(), virement("virement-1"), "C2", "user")));

        verify(repository, times(3)).chargeBudgetMensuel(budgetSource.getId());
        verify(repository, times(3)).compenseOperation(any(BudgetMensuel.class), eq("virement-1"), any(), anyInt());
    }

    // ====== GET : écriture conditionnelle (sauvegardeSiNecessaire, décision Q-B) ======

    private BudgetMensuel budgetExistantJanvier(boolean actif, double soldeReporte) {
        BudgetMensuel budget = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        budget.setActif(actif);
        budget.getSoldes().setSoldeAtFinMoisPrecedent(soldeReporte);
        when(repository.chargeBudgetMensuel(any(CompteBancaire.class), eq(Month.JANUARY), eq(2022))).thenReturn(Uni.createFrom().item(budget));
        return budget;
    }

    /** Mois précédent sans opération (le calcul des soldes d'un budget initialisé ne dépend alors que des soldes reportés) */
    private static BudgetMensuel precedentSansOperations() {
        BudgetMensuel precedent = MockDataBudgets.getBudgetPrecedentCompteC1();
        precedent.getListeOperations().clear();
        BudgetDataUtils.razCalculs(precedent);
        return precedent;
    }

    private void moisPrecedentTermine(double soldeFinMois) {
        BudgetMensuel precedent = MockDataBudgets.getBudgetPrecedentCompteC1();
        precedent.getSoldes().setSoldeAtFinMoisCourant(soldeFinMois);
        when(repository.chargeBudgetMensuel(any(CompteBancaire.class), eq(Month.DECEMBER), eq(2021))).thenReturn(Uni.createFrom().item(precedent));
    }

    @Test
    void get_budgetExistantReportInchange_aucuneEcriture() {
        BudgetMensuel budget = budgetExistantJanvier(true, 1000D);
        moisPrecedentTermine(1000D);

        BudgetMensuel resultat = budgetService.getBudgetMensuel("C1", Month.JANUARY, 2022).await().indefinitely();

        assertSame(budget, resultat);
        verify(repository, never()).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void get_budgetExistantReportModifie_ecritureUnique() {
        BudgetMensuel budget = budgetExistantJanvier(true, 0D);
        moisPrecedentTermine(1000D);
        when(repository.sauvegardeBudgetMensuel(any(BudgetMensuel.class))).thenAnswer(inv -> Uni.createFrom().item(inv.<BudgetMensuel>getArgument(0)));

        BudgetMensuel resultat = budgetService.getBudgetMensuel("C1", Month.JANUARY, 2022).await().indefinitely();

        assertEquals(1000D, resultat.getSoldes().getSoldeAtFinMoisPrecedent());
        verify(repository, times(1)).sauvegardeBudgetMensuel(budget);
    }

    @Test
    void get_nouveauBudget_ecritureParInsertion() {
        when(repository.chargeBudgetMensuel(any(CompteBancaire.class), eq(Month.JANUARY), eq(2022))).thenReturn(Uni.createFrom().failure(new BudgetNotFoundException("absent")));
        when(repository.chargeDernierBudgetAvant(eq("C1"), eq(Month.DECEMBER), eq(2021))).thenReturn(Uni.createFrom().item(precedentSansOperations()));
        when(repository.sauvegardeBudgetMensuel(any(BudgetMensuel.class))).thenAnswer(inv -> Uni.createFrom().item(inv.<BudgetMensuel>getArgument(0)));

        BudgetMensuel resultat = budgetService.getBudgetMensuel("C1", Month.JANUARY, 2022).await().indefinitely();

        ArgumentCaptor<BudgetMensuel> ecrit = ArgumentCaptor.forClass(BudgetMensuel.class);
        verify(repository, times(1)).sauvegardeBudgetMensuel(ecrit.capture());
        assertSame(resultat, ecrit.getValue());
        assertTrue(ecrit.getValue().isNewBudget(), "un nouveau budget est sauvegardé en création (insertOne)");
        assertEquals(idBudgetC1(), ecrit.getValue().getId());
    }

    @Test
    void get_budgetInactif_aucuneEcriture_memeSiReportDiffere() {
        BudgetMensuel budget = budgetExistantJanvier(false, 0D);
        moisPrecedentTermine(1000D);

        BudgetMensuel resultat = budgetService.getBudgetMensuel("C1", Month.JANUARY, 2022).await().indefinitely();

        assertSame(budget, resultat);
        assertEquals(0D, resultat.getSoldes().getSoldeAtFinMoisPrecedent(), "un budget clos n'est pas recalculé");
        verify(repository, never()).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
        verify(repository, never()).chargeBudgetMensuel(any(CompteBancaire.class), eq(Month.DECEMBER), eq(2021));
    }

    @Test
    void get_premierMois_moisPrecedentAbsent_aucuneEcriture() {
        BudgetMensuel budget = budgetExistantJanvier(true, 0D);
        when(repository.chargeBudgetMensuel(any(CompteBancaire.class), eq(Month.DECEMBER), eq(2021))).thenReturn(Uni.createFrom().failure(new BudgetNotFoundException("M-1 absent")));

        BudgetMensuel resultat = budgetService.getBudgetMensuel("C1", Month.JANUARY, 2022).await().indefinitely();

        assertSame(budget, resultat);
        verify(repository, never()).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void get_conflitPendantLEcriture_budgetRelu_serviSansErreur() {
        budgetExistantJanvier(true, 0D);
        moisPrecedentTermine(1000D);
        BudgetMensuel stocke = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        stocke.setVersion(8L);
        stocke.getSoldes().setSoldeAtFinMoisPrecedent(1000D);
        when(repository.sauvegardeBudgetMensuel(any(BudgetMensuel.class))).thenReturn(Uni.createFrom().failure(new ModificationConcurrenteException()));
        when(repository.chargeBudgetMensuel(stocke.getId())).thenReturn(Uni.createFrom().item(stocke));

        BudgetMensuel resultat = budgetService.getBudgetMensuel("C1", Month.JANUARY, 2022).await().indefinitely();

        assertSame(stocke, resultat, "le budget écrit entre-temps par une autre requête est servi tel que stocké");
        verify(repository, times(1)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
        verify(repository, times(1)).chargeBudgetMensuel(stocke.getId());
    }

    @Test
    void get_creationConcurrente_insertDejaPresent_budgetRelu_serviSansErreur() {
        when(repository.chargeBudgetMensuel(any(CompteBancaire.class), eq(Month.JANUARY), eq(2022))).thenReturn(Uni.createFrom().failure(new BudgetNotFoundException("absent")));
        when(repository.chargeDernierBudgetAvant(eq("C1"), eq(Month.DECEMBER), eq(2021))).thenReturn(Uni.createFrom().item(precedentSansOperations()));
        BudgetMensuel cree = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        when(repository.sauvegardeBudgetMensuel(any(BudgetMensuel.class))).thenReturn(Uni.createFrom().failure(new ModificationConcurrenteException()));
        when(repository.chargeBudgetMensuel(idBudgetC1())).thenReturn(Uni.createFrom().item(cree));

        assertSame(cree, budgetService.getBudgetMensuel("C1", Month.JANUARY, 2022).await().indefinitely());
    }

    @Test
    void get_erreurTechniqueALEcriture_remontee_pasMaskeeParLaRelecture() {
        budgetExistantJanvier(true, 0D);
        moisPrecedentTermine(1000D);
        MongoTimeoutException timeout = new MongoTimeoutException("timeout");
        when(repository.sauvegardeBudgetMensuel(any(BudgetMensuel.class))).thenReturn(Uni.createFrom().failure(timeout));

        assertSame(timeout, erreur(budgetService.getBudgetMensuel("C1", Month.JANUARY, 2022)));
        verify(repository, never()).chargeBudgetMensuel(idBudgetC1());
    }

    // ====== GET : données corrompues (aucune écriture, 500) ======

    @Test
    void get_moisPrecedentSansSoldes_donneeCorrompue_aucuneEcriture() {
        budgetExistantJanvier(true, 0D);
        BudgetMensuel precedent = MockDataBudgets.getBudgetPrecedentCompteC1();
        precedent.setSoldes(null);
        when(repository.chargeBudgetMensuel(any(CompteBancaire.class), eq(Month.DECEMBER), eq(2021))).thenReturn(Uni.createFrom().item(precedent));

        assertInstanceOf(DonneeCorrompueException.class, erreur(budgetService.getBudgetMensuel("C1", Month.JANUARY, 2022)));
        verify(repository, never()).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void get_budgetSansSoldes_donneeCorrompue_aucuneEcriture() {
        BudgetMensuel budget = budgetExistantJanvier(true, 0D);
        budget.setSoldes(null);
        moisPrecedentTermine(1000D);

        assertInstanceOf(DonneeCorrompueException.class, erreur(budgetService.getBudgetMensuel("C1", Month.JANUARY, 2022)));
        verify(repository, never()).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    // ====== relance : variantes de cas d'usage ======

    @Test
    void reouvertureBudget_conflitPuisSucces_relue() {
        relecturesFraiches();
        sauvegardesAvecConflits(1);

        BudgetMensuel resultat = budgetService.setBudgetActif(idBudgetC1(), true).await().indefinitely();

        assertTrue(resultat.isActif());
        verify(repository, times(2)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }

    @Test
    void ajoutOperationSousCategorieSansType_typeParDefautEssentiel() {
        relecturesFraiches();
        sauvegardesAvecConflits(0);
        LigneOperation sansType = operation("op-sans-type");
        sansType.getSsCategorie().setType(null);

        budgetService.addOrUpdateOperationInBudget(idBudgetC1(), sansType, "user").await().indefinitely();

        // #125 : type de sous-catégorie par défaut ESSENTIEL
        assertEquals(io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperationTypeEnum.ESSENTIEL, sansType.getSsCategorie().getType());
        verify(repository, times(1)).sauvegardeBudgetMensuel(any(BudgetMensuel.class));
    }
}
