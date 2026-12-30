package io.github.vzwingma.finances.budget.serverless.services.operations.test.data;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.ControleProprietaireService;
import io.quarkus.test.junit.QuarkusMock;
import io.smallrye.mutiny.Uni;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Pour les tests REST dont le service métier est mocké : l'utilisateur est propriétaire de tous les comptes.
 * Le contrôle réel est couvert par {@code ControleProprietaireServiceTest} et {@code ProprieteComptesEndToEndTest}.
 */
public final class MockControleProprietaire {

    private MockControleProprietaire() {
    }

    public static void installerToujoursProprietaire() {
        ControleProprietaireService controle = mock(ControleProprietaireService.class);
        when(controle.estProprietaire(any(), any())).thenReturn(Uni.createFrom().item(true));
        when(controle.verifierCompte(any(), any())).thenReturn(Uni.createFrom().voidItem());
        when(controle.verifierBudget(any(), any())).thenReturn(Uni.createFrom().voidItem());
        QuarkusMock.installMockForType(controle, ControleProprietaireService.class);
    }
}
