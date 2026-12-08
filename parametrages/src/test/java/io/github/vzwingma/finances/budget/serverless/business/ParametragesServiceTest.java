package io.github.vzwingma.finances.budget.serverless.business;

import io.github.vzwingma.finances.budget.serverless.data.MockDataCategoriesOperations;
import io.github.vzwingma.finances.budget.serverless.services.parametrages.business.ParametragesService;
import io.github.vzwingma.finances.budget.serverless.services.parametrages.business.ports.IParametrageAppProvider;
import io.github.vzwingma.finances.budget.serverless.services.parametrages.business.ports.IParametragesRepository;
import io.github.vzwingma.finances.budget.services.communs.data.abstrait.AbstractCategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.model.SsCategorieOperations;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.mutiny.Multi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mongodb.MongoException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletionException;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
class ParametragesServiceTest {

    private IParametrageAppProvider parametrageAppProvider;
    private IParametragesRepository parametrageServiceProvider;
    private ParametragesService parametragesService;

    @BeforeEach
    void setup() {
        parametrageServiceProvider = mock(IParametragesRepository.class);
        parametragesService = spy(new ParametragesService(parametrageServiceProvider));
        parametrageAppProvider = parametragesService;

        when(parametrageServiceProvider.chargeCategories()).thenReturn(Multi.createFrom().items(MockDataCategoriesOperations.getListeTestCategories().stream()));
    }

    @Test
    void testGetListeCategories() {
        // Lancement du test
        List<CategorieOperations> listeCat = parametrageAppProvider.getCategories().await().indefinitely();
        // Vérification
        assertNotNull(listeCat);
        assertEquals(1, listeCat.size());
        // 1 seul appel à la BDD
        verify(parametrageServiceProvider, times(1)).chargeCategories();
        assertEquals(1, listeCat.getFirst().getListeSSCategories().size());
    }


    @Test
    void testGetCategorieById() {
        // Lancement du test
        AbstractCategorieOperations cat = parametrageAppProvider.getCategorieById("8f1614c9-503c-4e7d-8cb5-0c9a9218b84a").await().indefinitely();
        // Vérification
        assertNotNull(cat);
        assertInstanceOf(CategorieOperations.class, cat);
        CategorieOperations catOp = (CategorieOperations) cat;
        assertEquals("Alimentation", catOp.getLibelle());
        // 1 seul appel à la BDD
        verify(parametrageServiceProvider, times(1)).chargeCategories();
        assertEquals(1, catOp.getListeSSCategories().size());
    }


    @Test
    void testGetSsCategorieById() {
        // Lancement du test
        AbstractCategorieOperations cat = parametrageAppProvider.getCategorieById("467496e4-9059-4b9b-8773-21f230c8c5c6").await().indefinitely();
        // Vérification
        assertNotNull(cat);
        assertInstanceOf(SsCategorieOperations.class, cat);
        SsCategorieOperations ssCat = (SsCategorieOperations) cat;
        assertEquals("Courses", ssCat.getLibelle());
        assertNotNull(ssCat.getCategorieParente());
        // 1 seul appel à la BDD
        verify(parametrageServiceProvider, times(1)).chargeCategories();
    }


    /**
     * Réserves (ADR-014, issue #215) : le flag `reserveAutorisee` de la base doit être exposé par la sous-catégorie
     * (régression : le clone de la sous-catégorie ne le copiait pas, `operations` refusait toute réserve en 400).
     */
    @Test
    void testGetSsCategorieById_exposeReserveAutorisee() {
        var categories = MockDataCategoriesOperations.getListeTestCategories();
        SsCategorieOperations ssCategorieBase = categories.getFirst().getListeSSCategories().stream()
                .filter(ss -> "467496e4-9059-4b9b-8773-21f230c8c5c6".equals(ss.getId())).findFirst().orElseThrow();
        ssCategorieBase.setReserveAutorisee(true);
        when(parametrageServiceProvider.chargeCategories()).thenAnswer(invocation -> Multi.createFrom().items(categories.stream()));

        SsCategorieOperations ssCat = (SsCategorieOperations) parametrageAppProvider.getCategorieById("467496e4-9059-4b9b-8773-21f230c8c5c6").await().indefinitely();
        assertTrue(ssCat.isReserveAutorisee());

        CategorieOperations parente = parametrageAppProvider.getCategories().await().indefinitely().getFirst();
        assertTrue(parente.getListeSSCategories().stream().anyMatch(SsCategorieOperations::isReserveAutorisee));
    }

