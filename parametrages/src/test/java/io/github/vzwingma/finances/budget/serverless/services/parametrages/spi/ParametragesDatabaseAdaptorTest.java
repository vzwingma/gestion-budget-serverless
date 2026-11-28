package io.github.vzwingma.finances.budget.serverless.services.parametrages.spi;

import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException;
import io.quarkus.mongodb.panache.reactive.ReactivePanacheQuery;
import io.smallrye.mutiny.Multi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/**
 * AP004 T4.2-P (T4.3) : l'adaptateur Mongo des paramétrages implémente seul {@code ReactivePanacheMongoRepository} (le port
 * {@code IParametragesRepository} est pur). Tests unitaires sans Mongo : la requête Panache est mockée.
 *
 * @author QALvin
 */
class ParametragesDatabaseAdaptorTest {

    private ParametragesDatabaseAdaptor adaptor;

    @BeforeEach
    void setup() {
        adaptor = spy(new ParametragesDatabaseAdaptor());
    }

    @SuppressWarnings("unchecked")
    @Test
    void chargeCategories_streamDesCategories() {
        CategorieOperations categorie = new CategorieOperations();
        categorie.setId("cat1");
        ReactivePanacheQuery<CategorieOperations> query = mock(ReactivePanacheQuery.class);
        when(query.stream()).thenReturn(Multi.createFrom().items(categorie));
        doReturn(query).when(adaptor).findAll();

        List<CategorieOperations> categories = adaptor.chargeCategories().collect().asList().await().indefinitely();

        assertEquals(List.of("cat1"), categories.stream().map(CategorieOperations::getId).toList());
    }

    @Test
    void chargeCategories_erreurDeConnexion_dataNotFound() {
        doThrow(new IllegalStateException("base indisponible")).when(adaptor).findAll();

        Throwable erreur = assertThrows(Throwable.class, () -> adaptor.chargeCategories().collect().asList().await().indefinitely());

        assertInstanceOf(DataNotFoundException.class, erreur instanceof CompletionException && erreur.getCause() != null ? erreur.getCause() : erreur);
    }
}
