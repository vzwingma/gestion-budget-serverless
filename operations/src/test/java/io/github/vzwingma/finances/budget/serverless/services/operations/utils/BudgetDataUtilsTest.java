package io.github.vzwingma.finances.budget.serverless.services.operations.utils;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.BudgetMensuel;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationEtatEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationPeriodiciteEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationStatutEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.MockDataCategories;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.MockDataOperations;
import io.github.vzwingma.finances.budget.services.communs.data.abstrait.AbstractCategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.github.vzwingma.finances.budget.services.communs.data.model.SsCategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.BudgetNotFoundException;
import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperationTypeEnum;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BudgetDataUtilsTest {

    /**
     * AP008 TA.2 : {@code isSsCategorieRemboursable} tolère une sous-catégorie ou un id absent (false, pas de NPE).
     */
    @Test
    void testIsSsCategorieRemboursable() {
        assertFalse(BudgetDataUtils.isSsCategorieRemboursable(null), "Sous-catégorie null -> false");

        LigneOperation.SsCategorie sansId = new LigneOperation.SsCategorie();
        assertFalse(BudgetDataUtils.isSsCategorieRemboursable(sansId), "Id null -> false");

        LigneOperation.SsCategorie remboursable = new LigneOperation.SsCategorie();
        remboursable.setId(io.github.vzwingma.finances.budget.serverless.services.operations.business.model.IdsCategoriesEnum.SS_CAT_FRAIS_REMBOURSABLE_SANTE_PHARMACIE.getId());
        assertTrue(BudgetDataUtils.isSsCategorieRemboursable(remboursable), "Id remboursable -> true");

        LigneOperation.SsCategorie nonRemboursable = new LigneOperation.SsCategorie();
        nonRemboursable.setId("b4827cca-bbb4-43af-89e1-4f2ced806343");
        assertFalse(BudgetDataUtils.isSsCategorieRemboursable(nonRemboursable), "Id non remboursable -> false");
    }

    @Test
    void testResoudreIdCreation() {
        String valide = "7f1c2a3e-1b2c-4d5e-8f90-a1b2c3d4e5f6";
        assertEquals(valide, BudgetDataUtils.resoudreIdCreation(valide, List.of()));
        assertEquals(valide, BudgetDataUtils.resoudreIdCreation(valide.toUpperCase(), List.of("autre")));

        for (String invalide : new String[]{null, "", "abc", "7f1c2a3e-1b2c-4d5e-8f90-a1b2c3d4e5f6'; drop", "../../x"}) {
            String genere = BudgetDataUtils.resoudreIdCreation(invalide, List.of());
            assertNotEquals(invalide, genere);
            assertEquals(genere, java.util.UUID.fromString(genere).toString());
        }
        String regenere = BudgetDataUtils.resoudreIdCreation(valide, List.of(valide));
        assertNotEquals(valide, regenere);
        assertNotEquals(valide.toUpperCase(), BudgetDataUtils.resoudreIdCreation("invalide", List.of(valide.toUpperCase())));
    }

    /**
     * Horloge fixe (ADR-004) pour rendre déterministe le clonage des opérations (dateMaj) — vigilance
     * particulière {@code cloneOperationToMoisSuivant}/{@code cloneOperationPeriodiqueToMoisSuivant}
     * (voir .claude/CLAUDE.md) : la migration Clock ne doit pas changer le comportement métier du clonage.
     */
    private static final Instant INSTANT_FIXE = Instant.parse("2026-07-10T10:15:30Z");
    private final Clock clockFixe = Clock.fixed(INSTANT_FIXE, ZoneOffset.UTC);

    @Test
    void testDoubleFromString() {
        assertNull(BudgetDataUtils.getValueFromString(null));
        assertNull(BudgetDataUtils.getValueFromString("123/0"));
        assertEquals(123.3D, BudgetDataUtils.getValueFromString("123.3"));
        assertEquals(123.3D, BudgetDataUtils.getValueFromString("123,3"));
        assertEquals(-123.3D, BudgetDataUtils.getValueFromString("-123,3"));
    }


    @Test
    void testMaxDateOperations() {

        LocalDate c = LocalDate.now();
        LigneOperation depense1 = new LigneOperation();
        depense1.setId("Op1");
        depense1.setAutresInfos(new LigneOperation.AddInfos());
        depense1.getAutresInfos().setDateOperation(c);

        LigneOperation depense2 = new LigneOperation();
        depense2.setId("Op2");
        c = c.withDayOfMonth(28);
        depense2.setAutresInfos(new LigneOperation.AddInfos());
        depense2.getAutresInfos().setDateOperation(c);

        LigneOperation depense3 = new LigneOperation();
        depense3.setId("Op3");
        LocalDate c3 = LocalDate.now().withDayOfMonth(12).withMonth(10).withYear(2050);
        depense3.setAutresInfos(new LigneOperation.AddInfos());
        depense3.getAutresInfos().setDateOperation(c3);

        List<LigneOperation> depenses = new ArrayList<>(Arrays.asList(depense1, depense2, depense3));
        LocalDate cd = BudgetDataUtils.getMaxDateListeOperations(depenses);

        assertEquals(Month.OCTOBER, cd.getMonth());
    }


    @Test
    void getBudgetId() {
        CompteBancaire c1 = new CompteBancaire();
        c1.setId("ING");
        assertEquals("ING_2018_01", BudgetMensuel.getBudgetId(c1.getId(), Month.JANUARY, 2018));
    }


    @Test
    void getAnneeFromBudgetId() throws BudgetNotFoundException {
        String id1 = "ING_2018_01";

        assertEquals(Integer.valueOf(2018), BudgetDataUtils.getAnneeFromBudgetId(id1));
        assertEquals(Month.JANUARY, BudgetDataUtils.getMoisFromBudgetId(id1));
        assertEquals("ING", BudgetDataUtils.getCompteFromBudgetId(id1));

        String id2 = "ingdirectV_2018_08";

        assertEquals(Integer.valueOf(2018), BudgetDataUtils.getAnneeFromBudgetId(id2));
        assertEquals(Month.AUGUST, BudgetDataUtils.getMoisFromBudgetId(id2));
        assertEquals("ingdirectV", BudgetDataUtils.getCompteFromBudgetId(id2));
    }


    @Test
    void getCompteFromBudgetId_compteAvecUnderscore() throws BudgetNotFoundException {
        assertEquals("a_1", BudgetDataUtils.getCompteFromBudgetId("a_1_2026_05"));
        assertEquals(Integer.valueOf(2026), BudgetDataUtils.getAnneeFromBudgetId("a_1_2026_05"));
        assertEquals(Month.MAY, BudgetDataUtils.getMoisFromBudgetId("a_1_2026_05"));
        assertEquals("a_b_c", BudgetDataUtils.getCompteFromBudgetId("a_b_c_2018_12"));
        assertEquals(Month.DECEMBER, BudgetDataUtils.getMoisFromBudgetId("a_b_c_2018_12"));
    }

    @Test
    void getFromBudgetId_idNull() throws BudgetNotFoundException {
        assertNull(BudgetDataUtils.getCompteFromBudgetId(null));
        assertNull(BudgetDataUtils.getAnneeFromBudgetId(null));
        assertNull(BudgetDataUtils.getMoisFromBudgetId(null));
    }

    @Test
    void getFromBudgetId_idMalFormeLeveException() {
        for (String id : new String[]{"sansunderscore", "ING_2018", "ING_20_01", "_2018_01", "ING_aaaa_01", ""}) {
            assertThrows(BudgetNotFoundException.class, () -> BudgetDataUtils.getCompteFromBudgetId(id), id);
            assertThrows(BudgetNotFoundException.class, () -> BudgetDataUtils.getAnneeFromBudgetId(id), id);
            assertThrows(BudgetNotFoundException.class, () -> BudgetDataUtils.getMoisFromBudgetId(id), id);
        }
    }


    @Test
    void getMoisFromBudgetId_moisInvalide() {
        assertThrows(BudgetNotFoundException.class, () -> BudgetDataUtils.getMoisFromBudgetId("ING_2018_13"));
    }

    @Test
    void testGetCategorie() {


        List<CategorieOperations> categoriesFromDB = new ArrayList<>();
        CategorieOperations catAlimentation = new CategorieOperations();
        catAlimentation.setId("8f1614c9-503c-4e7d-8cb5-0c9a9218b84a");
        catAlimentation.setActif(true);
        catAlimentation.setLibelle("Alimentation");


        SsCategorieOperations ssCatCourse = new SsCategorieOperations();
        ssCatCourse.setActif(true);
        ssCatCourse.setId("467496e4-9059-4b9b-8773-21f230c8c5c6");
        ssCatCourse.setLibelle("Courses");
        ssCatCourse.setCategorieParente(new SsCategorieOperations.CategorieParente(catAlimentation.getId(), catAlimentation.getLibelle()));
        catAlimentation.setListeSSCategories(new HashSet<>());
        catAlimentation.getListeSSCategories().add(ssCatCourse);
        categoriesFromDB.add(catAlimentation);


        AbstractCategorieOperations cat = MockDataCategories.getCategorieById("8f1614c9-503c-4e7d-8cb5-0c9a9218b84a", categoriesFromDB);
        assertNotNull(cat);

        AbstractCategorieOperations ssCat = MockDataCategories.getCategorieById("467496e4-9059-4b9b-8773-21f230c8c5c6", categoriesFromDB);
        assertNotNull(ssCat);
        assertInstanceOf(SsCategorieOperations.class, ssCat);
        assertNotNull(((SsCategorieOperations)ssCat).getCategorieParente());
        assertEquals("8f1614c9-503c-4e7d-8cb5-0c9a9218b84a", ((SsCategorieOperations)ssCat).getCategorieParente().getId());
    }


    @Test
    void testDeleteTagFromString() {
        assertNull(BudgetDataUtils.deleteTagFromString(null));

        assertEquals("Libellé Opération", BudgetDataUtils.deleteTagFromString("Libellé Opération"));


        assertEquals("Libellé Opération", BudgetDataUtils.deleteTagFromString("[Virement depuis @utre Compte] Libellé Opération"));
        assertEquals("Libellé Opération", BudgetDataUtils.deleteTagFromString("[En Retard] Libellé Opération"));
        assertEquals("Libellé Opération", BudgetDataUtils.deleteTagFromString("[En Retard][Virement depuis @utre Compte] Libellé Opération"));
    }

    @Test
    void testGetCategorieById() {

        List<CategorieOperations> categoriesFromDB = new ArrayList<>();

        for (int i = 0; i < 9; i++) {

            CategorieOperations cat = new CategorieOperations();
            cat.setId("ID" + i);
            cat.setActif(true);
            cat.setLibelle("CAT" + i);

            for (int j = 0; j < 9; j++) {
                SsCategorieOperations ssCat = new SsCategorieOperations();
                ssCat.setActif(true);
                ssCat.setId("ID" + i + j);
                ssCat.setLibelle("SSCAT" + j);
                ssCat.setCategorieParente(new SsCategorieOperations.CategorieParente(cat.getId(), cat.getLibelle()));
                cat.setListeSSCategories(new HashSet<>());
                cat.getListeSSCategories().add(ssCat);


            }
            categoriesFromDB.add(cat);
        }

        AbstractCategorieOperations cat = MockDataCategories.getCategorieById("ID8", categoriesFromDB);
        assertNotNull(cat);

        AbstractCategorieOperations ssCat = MockDataCategories.getCategorieById("ID88", categoriesFromDB);
        assertNotNull(ssCat);
        assertInstanceOf(SsCategorieOperations.class, ssCat);

        assertNotNull(((SsCategorieOperations)ssCat).getCategorieParente());
        assertEquals("ID8", ((SsCategorieOperations)ssCat).getCategorieParente().getId());
    }


    @Test
    void testCloneLigneOperation() {
        LigneOperation source = MockDataOperations.getOperationPrelevement();
        source.getSsCategorie().setType(CategorieOperationTypeEnum.ESSENTIEL);

        LigneOperation clone = BudgetDataUtils.cloneOperationToMoisSuivant(source);
        assertNotNull(clone);
        assertNotEquals(MockDataOperations.getOperationPrelevement().getId(), clone.getId());
        assertNotNull(clone.getAutresInfos());
        assertNull(clone.getMensualite());
        assertNotNull(clone.getSsCategorie());
        // #146 : le type de catégorie doit être recopié
        assertEquals(CategorieOperationTypeEnum.ESSENTIEL, clone.getSsCategorie().getType());
    }


    /**
     * Vérifie que le clonage horodate le clone avec l'horloge applicative (ADR-004) — comportement
     * identique avant/après migration Clock : seule la source du "maintenant" change, pas la logique.
     */
    @Test
    void testCloneLigneOperationAvecClockFixeDeterministe() {
        LigneOperation source = MockDataOperations.getOperationPrelevement();

        LigneOperation clone = BudgetDataUtils.cloneOperationToMoisSuivant(source, clockFixe);

        assertNotNull(clone);
        assertNotNull(clone.getAutresInfos());
        assertEquals(LocalDateTime.ofInstant(INSTANT_FIXE, ZoneOffset.UTC), clone.getAutresInfos().getDateMaj());
    }


    /**
     * Preuve explicite (au-delà des tests à horloge fixe unique ci-dessus) que la date de clonage
     * dépend réellement de l'horloge injectée, et non d'une valeur système figée en dur : deux
     * {@code Clock.fixed} distincts, à des dates très éloignées l'une de l'autre, doivent produire
     * deux {@code dateMaj} distinctes correspondant chacune à leur propre horloge. Sans cette preuve,
     * un bug qui ignorerait le paramètre {@code clock} (ex. retour accidentel à {@code Clock.systemUTC()}
     * en dur) resterait indétectable par les tests à instant fixe unique déjà présents.
     */
    @Test
    void testCloneLigneOperationDateMajDependDuClockInjecteEtNonDuneValeurFigee() {
        LigneOperation source = MockDataOperations.getOperationPrelevement();

        Instant instantA = Instant.parse("2024-01-01T00:00:00Z");
        Instant instantB = Instant.parse("2030-12-31T23:59:59Z");
        Clock clockA = Clock.fixed(instantA, ZoneOffset.UTC);
        Clock clockB = Clock.fixed(instantB, ZoneOffset.UTC);

        LigneOperation cloneA = BudgetDataUtils.cloneOperationToMoisSuivant(source, clockA);
        LigneOperation cloneB = BudgetDataUtils.cloneOperationToMoisSuivant(source, clockB);

        assertEquals(LocalDateTime.ofInstant(instantA, ZoneOffset.UTC), cloneA.getAutresInfos().getDateMaj());
        assertEquals(LocalDateTime.ofInstant(instantB, ZoneOffset.UTC), cloneB.getAutresInfos().getDateMaj());
        assertNotEquals(cloneA.getAutresInfos().getDateMaj(), cloneB.getAutresInfos().getDateMaj());
    }


    @Test
    void testClonePeriodiqueLigneOperationNonPeriodique() {
        LigneOperation source = MockDataOperations.getOperationPrelevement();
        source.getSsCategorie().setType(CategorieOperationTypeEnum.ECONOMIES);

        List<LigneOperation> clones = BudgetDataUtils.cloneOperationPeriodiqueToMoisSuivant(source, Month.JANUARY, 2010);
        assertNotNull(clones);
        assertEquals(1, clones.size());

        LigneOperation clone = clones.getFirst();
        assertNotNull(clone);
        assertNotNull(clone.getAutresInfos());
        assertNull(clone.getMensualite());
        assertNotNull(clone.getSsCategorie());
        // #146 : le type de catégorie doit être recopié via l'opération périodique
        assertEquals(CategorieOperationTypeEnum.ECONOMIES, clone.getSsCategorie().getType());
    }


    /**
     * Vérifie que le clonage périodique horodate le clone avec l'horloge applicative (ADR-004) — comportement
     * de clonage inchangé (mêmes assertions métier que {@code testClonePeriodiqueLigneOperationNonPeriodique}),
     * seule la source du "maintenant" est déterministe ici.
     */
    @Test
    void testClonePeriodiqueLigneOperationAvecClockFixeDeterministe() {
        LigneOperation source = MockDataOperations.getOperationPrelevement();
        source.getSsCategorie().setType(CategorieOperationTypeEnum.ECONOMIES);

        List<LigneOperation> clones = BudgetDataUtils.cloneOperationPeriodiqueToMoisSuivant(source, Month.JANUARY, 2010, clockFixe);
        assertNotNull(clones);
        assertEquals(1, clones.size());

        LigneOperation clone = clones.getFirst();
        assertNotNull(clone);
        assertNotNull(clone.getAutresInfos());
        assertNull(clone.getMensualite());
        assertNotNull(clone.getSsCategorie());
        assertEquals(CategorieOperationTypeEnum.ECONOMIES, clone.getSsCategorie().getType());
        assertEquals(LocalDateTime.ofInstant(INSTANT_FIXE, ZoneOffset.UTC), clone.getAutresInfos().getDateMaj());
    }


    @Test
    void testClonePeriodiqueLigneOperationPeriodiqueReportee() {

        LigneOperation operationMensuelle = MockDataOperations.getOperationMensuelleRealisee();
        operationMensuelle.getMensualite().setProchaineEcheance(1);
        operationMensuelle.setEtat(OperationEtatEnum.REPORTEE);

        List<LigneOperation> clones = BudgetDataUtils.cloneOperationPeriodiqueToMoisSuivant(operationMensuelle, Month.JANUARY, 2010, clockFixe);
        assertNotNull(clones);
        assertEquals(2, clones.size());

        LigneOperation opPrec = clones.getFirst();
        assertNotNull(opPrec);
        assertEquals(OperationEtatEnum.PREVUE, opPrec.getEtat());
        assertNotNull(opPrec.getAutresInfos());
        assertEquals(OperationPeriodiciteEnum.PONCTUELLE, opPrec.getMensualite().getPeriode());
        assertEquals(-1, opPrec.getMensualite().getProchaineEcheance());
        assertNull(opPrec.getMensualite().getDateFin());
        // Horodatage déterministe (ADR-004) : chemin cloneOperationAEcheanceReportee (clone en retard)
        assertEquals(LocalDateTime.ofInstant(INSTANT_FIXE, ZoneOffset.UTC), opPrec.getAutresInfos().getDateMaj());

        LigneOperation clone = clones.get(1);
        assertNotNull(clone);
        assertEquals(OperationEtatEnum.PREVUE, clone.getEtat());
        assertNotNull(clone.getAutresInfos());
        assertNotNull(clone.getMensualite());
        // Horodatage déterministe (ADR-004) : clone périodique principal
        assertEquals(LocalDateTime.ofInstant(INSTANT_FIXE, ZoneOffset.UTC), clone.getAutresInfos().getDateMaj());
    }


    @Test
    void testClonePeriodiqueLigneOperationPeriodiqueEnRetard() {

        LigneOperation operationMensuelle = MockDataOperations.getOperationMensuelleRealisee();
        operationMensuelle.getMensualite().setProchaineEcheance(1);
        operationMensuelle.setEtat(OperationEtatEnum.REPORTEE);

        List<LigneOperation> clones = BudgetDataUtils.cloneOperationPeriodiqueToMoisSuivant(operationMensuelle, Month.JANUARY, 2010);
        assertNotNull(clones);
        assertEquals(2, clones.size());

        LigneOperation opPrec = clones.getFirst();
        assertNotNull(opPrec);
        assertEquals(OperationEtatEnum.PREVUE, opPrec.getEtat());
        assertNotNull(opPrec.getAutresInfos());
        assertEquals(OperationPeriodiciteEnum.PONCTUELLE, opPrec.getMensualite().getPeriode());
        assertEquals(-1, opPrec.getMensualite().getProchaineEcheance());
        assertNull(opPrec.getMensualite().getDateFin());
        assertEquals(OperationStatutEnum.EN_RETARD, opPrec.getStatuts().getFirst());
    }


    @Test
    void testClonePeriodiqueLigneOperationPeriodiqueEnRetardAEcheance() {

        LigneOperation operationMensuelle = MockDataOperations.getOperationMensuelleRealisee();
        operationMensuelle.getMensualite().setProchaineEcheance(1);
        LocalDate dateFinMinusOneMonth = operationMensuelle.getMensualite().getDateFin().minusMonths(1);
        operationMensuelle.getMensualite().setDateFin(dateFinMinusOneMonth);
        operationMensuelle.setEtat(OperationEtatEnum.REPORTEE);

        List<LigneOperation> clones = BudgetDataUtils.cloneOperationPeriodiqueToMoisSuivant(operationMensuelle, Month.JANUARY, 2010);
        assertNotNull(clones);
        assertEquals(2, clones.size());

        LigneOperation opPrec = clones.getFirst();
        assertNotNull(opPrec);
        assertEquals(OperationEtatEnum.PREVUE, opPrec.getEtat());
        assertNotNull(opPrec.getAutresInfos());
        assertEquals(OperationPeriodiciteEnum.PONCTUELLE, opPrec.getMensualite().getPeriode());
        assertEquals(-1, opPrec.getMensualite().getProchaineEcheance());
        assertNull(opPrec.getMensualite().getDateFin());
        assertEquals(OperationStatutEnum.EN_RETARD, opPrec.getStatuts().getFirst());
    }



    @Test
    void testClonePeriodiqueLigneOperationPeriodiqueRealisee() {

        LigneOperation operationMensuelle = MockDataOperations.getOperationMensuelleRealisee();
        operationMensuelle.getMensualite().setProchaineEcheance(0);
        operationMensuelle.setEtat(OperationEtatEnum.REALISEE);

        List<LigneOperation> clones = BudgetDataUtils.cloneOperationPeriodiqueToMoisSuivant(operationMensuelle, Month.JANUARY, 2010);
        assertNotNull(clones);
        assertEquals(1, clones.size());

        LigneOperation clone = clones.getFirst();
        assertNotNull(clone);
        assertEquals(OperationEtatEnum.PREVUE, clone.getEtat());
        assertNotNull(clone.getAutresInfos());
        assertNotNull(clone.getMensualite());
    }



    @Test
    void testClonePeriodiqueLigneOperationPeriodiqueDerniereEcheance() {

        LigneOperation operationMensuelle = MockDataOperations.getOperationMensuelleAEcheance();
        operationMensuelle.getMensualite().setProchaineEcheance(0);
        operationMensuelle.setEtat(OperationEtatEnum.REALISEE);

        LocalDate dateFin = LocalDate.now();
        List<LigneOperation> clones = BudgetDataUtils.cloneOperationPeriodiqueToMoisSuivant(operationMensuelle, dateFin.getMonth(), dateFin.getYear());
        assertNotNull(clones);
        assertEquals(1, clones.size());

        LigneOperation clone = clones.getFirst();
        assertNotNull(clone);
        assertEquals(OperationEtatEnum.PREVUE, clone.getEtat());
        assertNotNull(clone.getAutresInfos());
        assertNotNull(clone.getMensualite());
        assertEquals(OperationStatutEnum.DERNIERE_ECHEANCE, clone.getStatuts().getFirst());
    }




    @Test
    void testClonePeriodiqueLigneOperationPeriodiqueEcheanceDepassee() {

        LigneOperation operationMensuelle = MockDataOperations.getOperationMensuelleAEcheance();
        operationMensuelle.getMensualite().setProchaineEcheance(0);
        LocalDate dateFinMinusOneMonth = operationMensuelle.getMensualite().getDateFin().minusMonths(1);
        operationMensuelle.getMensualite().setDateFin(dateFinMinusOneMonth);
        operationMensuelle.setEtat(OperationEtatEnum.REALISEE);

        LocalDate dateFin = LocalDate.now();
        List<LigneOperation> clones = BudgetDataUtils.cloneOperationPeriodiqueToMoisSuivant(operationMensuelle, dateFin.getMonth(), dateFin.getYear());
        assertNotNull(clones);
        assertEquals(0, clones.size());
    }

}