    @Test
    void testGetSsCategorieById_reserveNonAutoriseeParDefaut() {
        SsCategorieOperations ssCat = (SsCategorieOperations) parametrageAppProvider.getCategorieById("467496e4-9059-4b9b-8773-21f230c8c5c6").await().indefinitely();
        assertFalse(ssCat.isReserveAutorisee());
    }

    @Test
    void testGetCategorieById_correspondanceSousCategorieUlterieureRemplaceCategorie() {
        String idCommun = "id-commun";
        CategorieOperations categorieCorrespondanceInitiale = new CategorieOperations();
        categorieCorrespondanceInitiale.setId(idCommun);
        categorieCorrespondanceInitiale.setActif(true);
        categorieCorrespondanceInitiale.setLibelle("Correspondance catégorie initiale");
        SsCategorieOperations sousCategorieTemoin = new SsCategorieOperations();
        sousCategorieTemoin.setId("sous-categorie-temoin");
        sousCategorieTemoin.setActif(true);
        categorieCorrespondanceInitiale.setListeSSCategories(new HashSet<>(List.of(sousCategorieTemoin)));

        CategorieOperations categorieParenteUlterieure = new CategorieOperations();
        categorieParenteUlterieure.setId("parent-ulterieur");
        categorieParenteUlterieure.setActif(true);
        categorieParenteUlterieure.setLibelle("Parent ultérieur");
        SsCategorieOperations sousCategorieCorrespondanceUlterieure = new SsCategorieOperations();
        sousCategorieCorrespondanceUlterieure.setId(idCommun);
        sousCategorieCorrespondanceUlterieure.setActif(true);
        sousCategorieCorrespondanceUlterieure.setLibelle("Correspondance sous-catégorie ultérieure");
        categorieParenteUlterieure.setListeSSCategories(new HashSet<>(List.of(sousCategorieCorrespondanceUlterieure)));

        when(parametrageServiceProvider.chargeCategories())
                .thenReturn(Multi.createFrom().items(categorieCorrespondanceInitiale, categorieParenteUlterieure));

        AbstractCategorieOperations resultat = parametrageAppProvider.getCategorieById(idCommun).await().indefinitely();

        assertInstanceOf(SsCategorieOperations.class, resultat);
        SsCategorieOperations sousCategorie = (SsCategorieOperations) resultat;
        assertEquals("Correspondance sous-catégorie ultérieure", sousCategorie.getLibelle());
        assertNotNull(sousCategorie.getCategorieParente());
        assertEquals("parent-ulterieur", sousCategorie.getCategorieParente().getId());
        assertEquals("Parent ultérieur", sousCategorie.getCategorieParente().getLibelle());
        verify(parametrageServiceProvider, times(1)).chargeCategories();
    }

    @Test
    void testGetNoCategorieById() {
        // Lancement du test
        CompletionException exception = assertThrows(CompletionException.class,
                () -> parametrageAppProvider.getCategorieById("unknown-id").await().indefinitely());
        // Vérification
        assertNotNull(exception);
        assertEquals("io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException", exception.getMessage());
        // 1 seul appel à la BDD
        verify(parametrageServiceProvider, times(1)).chargeCategories();
    }

    @Test
    void testGetCategoriesAvecCategorieInactive() {
        // Catégorie inactive → filtrée, non retournée
        CategorieOperations catInactive = new CategorieOperations();
        catInactive.setId("inactive-id");
        catInactive.setActif(false);
        catInactive.setLibelle("Inactive");
        SsCategorieOperations ssCat = new SsCategorieOperations();
        ssCat.setId("ss-inactive");
        ssCat.setActif(true);
        ssCat.setLibelle("SsInactive");
        catInactive.setListeSSCategories(new HashSet<>());
        catInactive.getListeSSCategories().add(ssCat);

        when(parametrageServiceProvider.chargeCategories())
                .thenReturn(Multi.createFrom().item(catInactive));
        List<CategorieOperations> liste = parametrageAppProvider.getCategories().await().indefinitely();
        assertTrue(liste.isEmpty());
    }

    @Test
    void testGetCategoriesSansSsCategories() {
        // Catégorie sans sous-catégories → filtrée
        CategorieOperations catSansSsCat = new CategorieOperations();
        catSansSsCat.setId("no-ss-cat");
        catSansSsCat.setActif(true);
        catSansSsCat.setLibelle("SansSsCat");
        catSansSsCat.setListeSSCategories(new HashSet<>());

        when(parametrageServiceProvider.chargeCategories())
                .thenReturn(Multi.createFrom().item(catSansSsCat));
        List<CategorieOperations> liste = parametrageAppProvider.getCategories().await().indefinitely();
        assertTrue(liste.isEmpty());
    }

