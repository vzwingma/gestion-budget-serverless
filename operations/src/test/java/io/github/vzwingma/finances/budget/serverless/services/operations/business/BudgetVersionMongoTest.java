package io.github.vzwingma.finances.budget.serverless.services.operations.business;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Updates;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.BudgetMensuel;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LibelleBrutOperations;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationEtatEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationPeriodiciteEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationTypeEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.admin.LibelleAvantApres;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IOperationsRepository;
import io.github.vzwingma.finances.budget.serverless.services.operations.spi.IComptesServiceProvider;
import io.github.vzwingma.finances.budget.serverless.services.operations.spi.IParametragesServiceProvider;
import io.github.vzwingma.finances.budget.serverless.services.operations.spi.OperationDatabaseAdaptor;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.aval.ProfilMongoFauxAval;
import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperationTypeEnum;
import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.ModificationConcurrenteException;
import io.quarkus.mongodb.reactive.ReactiveMongoClient;
import io.quarkus.mongodb.reactive.ReactiveMongoCollection;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import org.bson.Document;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AP004 T4.2-V (T4.3, ADR-011) : verrou optimiste contre un <b>vrai MongoDB</b> (Testcontainers, Docker requis : exécuté par la CI, exclu du
 * profil {@code ci-sans-mongo}). Couvre {@code insertOne} sur document existant (E11000), {@code replaceOne} sur version périmée,
 * filtre tolérant sur {@code version} absente, {@code $inc} de la compensation, et surtout la <b>concurrence réelle</b> : deux écritures
 * parallèles sur le même budget ne perdent jamais d'opération (une réussit, l'autre est relancée sur la version relue).
 * <p>
 * Chaque test utilise un compte unique : aucun nettoyage, aucune dépendance entre tests.
 *
 * @author QALvin
 */
