package io.github.vzwingma.finances.budget.services.communs.contrats;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Valeurs figées du contrat d'API comptes (partagé exposition REST / client REST).
 */
class TestComptesContrat {

    @Test
    void valeursDuContrat() {
        assertEquals("/comptes/v2", ComptesContrat.COMPTES_BASE);
        assertEquals("idCompte", ComptesContrat.PARAM_ID_COMPTE);
        assertEquals("/{idCompte}", ComptesContrat.COMPTES_ID, "template : une seule paire d'accolades, nom = PARAM_ID_COMPTE");
    }

    @Test
    void templateReferencePARAM_unSeulPlaceholder() {
        assertEquals("/{" + ComptesContrat.PARAM_ID_COMPTE + "}", ComptesContrat.COMPTES_ID);
        assertEquals(1, ComptesContrat.COMPTES_ID.chars().filter(c -> c == '{').count());
        assertEquals(1, ComptesContrat.COMPTES_ID.chars().filter(c -> c == '}').count());
    }
}