    // ---------- Helpers T4.6 ----------

    private static SsCategorieOperations ssCat(String id, String libelle, boolean actif) {
        SsCategorieOperations s = new SsCategorieOperations();
        s.setId(id);
        s.setLibelle(libelle);
        s.setActif(actif);
        return s;
    }

    private static CategorieOperations cat(String id, String libelle, boolean actif, Set<SsCategorieOperations> ssCats) {
        CategorieOperations c = new CategorieOperations();
        c.setId(id);
        c.setLibelle(libelle);
        c.setActif(actif);
        c.setListeSSCategories(ssCats);
        return c;
    }

    // ---------- Limites : liste de sous-catégories null / vide / toutes inactives ----------

    @Test
    void testGetCategoriesActiveAvecListeSsCategoriesNull() {
        // Catégorie active mais listeSSCategories == null → filtrée (pas de NPE)
        when(parametrageServiceProvider.chargeCategories())
                .thenReturn(Multi.createFrom().item(cat("null-ss", "NullSs", true, null)));

        List<CategorieOperations> liste = parametrageAppProvider.getCategories().await().indefinitely();

        assertNotNull(liste);
        assertTrue(liste.isEmpty(), "Une catégorie sans liste de sous-catégories (null) doit être filtrée");
    }

    @Test
    void testGetCategoriesDepotVide() {
        when(parametrageServiceProvider.chargeCategories()).thenReturn(Multi.createFrom().empty());

        List<CategorieOperations> liste = parametrageAppProvider.getCategories().await().indefinitely();

        assertNotNull(liste);
        assertTrue(liste.isEmpty());
    }

    @Test
    void testGetCategorieByIdDepotVideDataNotFound() {
        when(parametrageServiceProvider.chargeCategories()).thenReturn(Multi.createFrom().empty());

        CompletionException exception = assertThrows(CompletionException.class,
                () -> parametrageAppProvider.getCategorieById("n-importe-quoi").await().indefinitely());

        assertInstanceOf(DataNotFoundException.class, exception.getCause());
    }

    @Test
    void testGetCategoriesToutesSsCategoriesInactivesRetourneCategorieAvecListeVide() {
        // Comportement actuel figé : la catégorie (active, liste non vide) est retournée, ss-catégories inactives écartées
        Set<SsCategorieOperations> ss = new HashSet<>(Set.of(ssCat("ss1", "Ss1", false), ssCat("ss2", "Ss2", false)));
        when(parametrageServiceProvider.chargeCategories())
                .thenReturn(Multi.createFrom().item(cat("c1", "C1", true, ss)));

        List<CategorieOperations> liste = parametrageAppProvider.getCategories().await().indefinitely();

        assertEquals(1, liste.size());
        assertEquals("c1", liste.getFirst().getId());
        assertNotNull(liste.getFirst().getListeSSCategories());
        assertTrue(liste.getFirst().getListeSSCategories().isEmpty());
    }

    @Test
    void testGetCategorieByIdNullDataNotFound() {
        // Comportement actuel figé : id null → aucune correspondance → DataNotFoundException (pas de NPE)
        CompletionException exception = assertThrows(CompletionException.class,
                () -> parametrageAppProvider.getCategorieById(null).await().indefinitely());

        assertInstanceOf(DataNotFoundException.class, exception.getCause());
    }

    // ---------- Nominal ----------

    @Test
    void testGetCategoriesPlusieursCategoriesActives() {
        CategorieOperations c1 = cat("c1", "C1", true, new HashSet<>(Set.of(ssCat("s1", "S1", true))));
        CategorieOperations c2 = cat("c2", "C2", true, new HashSet<>(Set.of(ssCat("s2", "S2", true), ssCat("s3", "S3", true))));
        CategorieOperations inactive = cat("c3", "C3", false, new HashSet<>(Set.of(ssCat("s4", "S4", true))));
        when(parametrageServiceProvider.chargeCategories())
                .thenReturn(Multi.createFrom().items(c1, c2, inactive));

        List<CategorieOperations> liste = parametrageAppProvider.getCategories().await().indefinitely();

        assertEquals(2, liste.size());
        assertEquals(List.of("c1", "c2"), liste.stream().map(CategorieOperations::getId).toList());
        assertEquals(1, liste.get(0).getListeSSCategories().size());
        assertEquals(2, liste.get(1).getListeSSCategories().size());
    }

