package io.github.vzwingma.finances.budget.serverless.services.operations.spi;

import com.mongodb.MongoClientSettings;
import com.mongodb.MongoException;
import com.mongodb.MongoTimeoutException;
import com.mongodb.MongoWriteException;
import com.mongodb.ServerAddress;
import com.mongodb.WriteError;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.result.InsertOneResult;
import com.mongodb.client.result.UpdateResult;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.BudgetMensuel;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LibelleBrutOperations;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.admin.LibelleAvantApres;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.MockDataBudgets;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.MockDataOperations;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.ConflictException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.ModificationConcurrenteException;
import io.quarkus.mongodb.panache.reactive.ReactivePanacheQuery;
import io.quarkus.mongodb.reactive.ReactiveMongoCollection;
import io.quarkus.panache.common.Sort;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import org.bson.BsonDocument;
import org.bson.Document;
import org.bson.codecs.configuration.CodecRegistries;
import org.bson.codecs.configuration.CodecRegistry;
import org.bson.codecs.pojo.PojoCodecProvider;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AP004 T4.2-V / T4.2-P (T4.3) : tests unitaires (sans Mongo ni Docker) du verrou optimiste de {@link OperationDatabaseAdaptor} :
 * {@code insertOne} / {@code replaceOne} conditionnels, détection de la clé dupliquée (E11000), filtre tolérant sur {@code version}
 * absente, {@code $inc} de la compensation, relance par budget de l'override des libellés, conversion des groupes de libellés.
 * Le comportement réel (index unique, filtre sur document réel, concurrence) est couvert par {@code BudgetVersionMongoTest} (CI).
 *
 * @author QALvin
 */
class OperationDatabaseAdaptorVersionTest {

    private OperationDatabaseAdaptor adaptor;
    private ReactiveMongoCollection<BudgetMensuel> collection;

    private final CodecRegistry registre = CodecRegistries.fromRegistries(
            MongoClientSettings.getDefaultCodecRegistry(),
            CodecRegistries.fromProviders(PojoCodecProvider.builder().automatic(true).build()));

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setup() {
        collection = mock(ReactiveMongoCollection.class);
        adaptor = spy(new OperationDatabaseAdaptor());
        doReturn(collection).when(adaptor).mongoCollection();
    }

    private String json(Bson bson) {
        return bson.toBsonDocument(BsonDocument.class, registre).toJson();
    }

    private static Throwable erreur(Uni<?> uni) {
        Throwable erreur = assertThrows(Throwable.class, () -> uni.await().indefinitely());
        return erreur instanceof CompletionException && erreur.getCause() != null ? erreur.getCause() : erreur;
    }

    private static MongoWriteException cleDupliquee() {
        return new MongoWriteException(new WriteError(11000, "E11000 duplicate key error collection: budgets index: _id_ dup key", new BsonDocument()), new ServerAddress());
    }

    private static UpdateResult correspondances(long matched) {
        return UpdateResult.acknowledged(matched, matched, null);
    }

    private static BudgetMensuel budgetExistant(long version) {
        BudgetMensuel budget = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        budget.setNewBudget(false);
        budget.setVersion(version);
        return budget;
    }

    // ====== insertOne : nouveau budget ======

    @Test
    void sauvegardeNouveauBudget_insertOne_versionZero_puisNEstPlusNouveau() {
        BudgetMensuel budget = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        budget.setNewBudget(true);
        budget.setVersion(99L);
        when(collection.insertOne(any(BudgetMensuel.class))).thenReturn(Uni.createFrom().item(mock(InsertOneResult.class)));

        BudgetMensuel resultat = adaptor.sauvegardeBudgetMensuel(budget).await().indefinitely();

        assertSame(budget, resultat);
        assertEquals(0L, resultat.getVersion(), "un nouveau budget démarre à la version 0");
        assertFalse(resultat.isNewBudget(), "après insertion le budget peut être sauvegardé de nouveau dans le même cas d'usage");
        verify(collection).insertOne(budget);
        verify(collection, never()).replaceOne(any(Bson.class), any(BudgetMensuel.class));
    }

    @Test
    void sauvegardeNouveauBudget_cleDupliqueeE11000_modificationConcurrente_budgetResteNouveau() {
        BudgetMensuel budget = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        budget.setNewBudget(true);
        when(collection.insertOne(any(BudgetMensuel.class))).thenReturn(Uni.createFrom().failure(cleDupliquee()));

        Throwable erreur = erreur(adaptor.sauvegardeBudgetMensuel(budget));

        assertInstanceOf(ModificationConcurrenteException.class, erreur);
        assertEquals(ModificationConcurrenteException.MESSAGE, ((ModificationConcurrenteException) erreur).getLibelle());
        assertTrue(budget.isNewBudget(), "l'insertion a échoué : le budget reste à créer");
    }

