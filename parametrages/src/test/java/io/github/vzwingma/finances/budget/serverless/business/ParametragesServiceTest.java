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

import java.util.HashSet;
import java.util.List;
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

}
