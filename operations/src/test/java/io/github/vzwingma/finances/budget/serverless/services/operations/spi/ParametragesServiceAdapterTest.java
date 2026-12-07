package io.github.vzwingma.finances.budget.serverless.services.operations.spi;

import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.model.SsCategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.ServiceDistantIndisponibleException;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.concurrent.CompletionException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Tests unitaires de {@link ParametragesServiceAdapter} : délégation pure vers {@link IParametragesRestClient}
 * (client mocké : retry, cache et traduction des erreurs relèvent du client, pas de l'adaptateur).
 */
class ParametragesServiceAdapterTest {

    private IParametragesRestClient parametragesRestClient;
    private ParametragesServiceAdapter adapter;

    @BeforeEach
    void setup() {
        parametragesRestClient = mock(IParametragesRestClient.class);
        adapter = new ParametragesServiceAdapter();
        adapter.parametragesRestClient = parametragesRestClient;
    }

    // ---------- getSsCategorieParId ----------

    @Test
    void getSsCategorieParId_delegueEtRetourneLaValeurIdentique() {
        SsCategorieOperations ssCategorie = new SsCategorieOperations();
        when(parametragesRestClient.getSsCategorieParId("SC1")).thenReturn(Uni.createFrom().item(ssCategorie));

        SsCategorieOperations resultat = adapter.getSsCategorieParId("SC1").await().indefinitely();

        assertSame(ssCategorie, resultat);
        verify(parametragesRestClient, times(1)).getSsCategorieParId("SC1");
        verifyNoMoreInteractions(parametragesRestClient);
    }

    @Test
    void getSsCategorieParId_404_dataNotFoundPropageeTelleQuelle() {
        DataNotFoundException erreur = new DataNotFoundException("catégorie inconnue");
        when(parametragesRestClient.getSsCategorieParId("X")).thenReturn(Uni.createFrom().failure(erreur));

        CompletionException ex = assertThrows(CompletionException.class,
                () -> adapter.getSsCategorieParId("X").await().indefinitely());

        assertSame(erreur, ex.getCause(), "Exception du client propagée telle quelle (cause du CompletionException de await)");
        verify(parametragesRestClient, times(1)).getSsCategorieParId("X");
        verifyNoMoreInteractions(parametragesRestClient);
    }

    @Test
    void getSsCategorieParId_503_serviceIndisponiblePropageeAppelUnique() {
        ServiceDistantIndisponibleException erreur = new ServiceDistantIndisponibleException("parametrages indisponible");
        when(parametragesRestClient.getSsCategorieParId("SC1")).thenReturn(Uni.createFrom().failure(erreur));

        CompletionException ex = assertThrows(CompletionException.class,
                () -> adapter.getSsCategorieParId("SC1").await().indefinitely());

        assertSame(erreur, ex.getCause(), "Exception du client propagée telle quelle (cause du CompletionException de await)");
        verify(parametragesRestClient, times(1)).getSsCategorieParId("SC1");
        verifyNoMoreInteractions(parametragesRestClient);
    }

    @Test
    void getSsCategorieParId_transitoire_propageeAppelUnique() {
        ServiceDistantTransitoireException erreur = new ServiceDistantTransitoireException("503 transitoire");
        when(parametragesRestClient.getSsCategorieParId("SC1")).thenReturn(Uni.createFrom().failure(erreur));

        CompletionException ex = assertThrows(CompletionException.class,
                () -> adapter.getSsCategorieParId("SC1").await().indefinitely());

        assertSame(erreur, ex.getCause(), "Exception du client propagée telle quelle (cause du CompletionException de await)");
        verify(parametragesRestClient, times(1)).getSsCategorieParId("SC1");
        verifyNoMoreInteractions(parametragesRestClient);
    }

    @Test
    void getSsCategorieParId_idNullTransmisTelQuel() {
        when(parametragesRestClient.getSsCategorieParId(null)).thenReturn(Uni.createFrom().nullItem());

        assertNull(adapter.getSsCategorieParId(null).await().indefinitely());

        verify(parametragesRestClient).getSsCategorieParId(null);
        verifyNoMoreInteractions(parametragesRestClient);
    }

    @Test
    void getSsCategorieParId_idVideTransmisTelQuel() {
        SsCategorieOperations ssCategorie = new SsCategorieOperations();
        when(parametragesRestClient.getSsCategorieParId("")).thenReturn(Uni.createFrom().item(ssCategorie));

        assertSame(ssCategorie, adapter.getSsCategorieParId("").await().indefinitely());

        verify(parametragesRestClient).getSsCategorieParId("");
        verifyNoMoreInteractions(parametragesRestClient);
    }

    // ---------- getCategories ----------

    @Test
    void getCategories_delegueEtRetourneLaListeIdentique() {
        List<CategorieOperations> categories = List.of(new CategorieOperations(), new CategorieOperations());
        when(parametragesRestClient.getCategories()).thenReturn(Uni.createFrom().item(categories));

        List<CategorieOperations> resultat = adapter.getCategories().await().indefinitely();

        assertSame(categories, resultat);
        verify(parametragesRestClient, times(1)).getCategories();
        verifyNoMoreInteractions(parametragesRestClient);
    }

    @Test
    void getCategories_listeVideRetourneeTelleQuelle() {
        List<CategorieOperations> vide = List.of();
        when(parametragesRestClient.getCategories()).thenReturn(Uni.createFrom().item(vide));

        assertSame(vide, adapter.getCategories().await().indefinitely());

        verify(parametragesRestClient, times(1)).getCategories();
        verifyNoMoreInteractions(parametragesRestClient);
    }

    @Test
    void getCategories_404_dataNotFoundPropageeTelleQuelle() {
        DataNotFoundException erreur = new DataNotFoundException("aucune catégorie");
        when(parametragesRestClient.getCategories()).thenReturn(Uni.createFrom().failure(erreur));

        CompletionException ex = assertThrows(CompletionException.class,
                () -> adapter.getCategories().await().indefinitely());

        assertSame(erreur, ex.getCause(), "Exception du client propagée telle quelle (cause du CompletionException de await)");
        verify(parametragesRestClient, times(1)).getCategories();
        verifyNoMoreInteractions(parametragesRestClient);
    }

    @Test
    void getCategories_503_serviceIndisponiblePropageeAppelUnique() {
        ServiceDistantIndisponibleException erreur = new ServiceDistantIndisponibleException("parametrages indisponible");
        when(parametragesRestClient.getCategories()).thenReturn(Uni.createFrom().failure(erreur));

        CompletionException ex = assertThrows(CompletionException.class,
                () -> adapter.getCategories().await().indefinitely());

        assertSame(erreur, ex.getCause(), "Exception du client propagée telle quelle (cause du CompletionException de await)");
        verify(parametragesRestClient, times(1)).getCategories();
        verifyNoMoreInteractions(parametragesRestClient);
    }

    @Test
    void getCategories_transitoire_propageeAppelUnique() {
        ServiceDistantTransitoireException erreur = new ServiceDistantTransitoireException("503 transitoire");
        when(parametragesRestClient.getCategories()).thenReturn(Uni.createFrom().failure(erreur));

        CompletionException ex = assertThrows(CompletionException.class,
                () -> adapter.getCategories().await().indefinitely());

        assertSame(erreur, ex.getCause(), "Exception du client propagée telle quelle (cause du CompletionException de await)");
        verify(parametragesRestClient, times(1)).getCategories();
        verifyNoMoreInteractions(parametragesRestClient);
    }
}
