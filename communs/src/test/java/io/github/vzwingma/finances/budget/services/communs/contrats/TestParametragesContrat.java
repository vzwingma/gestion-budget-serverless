package io.github.vzwingma.finances.budget.services.communs.contrats;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Valeurs figées du contrat d'API paramétrages (partagé exposition REST / client REST).
 */
class TestParametragesContrat {

    @Test
    void valeursDuContrat() {
        assertEquals("/parametres/v2", ParametragesContrat.PARAMS_BASE);
        assertEquals("/categories", ParametragesContrat.PARAMS_CATEGORIES);
        assertEquals("idCategorie", ParametragesContrat.PARAM_ID_CATEGORIE);
        assertEquals("/{idCategorie}", ParametragesContrat.PARAMS_CATEGORIE_ID);
    }

    @Test
    void templateUnSeulPlaceholder_cheminCompletDeLaSsCategorie() {
        assertEquals("/{" + ParametragesContrat.PARAM_ID_CATEGORIE + "}", ParametragesContrat.PARAMS_CATEGORIE_ID);
        assertEquals(1, ParametragesContrat.PARAMS_CATEGORIE_ID.chars().filter(c -> c == '{').count());
        assertEquals("/parametres/v2/categories/{idCategorie}",
                ParametragesContrat.PARAMS_BASE + ParametragesContrat.PARAMS_CATEGORIES + ParametragesContrat.PARAMS_CATEGORIE_ID);
    }
}