    @Test
    void sauvegardeNouveauBudget_cleDupliqueeSousFormeMongoException_modificationConcurrente() {
        BudgetMensuel budget = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        budget.setNewBudget(true);
        when(collection.insertOne(any(BudgetMensuel.class))).thenReturn(Uni.createFrom().failure(new MongoException(11000, "E11000 duplicate key")));

        assertInstanceOf(ModificationConcurrenteException.class, erreur(adaptor.sauvegardeBudgetMensuel(budget)));
    }

    @Test
    void sauvegardeNouveauBudget_autreErreurMongo_remonteTelleQuelle_pasUnConflit() {
        BudgetMensuel budget = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        budget.setNewBudget(true);
        MongoTimeoutException timeout = new MongoTimeoutException("timeout");
        when(collection.insertOne(any(BudgetMensuel.class))).thenReturn(Uni.createFrom().failure(timeout));

        assertSame(timeout, erreur(adaptor.sauvegardeBudgetMensuel(budget)));
    }

    // ====== isCleDupliquee ======

    @Test
    void isCleDupliquee_reconnaitLesDeuxFormesDeE11000() {
        assertTrue(OperationDatabaseAdaptor.isCleDupliquee(cleDupliquee()));
        assertTrue(OperationDatabaseAdaptor.isCleDupliquee(new MongoException(11000, "dup")));
        assertTrue(OperationDatabaseAdaptor.isCleDupliquee(new MongoException(11001, "dup")));
        assertTrue(OperationDatabaseAdaptor.isCleDupliquee(new MongoException(12582, "dup")));
    }

    @Test
    void isCleDupliquee_autresErreurs_faux() {
        assertFalse(OperationDatabaseAdaptor.isCleDupliquee(new MongoException(13, "unauthorized")));
        assertFalse(OperationDatabaseAdaptor.isCleDupliquee(new MongoWriteException(new WriteError(121, "validation", new BsonDocument()), new ServerAddress())));
        assertFalse(OperationDatabaseAdaptor.isCleDupliquee(new MongoTimeoutException("t")));
        assertFalse(OperationDatabaseAdaptor.isCleDupliquee(new IllegalStateException("11000")));
        assertFalse(OperationDatabaseAdaptor.isCleDupliquee(new ConflictException("doublon d'id d'opération")));
        assertFalse(OperationDatabaseAdaptor.isCleDupliquee(null));
    }

    // ====== replaceOne : budget existant ======

    @SuppressWarnings("unchecked")
    private Bson capturerFiltreRemplacement() {
        ArgumentCaptor<Bson> filtre = ArgumentCaptor.forClass(Bson.class);
        verify(collection, times(1)).replaceOne(filtre.capture(), any(BudgetMensuel.class));
        return filtre.getValue();
    }

    @Test
    void sauvegardeBudgetExistant_versionLue3_filtreSurVersion_incrementeA4() {
        BudgetMensuel budget = budgetExistant(3L);
        when(collection.replaceOne(any(Bson.class), any(BudgetMensuel.class))).thenReturn(Uni.createFrom().item(correspondances(1)));

        BudgetMensuel resultat = adaptor.sauvegardeBudgetMensuel(budget).await().indefinitely();

        assertEquals(4L, resultat.getVersion());
        String filtre = json(capturerFiltreRemplacement());
        assertTrue(filtre.contains("\"_id\": \"" + budget.getId() + "\""), filtre);
        assertTrue(filtre.contains("\"version\": 3"), filtre);
        assertFalse(filtre.contains("$exists"), "version > 0 : aucune tolérance sur l'absence du champ : " + filtre);
        assertFalse(filtre.contains("$or"), filtre);
        verify(collection, never()).insertOne(any(BudgetMensuel.class));
    }

    @Test
    void sauvegardeBudgetExistant_versionLue0_filtreTolerantSurChampVersionAbsent() {
        BudgetMensuel budget = budgetExistant(0L);
        when(collection.replaceOne(any(Bson.class), any(BudgetMensuel.class))).thenReturn(Uni.createFrom().item(correspondances(1)));

        BudgetMensuel resultat = adaptor.sauvegardeBudgetMensuel(budget).await().indefinitely();

        assertEquals(1L, resultat.getVersion());
        String filtre = json(capturerFiltreRemplacement());
        assertTrue(filtre.contains("\"$or\""), "document non migré (version absente) toléré : " + filtre);
        assertTrue(filtre.contains("\"version\": 0"), filtre);
        assertTrue(filtre.contains("\"version\": {\"$exists\": false}"), filtre);
    }

