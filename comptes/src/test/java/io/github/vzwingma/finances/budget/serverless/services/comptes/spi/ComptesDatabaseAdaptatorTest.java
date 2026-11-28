package io.github.vzwingma.finances.budget.serverless.services.comptes.spi;

import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException;
import io.quarkus.mongodb.panache.reactive.ReactivePanacheQuery;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/**
 * AP004 T4.2-P (T4.3) : l'adaptateur Mongo des comptes implémente seul {@code ReactivePanacheMongoRepository} (le port {@code IComptesRepository}
 * est pur). Tests unitaires sans Mongo : les requêtes Panache sont mockées.
 *
 * @author QALvin
 */
class ComptesDatabaseAdaptatorTest {

    private ComptesDatabaseAdaptator adaptor;

    @BeforeEach
    void setup() {
        adaptor = spy(new ComptesDatabaseAdaptator());
    }

    private static CompteBancaire compte(String id, boolean actif) {
        CompteBancaire compte = new CompteBancaire();
        compte.setId(id);
        compte.setLibelle("Compte " + id);
        compte.setActif(actif);
        return compte;
    }

    private static Throwable cause(Throwable erreur) {
        return erreur instanceof CompletionException && erreur.getCause() != null ? erreur.getCause() : erreur;
    }

    @SuppressWarnings("unchecked")
    @Test
    void chargeComptes_streamDesComptes() {
        ReactivePanacheQuery<CompteBancaire> query = mock(ReactivePanacheQuery.class);
        when(query.stream()).thenReturn(Multi.createFrom().items(compte("C1", true), compte("C2", true)));
        doReturn(query).when(adaptor).findAll();

        List<CompteBancaire> comptes = adaptor.chargeComptes("user").collect().asList().await().indefinitely();

        assertEquals(List.of("C1", "C2"), comptes.stream().map(CompteBancaire::getId).toList());
    }

    @Test
    void chargeComptes_erreurDeConnexion_dataNotFound() {
        doThrow(new IllegalStateException("base indisponible")).when(adaptor).findAll();

        Throwable erreur = assertThrows(Throwable.class, () -> adaptor.chargeComptes("user").collect().asList().await().indefinitely());

        assertInstanceOf(DataNotFoundException.class, cause(erreur));
    }

    @SuppressWarnings("unchecked")
    @Test
    void chargeCompteParId_nominal() {
        ReactivePanacheQuery<CompteBancaire> query = mock(ReactivePanacheQuery.class);
        when(query.singleResult()).thenReturn(Uni.createFrom().item(compte("C1", true)));
        doReturn(query).when(adaptor).find(eq("_id"), eq("C1"));

        assertEquals("C1", adaptor.chargeCompteParId("C1", "user").await().indefinitely().getId());
    }

    @Test
    void chargeCompteParId_erreurDeConnexion_dataNotFound() {
        doThrow(new IllegalStateException("base indisponible")).when(adaptor).find(eq("_id"), eq("C1"));

        Throwable erreur = assertThrows(Throwable.class, () -> adaptor.chargeCompteParId("C1", "user").await().indefinitely());

        assertInstanceOf(DataNotFoundException.class, cause(erreur));
    }

    @SuppressWarnings("unchecked")
    @Test
    void isCompteActif_comptePresent_actif() {
        ReactivePanacheQuery<CompteBancaire> query = mock(ReactivePanacheQuery.class);
        when(query.singleResultOptional()).thenReturn(Uni.createFrom().item(Optional.of(compte("C1", true))));
        doReturn(query).when(adaptor).find(eq("id = ?1 and actif = ?2"), eq("C1"), eq(true));

        assertTrue(adaptor.isCompteActif("C1").await().indefinitely());
    }

    @SuppressWarnings("unchecked")
    @Test
    void isCompteActif_compteAbsent_inactif() {
        ReactivePanacheQuery<CompteBancaire> query = mock(ReactivePanacheQuery.class);
        when(query.singleResultOptional()).thenReturn(Uni.createFrom().item(Optional.empty()));
        doReturn(query).when(adaptor).find(eq("id = ?1 and actif = ?2"), eq("C9"), eq(true));

        assertFalse(adaptor.isCompteActif("C9").await().indefinitely());
    }

    @Test
    void isCompteActif_erreurDeConnexion_dataNotFound() {
        doThrow(new IllegalStateException("base indisponible")).when(adaptor).find(eq("id = ?1 and actif = ?2"), eq("C1"), eq(true));

        Throwable erreur = assertThrows(Throwable.class, () -> adaptor.isCompteActif("C1").await().indefinitely());

        assertInstanceOf(DataNotFoundException.class, cause(erreur));
    }
}