    @Test
    void testGetCategoriesMelangeSsCategoriesActivesInactives() {
        CategorieOperations source = cat("c1", "Parent", true, new HashSet<>(Set.of(
                ssCat("actif", "Actif", true), ssCat("inactif", "Inactif", false))));
        when(parametrageServiceProvider.chargeCategories()).thenReturn(Multi.createFrom().item(source));

        List<CategorieOperations> liste = parametrageAppProvider.getCategories().await().indefinitely();

        assertEquals(1, liste.size());
        Set<SsCategorieOperations> ss = liste.getFirst().getListeSSCategories();
        assertEquals(1, ss.size(), "Seules les sous-catégories actives sont clonées");
        SsCategorieOperations clone = ss.iterator().next();
        assertEquals("actif", clone.getId());
        assertTrue(clone.isActif());
        // Parent réinjecté
        assertNotNull(clone.getCategorieParente());
        assertEquals("c1", clone.getCategorieParente().getId());
        assertEquals("Parent", clone.getCategorieParente().getLibelle());
    }

    @Test
    void testGetCategorieByIdSousCategorieAvecParent() {
        CategorieOperations source = cat("c1", "Parent", true, new HashSet<>(Set.of(
                ssCat("s1", "Sous 1", true), ssCat("s2", "Sous 2", true))));
        when(parametrageServiceProvider.chargeCategories()).thenReturn(Multi.createFrom().item(source));

        AbstractCategorieOperations res = parametrageAppProvider.getCategorieById("s2").await().indefinitely();

        assertInstanceOf(SsCategorieOperations.class, res);
        SsCategorieOperations ss = (SsCategorieOperations) res;
        assertEquals("Sous 2", ss.getLibelle());
        assertEquals("c1", ss.getCategorieParente().getId());
        assertEquals("Parent", ss.getCategorieParente().getLibelle());
    }

    @Test
    void testGetCategorieByIdSousCategorieInactiveNonTrouvee() {
        // Une sous-catégorie inactive est absente du résultat de getCategories → introuvable
        CategorieOperations source = cat("c1", "Parent", true, new HashSet<>(Set.of(
                ssCat("actif", "Actif", true), ssCat("inactif", "Inactif", false))));
        when(parametrageServiceProvider.chargeCategories()).thenReturn(Multi.createFrom().item(source));

        CompletionException exception = assertThrows(CompletionException.class,
                () -> parametrageAppProvider.getCategorieById("inactif").await().indefinitely());

        assertInstanceOf(DataNotFoundException.class, exception.getCause());
    }

    @Test
    void testGetCategoriesCopieDefensive() {
        SsCategorieOperations ssSource = ssCat("s1", "Sous", true);
        CategorieOperations source = cat("c1", "Parent", true, new HashSet<>(Set.of(ssSource)));
        when(parametrageServiceProvider.chargeCategories()).thenReturn(Multi.createFrom().item(source));

        List<CategorieOperations> liste = parametrageAppProvider.getCategories().await().indefinitely();
        CategorieOperations resultat = liste.getFirst();
        // Modification du résultat
        resultat.setLibelle("MODIFIE");
        resultat.setActif(false);
        resultat.getListeSSCategories().clear();

        assertNotSame(source, resultat, "Le résultat doit être une copie");
        assertEquals("Parent", source.getLibelle());
        assertTrue(source.isActif());
        assertEquals(1, source.getListeSSCategories().size());
        assertNull(ssSource.getCategorieParente(), "La source ne doit pas recevoir le parent réinjecté");
    }

    // ---------- Erreurs ----------

    @Test
    void testGetCategoriesErreurRepositoryPropagee() {
        MongoException erreur = new MongoException("Mongo KO");
        when(parametrageServiceProvider.chargeCategories()).thenReturn(Multi.createFrom().failure(erreur));

        MongoException lancee = assertThrows(MongoException.class,
                () -> parametrageAppProvider.getCategories().await().indefinitely());

        assertSame(erreur, lancee, "L'erreur du repository doit être propagée telle quelle");
    }

    @Test
    void testGetCategorieByIdErreurRepositoryPropageeSansDataNotFound() {
        MongoException erreur = new MongoException("Mongo KO");
        when(parametrageServiceProvider.chargeCategories()).thenReturn(Multi.createFrom().failure(erreur));

        MongoException lancee = assertThrows(MongoException.class,
                () -> parametrageAppProvider.getCategorieById("c1").await().indefinitely());

        assertSame(erreur, lancee, "Pas de DataNotFoundException à tort : l'erreur technique est propagée");
    }

}