    @Test
    void sauvegardeBudgetExistant_versionPerimee_aucunDocument_conflit409_versionRestauree() {
        BudgetMensuel budget = budgetExistant(3L);
        when(collection.replaceOne(any(Bson.class), any(BudgetMensuel.class))).thenReturn(Uni.createFrom().item(correspondances(0)));

        Throwable erreur = erreur(adaptor.sauvegardeBudgetMensuel(budget));

        assertInstanceOf(ModificationConcurrenteException.class, erreur);
        assertEquals(3L, budget.getVersion(), "l'écriture refusée n'a rien enregistré : la version lue est restaurée");
    }

    @Test
    void sauvegardeBudgetExistant_erreurTechnique_remonte_versionRestauree() {
        BudgetMensuel budget = budgetExistant(3L);
        MongoTimeoutException timeout = new MongoTimeoutException("timeout");
        when(collection.replaceOne(any(Bson.class), any(BudgetMensuel.class))).thenReturn(Uni.createFrom().failure(timeout));

        assertSame(timeout, erreur(adaptor.sauvegardeBudgetMensuel(budget)));
        assertEquals(3L, budget.getVersion());
    }

    // ====== compensation : $inc version ======

    @Test
    void compensation_incrementeLaVersion_creationEtModification() {
        BudgetMensuel recalcule = budgetExistant(2L);
        recalcule.setDateMiseAJour(LocalDateTime.of(2026, 7, 10, 10, 15, 30));
        when(collection.updateOne(any(Bson.class), any(Bson.class), any(UpdateOptions.class))).thenReturn(Uni.createFrom().item(correspondances(1)));

        adaptor.compenseOperation(recalcule, "op-1", null, -1).await().indefinitely();
        LigneOperation originale = MockDataOperations.getOperationPrelevement();
        originale.setId("op-1");
        adaptor.compenseOperation(recalcule, "op-1", originale, 0).await().indefinitely();

        ArgumentCaptor<Bson> miseAJour = ArgumentCaptor.forClass(Bson.class);
        verify(collection, times(2)).updateOne(any(Bson.class), miseAJour.capture(), any(UpdateOptions.class));
        for (Bson update : miseAJour.getAllValues()) {
            String contenu = json(update);
            assertTrue(contenu.contains("\"$inc\": {\"version\": 1"), "la compensation incrémente la version : " + contenu);
        }
    }

    @Test
    void compensation_neConditionnePasLeFiltreSurLaVersion() {
        BudgetMensuel recalcule = budgetExistant(2L);
        recalcule.setDateMiseAJour(LocalDateTime.of(2026, 7, 10, 10, 15, 30));
        when(collection.updateOne(any(Bson.class), any(Bson.class), any(UpdateOptions.class))).thenReturn(Uni.createFrom().item(correspondances(1)));

        adaptor.compenseOperation(recalcule, "op-1", null, -1).await().indefinitely();

        ArgumentCaptor<Bson> filtre = ArgumentCaptor.forClass(Bson.class);
        verify(collection).updateOne(filtre.capture(), any(Bson.class), any(UpdateOptions.class));
        assertFalse(json(filtre.getValue()).contains("version"), "la compensation doit aboutir sans condition de version : " + json(filtre.getValue()));
    }

    // ====== getLibellesOperations : Document -> LibelleBrutOperations ======

    @SuppressWarnings("unchecked")
    private List<LibelleBrutOperations> libellesPour(Document... groupes) {
        when(collection.aggregate(any(List.class), eq(Document.class))).thenReturn(Multi.createFrom().items(groupes));
        return adaptor.getLibellesOperations("C1").collect().asList().await().indefinitely();
    }

    @Test
    void libelles_groupeComplet() {
        Document groupe = new Document("_id", new Document("libelle", "Courses").append("categorieId", "cat1").append("ssCategorieId", "ss1")).append("n", 4);

        assertEquals(List.of(new LibelleBrutOperations("Courses", "cat1", "ss1", 4, null)), libellesPour(groupe));
    }

    @Test
    void libelles_idAbsent_champsNuls_compteurConserve() {
        assertEquals(List.of(new LibelleBrutOperations(null, null, null, 2, null)), libellesPour(new Document("n", 2)));
    }