@QuarkusTest
@TestProfile(ProfilMongoFauxAval.class)
class BudgetVersionMongoTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-07-10T10:15:30Z"), ZoneOffset.UTC);

    @Inject
    OperationDatabaseAdaptor adaptor;

    @Inject
    ReactiveMongoClient mongoClient;

    @ConfigProperty(name = "quarkus.mongodb.database")
    String nomBase;

    // ====== outils ======

    private ReactiveMongoCollection<Document> brut() {
        return mongoClient.getDatabase(nomBase).getCollection("budgets", Document.class);
    }

    private Document documentBrut(String idBudget) {
        return brut().find(Filters.eq("_id", idBudget)).collect().first().await().indefinitely();
    }

    private static long versionBrute(Document document) {
        return ((Number) document.get("version")).longValue();
    }

    private static String nouveauCompte() {
        return "v" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static LigneOperation ligne(String id, String libelle) {
        LigneOperation operation = new LigneOperation();
        operation.setId(id);
        operation.setLibelle(libelle);
        LigneOperation.Categorie categorie = new LigneOperation.Categorie();
        categorie.setId("cat1");
        categorie.setLibelle("Catégorie");
        operation.setCategorie(categorie);
        LigneOperation.SsCategorie ssCategorie = new LigneOperation.SsCategorie();
        ssCategorie.setId("ss1");
        ssCategorie.setLibelle("Sous-catégorie");
        ssCategorie.setType(CategorieOperationTypeEnum.ESSENTIEL);
        operation.setSsCategorie(ssCategorie);
        operation.setTypeOperation(OperationTypeEnum.DEPENSE);
        operation.setEtat(OperationEtatEnum.REALISEE);
        operation.setValeur(10D);
        LigneOperation.Mensualite mensualite = new LigneOperation.Mensualite();
        mensualite.setPeriode(OperationPeriodiciteEnum.PONCTUELLE);
        operation.setMensualite(mensualite);
        LigneOperation.AddInfos infos = new LigneOperation.AddInfos();
        infos.setDateCreate(LocalDateTime.of(2026, 1, 2, 3, 4, 5));
        infos.setDateOperation(LocalDate.of(2026, 1, 15));
        infos.setDateMaj(LocalDateTime.of(2026, 2, 3, 4, 5, 6));
        infos.setAuteur("it");
        operation.setAutresInfos(infos);
        return operation;
    }

    private static BudgetMensuel budget(String idCompte, Month mois, int annee, LigneOperation... operations) {
        BudgetMensuel budget = new BudgetMensuel();
        budget.setNewBudget(true);
        budget.setIdCompteBancaire(idCompte);
        budget.setMois(mois);
        budget.setAnnee(annee);
        budget.setId(BudgetMensuel.getBudgetId(idCompte, mois, annee));
        budget.setActif(true);
        budget.setDateMiseAJour(LocalDateTime.of(2026, 1, 1, 0, 0));
        budget.setListeOperations(new ArrayList<>(List.of(operations)));
        budget.getSoldes().setSoldeAtFinMoisPrecedent(10D);
        return budget;
    }

    private BudgetMensuel sauvegarde(BudgetMensuel budget) {
        return adaptor.sauvegardeBudgetMensuel(budget).await().indefinitely();
    }

    private BudgetMensuel relit(String idBudget) {
        return adaptor.chargeBudgetMensuel(idBudget).await().indefinitely();
    }

    private static Throwable erreur(Uni<?> uni) {
        Throwable erreur = assertThrows(Throwable.class, () -> uni.await().indefinitely());
        return erreur instanceof CompletionException && erreur.getCause() != null ? erreur.getCause() : erreur;
    }

    private static List<String> ids(BudgetMensuel budget) {
        return budget.getListeOperations().stream().map(LigneOperation::getId).toList();
    }

    // ====== insertOne : E11000 ======

    @Test
    void insertionDUnBudgetDejaExistant_E11000_modificationConcurrente_budgetInitialIntact() {
        String compte = nouveauCompte();
        BudgetMensuel premier = sauvegarde(budget(compte, Month.JANUARY, 2026, ligne("op-1", "premier")));
        assertEquals(0L, premier.getVersion());

        Throwable erreur = erreur(adaptor.sauvegardeBudgetMensuel(budget(compte, Month.JANUARY, 2026, ligne("op-2", "doublon"))));

        assertInstanceOf(ModificationConcurrenteException.class, erreur);
        BudgetMensuel enBase = relit(premier.getId());
        assertEquals(List.of("op-1"), ids(enBase), "le budget créé en premier n'est pas écrasé par l'insertion concurrente");
        assertEquals(0L, versionBrute(documentBrut(premier.getId())));
    }

    // ====== replaceOne : version périmée ======

    @Test
    void ecritureSurVersionPerimee_409_etLEcritureGagnanteResteSeuleEnBase() {
        String compte = nouveauCompte();
        String id = sauvegarde(budget(compte, Month.JANUARY, 2026, ligne("op-1", "initial"))).getId();
        BudgetMensuel lectureA = relit(id);
        BudgetMensuel lectureB = relit(id);
        assertEquals(0L, lectureA.getVersion());

        lectureA.getListeOperations().add(ligne("op-A", "écriture A"));
        BudgetMensuel apresA = sauvegarde(lectureA);
        assertEquals(1L, apresA.getVersion());

        lectureB.getListeOperations().add(ligne("op-B", "écriture B périmée"));
        Throwable erreur = erreur(adaptor.sauvegardeBudgetMensuel(lectureB));

        assertInstanceOf(ModificationConcurrenteException.class, erreur);
        assertEquals(0L, lectureB.getVersion(), "la version lue est restaurée après le refus");
        BudgetMensuel enBase = relit(id);
        assertEquals(List.of("op-1", "op-A"), ids(enBase), "l'écriture périmée n'a rien écrit");
        assertEquals(1L, versionBrute(documentBrut(id)));
    }

    @Test
    void sauvegardesSuccessivesDuMemeObjet_versionIncrementeeAChaqueEcriture() {
        String id = sauvegarde(budget(nouveauCompte(), Month.JANUARY, 2026)).getId();
        BudgetMensuel budget = relit(id);

        sauvegarde(budget);
        sauvegarde(budget);
        sauvegarde(budget);

        assertEquals(3L, budget.getVersion());
        assertEquals(3L, versionBrute(documentBrut(id)));
    }

    // ====== filtre tolérant : version absente ======

    @Test
    void documentSansChampVersion_lectureVersionZero_ecritureAbouti_versionPasseAUn() {
        String id = sauvegarde(budget(nouveauCompte(), Month.JANUARY, 2026, ligne("op-1", "historique"))).getId();
        // Document « historique » (avant V003) : le champ version n'existe pas
        brut().updateOne(Filters.eq("_id", id), Updates.unset("version")).await().indefinitely();
        assertFalse(documentBrut(id).containsKey("version"), "pré-requis : document sans champ version");

        BudgetMensuel lu = relit(id);
        assertEquals(0L, lu.getVersion(), "champ absent => version 0");
        lu.getListeOperations().add(ligne("op-2", "ajout"));
        BudgetMensuel apres = sauvegarde(lu);

        assertEquals(1L, apres.getVersion());
        Document brutApres = documentBrut(id);
        assertEquals(1L, versionBrute(brutApres), "version = 1 après l'écriture");
        assertEquals(List.of("op-1", "op-2"), ids(relit(id)));
    }

    @Test
    void documentSansChampVersion_deuxEcrituresConcurrentes_uneSeuleGagne() {
        String id = sauvegarde(budget(nouveauCompte(), Month.JANUARY, 2026)).getId();
        brut().updateOne(Filters.eq("_id", id), Updates.unset("version")).await().indefinitely();
        BudgetMensuel a = relit(id);
        BudgetMensuel b = relit(id);

        sauvegarde(a);
        Throwable erreur = erreur(adaptor.sauvegardeBudgetMensuel(b));

        assertInstanceOf(ModificationConcurrenteException.class, erreur, "la tolérance sur version absente ne doit pas permettre une 2e écriture sur la même base");
        assertEquals(1L, versionBrute(documentBrut(id)));
    }

    @Test
    void documentVersionZeroExplicite_ecritureAbouti() {
        String id = sauvegarde(budget(nouveauCompte(), Month.JANUARY, 2026)).getId();
        assertEquals(0L, versionBrute(documentBrut(id)));

        BudgetMensuel lu = relit(id);
        assertEquals(1L, sauvegarde(lu).getVersion());
    }

    // ====== compensation : $inc ======

    @Test
    void compensation_incrementeLaVersion_etInvalideUneLectureAnterieure() {
        String compte = nouveauCompte();
        String id = sauvegarde(budget(compte, Month.JANUARY, 2026, ligne("op-1", "à compenser"), ligne("op-2", "conservée"))).getId();
        BudgetMensuel lectureAnterieure = relit(id);
        BudgetMensuel recalcule = relit(id);
        recalcule.getListeOperations().removeIf(op -> "op-1".equals(op.getId()));
        recalcule.setDateMiseAJour(LocalDateTime.of(2026, 7, 10, 10, 15, 30));

        adaptor.compenseOperation(recalcule, "op-1", null, -1).await().indefinitely();

        Document apres = documentBrut(id);
        assertEquals(1L, versionBrute(apres), "$inc version de la compensation");
        assertEquals(List.of("op-2"), ids(relit(id)));
        // Une écriture fondée sur la lecture antérieure à la compensation est détectée
        lectureAnterieure.getListeOperations().add(ligne("op-3", "fondée sur une lecture périmée"));
        assertInstanceOf(ModificationConcurrenteException.class, erreur(adaptor.sauvegardeBudgetMensuel(lectureAnterieure)));
        assertEquals(List.of("op-2"), ids(relit(id)));
    }

    @Test
    void compensation_surDocumentSansVersion_creeLeChampA1() {
        String id = sauvegarde(budget(nouveauCompte(), Month.JANUARY, 2026, ligne("op-1", "x"))).getId();
        brut().updateOne(Filters.eq("_id", id), Updates.unset("version")).await().indefinitely();
        BudgetMensuel recalcule = relit(id);
        recalcule.setDateMiseAJour(LocalDateTime.of(2026, 7, 10, 10, 15, 30));

        adaptor.compenseOperation(recalcule, "op-1", null, -1).await().indefinitely();

        assertEquals(1L, versionBrute(documentBrut(id)), "$inc sur champ absent => 1");
    }

    // ====== concurrence réelle ======

    /** Dépôt instrumenté : délègue à l'adaptateur réel, compte les appels et, option, force deux lectures à se chevaucher avant toute écriture */
    private static final class DepotInstrumente {
        final Map<String, AtomicInteger> appels = new ConcurrentHashMap<>();
        private final AtomicInteger lecturesBarrage = new AtomicInteger();
        private final CompletableFuture<Void> barrageLeve = new CompletableFuture<Void>().orTimeout(20, TimeUnit.SECONDS);
        private final int lecturesAChevaucher;
        final IOperationsRepository depot;

        @SuppressWarnings("unchecked")
        DepotInstrumente(OperationDatabaseAdaptor reel, int lecturesAChevaucher) {
            this.lecturesAChevaucher = lecturesAChevaucher;
            this.depot = (IOperationsRepository) Proxy.newProxyInstance(IOperationsRepository.class.getClassLoader(), new Class<?>[]{IOperationsRepository.class},
                    (proxy, methode, args) -> {
                        appels.computeIfAbsent(methode.getName(), k -> new AtomicInteger()).incrementAndGet();
                        Object resultat;
                        try {
                            resultat = methode.invoke(reel, args);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                        boolean lectureParId = "chargeBudgetMensuel".equals(methode.getName()) && args.length == 1 && args[0] instanceof String;
                        if (lectureParId && lecturesAChevaucher > 0 && lecturesBarrage.incrementAndGet() <= lecturesAChevaucher) {
                            // Les N premières lectures attendent d'être toutes arrivées : elles voient donc toutes la même version
                            return ((Uni<BudgetMensuel>) resultat).call(() -> {
                                if (lecturesBarrage.get() >= lecturesAChevaucher) {
                                    barrageLeve.complete(null);
                                }
                                return Uni.createFrom().completionStage(barrageLeve);
                            });
                        }
                        return resultat;
                    });
        }

        int appels(String methode) {
            AtomicInteger n = appels.get(methode);
            return n == null ? 0 : n.get();
        }
    }

    private BudgetService service(IOperationsRepository depot, String... idComptes) {
        IComptesServiceProvider comptes = mock(IComptesServiceProvider.class);
        for (String idCompte : idComptes) {
            CompteBancaire compte = new CompteBancaire();
            compte.setId(idCompte);
            compte.setLibelle(idCompte);
            compte.setActif(true);
            when(comptes.getCompteById(idCompte)).thenReturn(Uni.createFrom().item(compte));
        }
        OperationsService operations = new OperationsService();
        operations.setDataOperationsProvider(depot);
        operations.setClock(CLOCK);
        operations.setParametragesService(mock(IParametragesServiceProvider.class));
        BudgetService service = new BudgetService();
        service.setDataOperationsProvider(depot);
        service.setComptesService(comptes);
        service.setOperationsAppProvider(operations);
        service.setParametragesService(mock(IParametragesServiceProvider.class));
        service.setClock(CLOCK);
        return service;
    }

    @Test
    void deuxEcrituresParalleles_lecturesChevauchees_aucuneOperationPerdue_uneRelance() {
        String compte = nouveauCompte();
        String id = sauvegarde(budget(compte, Month.JANUARY, 2026, ligne("op-0", "existante"))).getId();
        DepotInstrumente instrumente = new DepotInstrumente(adaptor, 2);
        BudgetService service = service(instrumente.depot, compte);

        // Les deux requêtes lisent le budget en version 0 avant que l'une n'écrive : une seule peut gagner, l'autre doit relire
        Uni<BudgetMensuel> a = service.addOrUpdateOperationInBudget(id, ligne("op-A", "écriture A"), "user");
        Uni<BudgetMensuel> b = service.addOrUpdateOperationInBudget(id, ligne("op-B", "écriture B"), "user");
        Uni.combine().all().unis(a, b).asTuple().await().atMost(java.time.Duration.ofSeconds(30));

        BudgetMensuel enBase = relit(id);
        assertTrue(ids(enBase).containsAll(List.of("op-0", "op-A", "op-B")), "aucune opération perdue : " + ids(enBase));
        assertEquals(3, enBase.getListeOperations().size(), "pas de doublon : " + ids(enBase));
        assertEquals(2L, versionBrute(documentBrut(id)), "deux écritures acceptées = version 2");
        // 2 lectures initiales + 1 relecture de la requête perdante : preuve que le conflit a bien été détecté puis relancé
        assertEquals(3, instrumente.appels("chargeBudgetMensuel"), "une relance exactement");
    }

    @Test
    void quatreEcrituresParalleles_lecturesChevauchees_aucuneOperationPerdue_ouEchec409Explicite() {
        String compte = nouveauCompte();
        String id = sauvegarde(budget(compte, Month.JANUARY, 2026)).getId();
        DepotInstrumente instrumente = new DepotInstrumente(adaptor, 4);
        BudgetService service = service(instrumente.depot, compte);

        List<Uni<Boolean>> ecritures = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            ecritures.add(service.addOrUpdateOperationInBudget(id, ligne("op-" + i, "écriture " + i), "user")
                    .map(budget -> Boolean.TRUE)
                    .onFailure(ModificationConcurrenteException.class).recoverWithItem(Boolean.FALSE));
        }
        List<Boolean> resultats = Uni.join().all(ecritures).andCollectFailures().await().atMost(java.time.Duration.ofSeconds(60));

        // Jamais de perte silencieuse : une écriture réussie <=> son opération est en base ; un 409 <=> absente (le client réessaiera)
        BudgetMensuel enBase = relit(id);
        for (int i = 0; i < 4; i++) {
            assertEquals(resultats.get(i), ids(enBase).contains("op-" + i), "écriture " + i + " : réussie=" + resultats.get(i) + ", en base=" + ids(enBase));
        }
        long reussies = resultats.stream().filter(Boolean::booleanValue).count();
        assertTrue(reussies >= 1, "au moins une écriture gagne");
        assertEquals(reussies, enBase.getListeOperations().size());
        assertEquals(reussies, versionBrute(documentBrut(id)));
    }

    @Test
    void ecrituresParalleles_sansBarrage_repetees_aucunePerteSilencieuse() {
        for (int iteration = 0; iteration < 8; iteration++) {
            String compte = nouveauCompte();
            String id = sauvegarde(budget(compte, Month.JANUARY, 2026)).getId();
            BudgetService service = service(adaptor, compte);

            List<Uni<Boolean>> ecritures = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                ecritures.add(service.addOrUpdateOperationInBudget(id, ligne("op-" + i, "écriture " + i), "user")
                        .map(budget -> Boolean.TRUE)
                        .onFailure(ModificationConcurrenteException.class).recoverWithItem(Boolean.FALSE));
            }
            List<Boolean> resultats = Uni.join().all(ecritures).andCollectFailures().await().atMost(java.time.Duration.ofSeconds(60));

            BudgetMensuel enBase = relit(id);
            for (int i = 0; i < 3; i++) {
                assertEquals(resultats.get(i), ids(enBase).contains("op-" + i), "itération " + iteration + ", écriture " + i + " : " + ids(enBase));
            }
        }
    }

    // ====== override des libellés ======

    @Test
    void overrideLibelles_incrementeLaVersion_etToleDocumentSansVersion() {
        String compte = nouveauCompte();
        String idA = sauvegarde(budget(compte, Month.JANUARY, 2026, ligne("a1", "Ancien nom 1"))).getId();
        String idB = sauvegarde(budget(compte, Month.FEBRUARY, 2026, ligne("b1", "Ancien nom 2"))).getId();
        brut().updateOne(Filters.eq("_id", idB), Updates.unset("version")).await().indefinitely();
        LibelleAvantApres libelle = new LibelleAvantApres();
        libelle.setAvant("Ancien");
        libelle.setApres("Nouveau");

        List<BudgetMensuel> traites = adaptor.overrideLibellesOperations(compte, List.of(libelle)).collect().asList().await().indefinitely();

        assertEquals(2, traites.size());
        assertEquals("Nouveau nom 1", relit(idA).getListeOperations().getFirst().getLibelle());
        assertEquals("Nouveau nom 2", relit(idB).getListeOperations().getFirst().getLibelle());
        assertEquals(1L, versionBrute(documentBrut(idA)));
        assertEquals(1L, versionBrute(documentBrut(idB)), "document sans version : tolérance du filtre, puis version = 1");
    }

    // ====== libellés : agrégation réelle -> LibelleBrutOperations ======

    @Test
    void libellesBruts_agregationReelle_compteursEtChampsAbsents() {
        String compte = nouveauCompte();
        LigneOperation sansCategorie = ligne("c1", "Sans catégorie");
        sansCategorie.setCategorie(null);
        sansCategorie.setSsCategorie(null);
        sauvegarde(budget(compte, Month.JANUARY, 2026, ligne("l1", "Courses"), ligne("l2", "Courses"), sansCategorie));

        List<LibelleBrutOperations> groupes = adaptor.getLibellesOperations(compte).collect().asList().await().indefinitely();

        assertEquals(2, groupes.size(), groupes.toString());
        LibelleBrutOperations courses = groupes.stream().filter(g -> "Courses".equals(g.libelle())).findFirst().orElseThrow();
        assertEquals(2, courses.n());
        assertEquals("cat1", courses.categorieId());
        assertEquals("ss1", courses.ssCategorieId());
        LibelleBrutOperations sans = groupes.stream().filter(g -> "Sans catégorie".equals(g.libelle())).findFirst().orElseThrow();
        assertEquals(1, sans.n());
        assertNull(sans.categorieId(), "catégorie absente de l'opération => null");
        assertNull(sans.ssCategorieId());
    }

    // ====== GET : écriture conditionnelle de bout en bout ======

    @Test
    void get_nouveauBudget_cree_puisGetSuivantSansEcriture_versionInchangee() {
        String compte = nouveauCompte();
        DepotInstrumente instrumente = new DepotInstrumente(adaptor, 0);
        BudgetService service = service(instrumente.depot, compte);
        String id = BudgetMensuel.getBudgetId(compte, Month.JANUARY, 2026);

        BudgetMensuel cree = service.getBudgetMensuel(compte, Month.JANUARY, 2026).await().indefinitely();

        assertNotNull(cree);
        assertEquals(1, instrumente.appels("sauvegardeBudgetMensuel"), "un nouveau budget est écrit une fois (insertOne)");
        assertEquals(0L, versionBrute(documentBrut(id)));

        service.getBudgetMensuel(compte, Month.JANUARY, 2026).await().indefinitely();
        service.getBudgetMensuel(compte, Month.JANUARY, 2026).await().indefinitely();

        assertEquals(1, instrumente.appels("sauvegardeBudgetMensuel"), "GET sur budget existant au report M-1 inchangé : aucune écriture");
        assertEquals(0L, versionBrute(documentBrut(id)), "version inchangée par les GET");
    }

    @Test
    void get_reportMoisPrecedentModifie_uneEcriture_puisPlusAucune() {
        String compte = nouveauCompte();
        BudgetMensuel decembre = budget(compte, Month.DECEMBER, 2025);
        // M-1 déjà clos (jamais réécrit par le GET) et sans opération : son solde de fin de mois vaut son solde de début, 100
        decembre.setActif(false);
        decembre.getSoldes().setSoldeAtFinMoisPrecedent(100D);
        decembre.getSoldes().setSoldeAtFinMoisCourant(100D);
        String idDecembre = sauvegarde(decembre).getId();
        DepotInstrumente instrumente = new DepotInstrumente(adaptor, 0);
        BudgetService service = service(instrumente.depot, compte);
        String idJanvier = BudgetMensuel.getBudgetId(compte, Month.JANUARY, 2026);

        BudgetMensuel janvier = service.getBudgetMensuel(compte, Month.JANUARY, 2026).await().indefinitely();
        assertEquals(100D, janvier.getSoldes().getSoldeAtFinMoisPrecedent(), "report initial depuis le dernier budget connu");
        int ecrituresApresCreation = instrumente.appels("sauvegardeBudgetMensuel");

        // Le solde de fin de M-1 change (écriture directe, hors service)
        brut().updateOne(Filters.eq("_id", idDecembre), Updates.set("soldes.soldeAtFinMoisCourant", 250D)).await().indefinitely();
        BudgetMensuel apresChangement = service.getBudgetMensuel(compte, Month.JANUARY, 2026).await().indefinitely();

        assertEquals(250D, apresChangement.getSoldes().getSoldeAtFinMoisPrecedent());
        assertEquals(ecrituresApresCreation + 1, instrumente.appels("sauvegardeBudgetMensuel"), "le report modifié déclenche une écriture");
        assertEquals(1L, versionBrute(documentBrut(idJanvier)));

        service.getBudgetMensuel(compte, Month.JANUARY, 2026).await().indefinitely();
        assertEquals(ecrituresApresCreation + 1, instrumente.appels("sauvegardeBudgetMensuel"), "report désormais à jour : plus d'écriture");
        assertEquals(1L, versionBrute(documentBrut(idJanvier)));
    }

    @Test
    void get_budgetInactif_aucuneEcriture() {
        String compte = nouveauCompte();
        BudgetMensuel decembre = budget(compte, Month.DECEMBER, 2025);
        decembre.getSoldes().setSoldeAtFinMoisCourant(500D);
        sauvegarde(decembre);
        BudgetMensuel janvier = budget(compte, Month.JANUARY, 2026);
        janvier.setActif(false);
        String idJanvier = sauvegarde(janvier).getId();
        DepotInstrumente instrumente = new DepotInstrumente(adaptor, 0);
        BudgetService service = service(instrumente.depot, compte);

        BudgetMensuel lu = service.getBudgetMensuel(compte, Month.JANUARY, 2026).await().indefinitely();

        assertFalse(lu.isActif());
        assertEquals(0, instrumente.appels("sauvegardeBudgetMensuel"), "un budget clos n'est jamais réécrit par un GET");
        assertEquals(0L, versionBrute(documentBrut(idJanvier)));
    }

    @Test
    void get_creationConcurrenteDuMemeMois_deuxGetSimultanes_aucuneErreur_unSeulDocument() {
        String compte = nouveauCompte();
        DepotInstrumente instrumente = new DepotInstrumente(adaptor, 0);
        BudgetService service = service(instrumente.depot, compte);
        String id = BudgetMensuel.getBudgetId(compte, Month.JANUARY, 2026);

        List<Uni<BudgetMensuel>> gets = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            gets.add(service.getBudgetMensuel(compte, Month.JANUARY, 2026));
        }
        List<BudgetMensuel> resultats = Uni.join().all(gets).andFailFast().await().atMost(java.time.Duration.ofSeconds(60));

        // Le conflit d'une création concurrente (E11000) ne fait pas échouer l'affichage : le budget créé par l'autre requête est servi
        assertEquals(4, resultats.size());
        assertTrue(resultats.stream().allMatch(r -> id.equals(r.getId())));
        assertEquals(1L, brut().countDocuments(Filters.eq("_id", id)).await().indefinitely());
    }
}
