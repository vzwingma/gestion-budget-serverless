package io.github.vzwingma.finances.budget.serverless.services.operations.business;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IComptesDistantPort;
import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.BudgetNotFoundException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.ServiceDistantIndisponibleException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.UserAccessForbiddenException;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Tests de {@link ControleProprietaireService}
 */
class ControleProprietaireServiceTest {

    private IComptesDistantPort comptes;
    private ControleProprietaireService controle;

    @BeforeEach
    void setUp() {
        comptes = mock(IComptesDistantPort.class);
        controle = new ControleProprietaireService();
        controle.comptesService = comptes;
    }

    private void compte(String... logins) {
        CompteBancaire compte = new CompteBancaire();
        compte.setId("C_1");
        compte.setProprietaires(Arrays.stream(logins).map(login -> {
            CompteBancaire.Proprietaire proprietaire = new CompteBancaire.Proprietaire();
            proprietaire.setLogin(login);
            return proprietaire;
        }).toList());
        when(comptes.getCompteById("C_1")).thenReturn(Uni.createFrom().item(compte));
    }

    private static Throwable echec(Uni<?> uni) {
        Throwable erreur = assertThrows(Throwable.class, () -> uni.await().indefinitely());
        return erreur instanceof CompletionException ? erreur.getCause() : erreur;
    }

    @Test
    void chaqueProprietaireDUnCompteJointEstAutorise() {
        compte("a@b.com", "c@d.com");
        assertDoesNotThrow(() -> controle.verifierCompte("C_1", "a@b.com").await().indefinitely());
        assertDoesNotThrow(() -> controle.verifierBudget("C_1_2026_12", "c@d.com").await().indefinitely());
        verify(comptes, org.mockito.Mockito.times(2)).getCompteById("C_1");
    }

    @Test
    void nonProprietaire_403() {
        compte("a@b.com");
        assertInstanceOf(UserAccessForbiddenException.class, echec(controle.verifierCompte("C_1", "x@y.com")));
        assertInstanceOf(UserAccessForbiddenException.class, echec(controle.verifierBudget("C_1_2026_12", "x@y.com")));
        assertInstanceOf(UserAccessForbiddenException.class, echec(controle.verifierCompte("C_1", null)));
    }

    @Test
    void compteSansProprietaire_accessibleAPersonne() {
        CompteBancaire compte = new CompteBancaire();
        when(comptes.getCompteById("C_1")).thenReturn(Uni.createFrom().item(compte));
        assertInstanceOf(UserAccessForbiddenException.class, echec(controle.verifierCompte("C_1", "a@b.com")));
        compte.setProprietaires(List.of(new CompteBancaire.Proprietaire()));
        assertInstanceOf(UserAccessForbiddenException.class, echec(controle.verifierCompte("C_1", "a@b.com")));
    }

    @Test
    void idBudgetMalForme_404_sansAppelAuServiceComptes() {
        assertInstanceOf(BudgetNotFoundException.class, echec(controle.verifierBudget("nimportequoi", "a@b.com")));
        verifyNoInteractions(comptes);
    }

    @Test
    void serviceComptesIndisponible_erreurPropagee_jamaisAutorise() {
        when(comptes.getCompteById("C_1")).thenReturn(Uni.createFrom().failure(new ServiceDistantIndisponibleException("indisponible")));
        assertInstanceOf(ServiceDistantIndisponibleException.class, echec(controle.verifierCompte("C_1", "a@b.com")));
    }
}