    @Test
    void libelles_idNonDocument_champsNuls() {
        assertEquals(List.of(new LibelleBrutOperations(null, null, null, 1, null)), libellesPour(new Document("_id", "texte").append("n", 1)));
    }

    @Test
    void libelles_idPartiel_champsAbsentsNuls() {
        Document groupe = new Document("_id", new Document("libelle", "Seul")).append("n", 7);

        assertEquals(List.of(new LibelleBrutOperations("Seul", null, null, 7, null)), libellesPour(groupe));
    }

    @Test
    void libelles_compteurAbsent_vautZero() {
        Document groupe = new Document("_id", new Document("libelle", "L"));

        assertEquals(0, libellesPour(groupe).getFirst().n());
    }

    @Test
    void libelles_compteurNonNumerique_vautZero() {
        assertEquals(0, libellesPour(new Document("_id", new Document("libelle", "L")).append("n", "douze")).getFirst().n());
        assertEquals(0, libellesPour(new Document("_id", new Document("libelle", "L")).append("n", null)).getFirst().n());
    }

    @Test
    void libelles_compteurLongOuDouble_convertiEnEntier() {
        assertEquals(5, libellesPour(new Document("_id", new Document("libelle", "L")).append("n", 5L)).getFirst().n());
        assertEquals(6, libellesPour(new Document("_id", new Document("libelle", "L")).append("n", 6.0D)).getFirst().n());
    }

    // ====== overrideLibellesOperations : relance par budget ======

    private static BudgetMensuel budgetAvecLibelle(String idCompte, int annee, long version, String libelle) {
        BudgetMensuel budget = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        budget.setNewBudget(false);
        budget.setVersion(version);
        budget.setAnnee(annee);
        budget.setId(BudgetMensuel.getBudgetId(idCompte, budget.getMois(), annee));
        LigneOperation operation = MockDataOperations.getOperationPrelevement();
        operation.setLibelle(libelle);
        budget.setListeOperations(new ArrayList<>(List.of(operation)));
        return budget;
    }

    @SuppressWarnings("unchecked")
    private void budgetsDuCompte(BudgetMensuel... budgets) {
        ReactivePanacheQuery<BudgetMensuel> query = mock(ReactivePanacheQuery.class);
        when(query.stream()).thenReturn(Multi.createFrom().items(budgets));
        doReturn(query).when(adaptor).find(eq("idCompteBancaire=?1"), any(Sort.class), any(Object[].class));
    }

    /** Relecture par {@code _id} : fournit successivement les budgets donnés */
    @SuppressWarnings("unchecked")
    private void relecturesDe(String idBudget, BudgetMensuel premiere, BudgetMensuel... suivantes) {
        ReactivePanacheQuery<BudgetMensuel> query = mock(ReactivePanacheQuery.class);
        List<Uni<BudgetMensuel>> restantes = new ArrayList<>();
        for (BudgetMensuel b : suivantes) {
            restantes.add(Uni.createFrom().item(b));
        }
        when(query.firstResult()).thenReturn(Uni.createFrom().item(premiere), restantes.toArray(new Uni[0]));
        doReturn(query).when(adaptor).find("_id=?1", idBudget);
    }

    private static List<LibelleAvantApres> xVersXx() {
        LibelleAvantApres libelle = new LibelleAvantApres();
        libelle.setAvant("x");
        libelle.setApres("xx");
        return List.of(libelle);
    }

    private static String premierLibelle(BudgetMensuel budget) {
        return budget.getListeOperations().getFirst().getLibelle();
    }

    @Test
    void override_conflitPuisSucces_relanceSurLaVersionRelue_sansDoubleApplication() {
        BudgetMensuel lu = budgetAvecLibelle("C1", 2026, 3L, "x1");
        BudgetMensuel relu = budgetAvecLibelle("C1", 2026, 4L, "x1");
        budgetsDuCompte(lu);
        relecturesDe(lu.getId(), relu);
        when(collection.replaceOne(any(Bson.class), any(BudgetMensuel.class)))
                .thenReturn(Uni.createFrom().item(correspondances(0)), Uni.createFrom().item(correspondances(1)));

        List<BudgetMensuel> resultat = adaptor.overrideLibellesOperations("C1", xVersXx()).collect().asList().await().indefinitely();

        assertEquals(1, resultat.size());
        assertSame(relu, resultat.getFirst(), "la relance porte sur le budget relu");
        assertEquals("xx1", premierLibelle(relu), "override appliqué une seule fois (pas xxxx1)");
        assertEquals(5L, relu.getVersion());
        // 2 écritures : version 3 (périmée) puis version 4 (relue)
        ArgumentCaptor<Bson> filtres = ArgumentCaptor.forClass(Bson.class);
        verify(collection, times(2)).replaceOne(filtres.capture(), any(BudgetMensuel.class));
        assertTrue(json(filtres.getAllValues().get(0)).contains("\"version\": 3"), json(filtres.getAllValues().get(0)));
        assertTrue(json(filtres.getAllValues().get(1)).contains("\"version\": 4"), json(filtres.getAllValues().get(1)));
    }

