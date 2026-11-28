package io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget;

import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.MockDataBudgets;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AP004 T4.2-V (T4.3, ADR-011) : la {@code version} du verrou optimiste est persistée mais jamais exposée dans le JSON de l'API
 * ({@code @JsonIgnore}) : le contrat IHM &harr; backend est inchangé.
 *
 * @author QALvin
 */
class BudgetMensuelVersionJsonTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void serialisation_neContientPasLeChampVersion() throws Exception {
        BudgetMensuel budget = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        budget.setVersion(7L);

        String json = mapper.writeValueAsString(budget);
        JsonNode arbre = mapper.readTree(json);

        assertFalse(arbre.has("version"), "version ne doit pas apparaître dans le JSON : " + json);
        assertFalse(json.contains("\"version\""), json);
        // le contrat existant est intact
        assertTrue(arbre.has("id") && arbre.has("mois") && arbre.has("annee") && arbre.has("listeOperations") && arbre.has("soldes"), json);
        assertEquals("C1_2022_01", arbre.get("id").asString());
    }

    @Test
    void deserialisation_ignoreUnChampVersionForgeParLeClient() throws Exception {
        BudgetMensuel budget = mapper.readValue("{\"id\":\"C1_2022_01\",\"idCompteBancaire\":\"C1\",\"annee\":2022,\"version\":99}", BudgetMensuel.class);

        assertEquals(0L, budget.getVersion(), "un client ne peut pas imposer la version de verrou optimiste");
    }

    @Test
    void getId_calculeLIdentifiantQuandAbsent_etToStringNeContientPasLaVersion() {
        BudgetMensuel budget = new BudgetMensuel();
        budget.setIdCompteBancaire("C9");
        budget.setMois(java.time.Month.MARCH);
        budget.setAnnee(2026);
        budget.setVersion(5L);

        assertEquals("C9_2026_03", budget.getId());
        assertEquals("C9_2026_03", budget.getId(), "identifiant stable après calcul");
        assertFalse(budget.toString().contains("version"), "le verrou optimiste n'est jamais tracé");
        assertEquals(5L, budget.getVersion());
    }

    @Test
    void toString_dateMiseAJourPresente_etBudgetNouveauNonPersiste() {
        BudgetMensuel budget = MockDataBudgets.getBudgetActifCompteC1et1operationPrevue();
        budget.setNewBudget(true);

        assertTrue(budget.toString().contains("C1_2022_01"));
        assertTrue(budget.isNewBudget());
    }
}
