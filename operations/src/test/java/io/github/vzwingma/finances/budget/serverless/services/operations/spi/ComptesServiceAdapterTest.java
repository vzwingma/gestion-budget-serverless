package io.github.vzwingma.finances.budget.serverless.services.operations.spi;

import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.ServiceDistantIndisponibleException;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Tests unitaires de {@link ComptesServiceAdapter} : délégation pure vers {@link IComptesRestClient}
 * (le client REST est mocké : retry, cache et traduction des erreurs relèvent du client, pas de l'adaptateur).
 */
class ComptesServiceAdapterTest {

    private IComptesRestClient comptesRestClient;
    private ComptesServiceAdapter adapter;

    @BeforeEach
    void setup() {
        comptesRestClient = mock(IComptesRestClient.class);
        adapter = new ComptesServiceAdapter();
        adapter.comptesRestClient = comptesRestClient;
    }

    @Test
    void getCompteById_delegueAuClientEtRetourneLaValeurIdentique() {
        CompteBancaire compte = new CompteBancaire();
        when(comptesRestClient.getCompteById("C1")).thenReturn(Uni.createFrom().item(compte));

        CompteBancaire resultat = adapter.getCompteById("C1").await().indefinitely();

        assertSame(compte, resultat, "Le compte du client doit être retourné tel quel");
        verify(comptesRestClient, org.mockito.Mockito.times(1)).getCompteById("C1");
        verifyNoMoreInteractions(comptesRestClient);
    }

    @Test
    void getCompteById_deuxLecturesDansLaRequete_unSeulAppel_saufApresEchec() {
        when(comptesRestClient.getCompteById("C1"))
                .thenReturn(Uni.createFrom().failure(new ServiceDistantIndisponibleException("indisponible")))
                .thenReturn(Uni.createFrom().item(new CompteBancaire()));

        assertThrows(CompletionException.class, () -> adapter.getCompteById("C1").await().indefinitely());
        CompteBancaire premier = adapter.getCompteById("C1").await().indefinitely();
        assertSame(premier, adapter.getCompteById("C1").await().indefinitely());

        verify(comptesRestClient, org.mockito.Mockito.times(2)).getCompteById("C1");
    }

    @Test
    void getCompteById_404_dataNotFoundPropageeTelleQuelle() {
        DataNotFoundException erreur = new DataNotFoundException("compte inconnu");
        when(comptesRestClient.getCompteById("INCONNU")).thenReturn(Uni.createFrom().failure(erreur));

        CompletionException ex = assertThrows(CompletionException.class,
                () -> adapter.getCompteById("INCONNU").await().indefinitely());

        assertSame(erreur, ex.getCause(), "Exception du client propagée telle quelle (cause du CompletionException de await)");
        verify(comptesRestClient, org.mockito.Mockito.times(1)).getCompteById("INCONNU");
        verifyNoMoreInteractions(comptesRestClient);
    }

    @Test
    void getCompteById_503_serviceIndisponiblePropageeAppelUnique() {
        ServiceDistantIndisponibleException erreur = new ServiceDistantIndisponibleException("comptes indisponible");
        when(comptesRestClient.getCompteById("C1")).thenReturn(Uni.createFrom().failure(erreur));

        CompletionException ex = assertThrows(CompletionException.class,
                () -> adapter.getCompteById("C1").await().indefinitely());

        assertSame(erreur, ex.getCause(), "Exception du client propagée telle quelle (cause du CompletionException de await)");
        // Pas de retry dans l'adaptateur : un seul appel client
        verify(comptesRestClient, org.mockito.Mockito.times(1)).getCompteById("C1");
        verifyNoMoreInteractions(comptesRestClient);
    }

    @Test
    void getCompteById_transitoire_propageeAppelUnique() {
        ServiceDistantTransitoireException erreur = new ServiceDistantTransitoireException("503 transitoire");
        when(comptesRestClient.getCompteById("C1")).thenReturn(Uni.createFrom().failure(erreur));

        CompletionException ex = assertThrows(CompletionException.class,
                () -> adapter.getCompteById("C1").await().indefinitely());

        assertSame(erreur, ex.getCause(), "Exception du client propagée telle quelle (cause du CompletionException de await)");
        verify(comptesRestClient, org.mockito.Mockito.times(1)).getCompteById("C1");
        verifyNoMoreInteractions(comptesRestClient);
    }

    @Test
    void getCompteById_idNullTransmisTelQuel() {
        when(comptesRestClient.getCompteById(null)).thenReturn(Uni.createFrom().nullItem());

        assertNull(adapter.getCompteById(null).await().indefinitely());

        verify(comptesRestClient).getCompteById(null);
        verifyNoMoreInteractions(comptesRestClient);
    }

    @Test
    void getCompteById_idVideTransmisTelQuel() {
        CompteBancaire compte = new CompteBancaire();
        when(comptesRestClient.getCompteById("")).thenReturn(Uni.createFrom().item(compte));

        assertSame(compte, adapter.getCompteById("").await().indefinitely());

        verify(comptesRestClient).getCompteById("");
        verifyNoMoreInteractions(comptesRestClient);
    }
}