    @Test
    void override_troisConflits_409AuTroisiemeEchec_deuxRelectures() {
        BudgetMensuel lu = budgetAvecLibelle("C1", 2026, 0L, "x1");
        budgetsDuCompte(lu);
        relecturesDe(lu.getId(), budgetAvecLibelle("C1", 2026, 1L, "x1"), budgetAvecLibelle("C1", 2026, 2L, "x1"));
        when(collection.replaceOne(any(Bson.class), any(BudgetMensuel.class))).thenReturn(Uni.createFrom().item(correspondances(0)));

        Throwable erreur = erreur(adaptor.overrideLibellesOperations("C1", xVersXx()).collect().asList());

        assertInstanceOf(ModificationConcurrenteException.class, erreur);
        // tentative initiale + 2 relances (MAX_RELANCES_CONFLIT)
        verify(collection, times(1 + OperationDatabaseAdaptor.MAX_RELANCES_CONFLIT)).replaceOne(any(Bson.class), any(BudgetMensuel.class));
    }

    @Test
    void override_relanceIndependanteParBudget_unSeulBudgetEnConflit() {
        BudgetMensuel a = budgetAvecLibelle("C1", 2025, 1L, "x1");
        BudgetMensuel b = budgetAvecLibelle("C1", 2026, 1L, "x2");
        budgetsDuCompte(a, b);
        BudgetMensuel aRelu = budgetAvecLibelle("C1", 2025, 2L, "x1");
        relecturesDe(a.getId(), aRelu);
        // A : conflit puis succès ; B : succès direct (le filtre dépend de l'_id et de la version)
        when(collection.replaceOne(any(Bson.class), any(BudgetMensuel.class))).thenAnswer(inv -> {
            BudgetMensuel ecrit = inv.getArgument(1);
            boolean conflit = ecrit == a;
            return Uni.createFrom().item(correspondances(conflit ? 0 : 1));
        });

        List<BudgetMensuel> resultat = adaptor.overrideLibellesOperations("C1", xVersXx()).collect().asList().await().indefinitely();

        assertEquals(2, resultat.size());
        verify(collection, times(1)).replaceOne(any(Bson.class), same(b));
        verify(collection, times(1)).replaceOne(any(Bson.class), same(a));
        verify(collection, times(1)).replaceOne(any(Bson.class), same(aRelu));
        assertEquals("xx2", premierLibelle(b));
        assertEquals("xx1", premierLibelle(aRelu));
    }

    @Test
    void override_erreurTechnique_nEstPasRelancee() {
        BudgetMensuel lu = budgetAvecLibelle("C1", 2026, 1L, "x1");
        budgetsDuCompte(lu);
        MongoTimeoutException timeout = new MongoTimeoutException("timeout");
        when(collection.replaceOne(any(Bson.class), any(BudgetMensuel.class))).thenReturn(Uni.createFrom().failure(timeout));

        assertSame(timeout, erreur(adaptor.overrideLibellesOperations("C1", xVersXx()).collect().asList()));
        verify(collection, times(1)).replaceOne(any(Bson.class), any(BudgetMensuel.class));
    }

    @Test
    void override_budgetRelulIntrouvable_404PropageSansBoucle() {
        BudgetMensuel lu = budgetAvecLibelle("C1", 2026, 1L, "x1");
        budgetsDuCompte(lu);
        @SuppressWarnings("unchecked")
        ReactivePanacheQuery<BudgetMensuel> vide = mock(ReactivePanacheQuery.class);
        when(vide.firstResult()).thenReturn(Uni.createFrom().nullItem());
        doReturn(vide).when(adaptor).find("_id=?1", lu.getId());
        when(collection.replaceOne(any(Bson.class), any(BudgetMensuel.class))).thenReturn(Uni.createFrom().item(correspondances(0)));

        Throwable erreur = erreur(adaptor.overrideLibellesOperations("C1", xVersXx()).collect().asList());

        assertEquals("BudgetNotFoundException", erreur.getClass().getSimpleName());
    }
}
