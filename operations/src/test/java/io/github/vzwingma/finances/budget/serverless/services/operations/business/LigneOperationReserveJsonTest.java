package io.github.vzwingma.finances.budget.serverless.services.operations.business;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.ReserveAlerteEnum;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Contrat JSON de la réserve (plan 013) : champ optionnel, rétrocompatible.
 */
class LigneOperationReserveJsonTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void operationNormale_neSerialisePasDeReserveUtile() {
        JsonNode n = mapper.valueToTree(new LigneOperation());
        assertTrue(!n.has("reserve") || n.get("reserve").isNull());
    }

    @Test
    void reserve_serialiseRestantEtAlerte() {
        LigneOperation op = new LigneOperation();
        op.setReserve(new LigneOperation.Reserve());
        op.getReserve().setRestant(180D);
        op.getReserve().setAlerte(ReserveAlerteEnum.PRE_ALERTE);
        JsonNode n = mapper.valueToTree(op);
        assertEquals(180D, n.get("reserve").get("restant").asDouble());
        assertEquals("PRE_ALERTE", n.get("reserve").get("alerte").asString());
    }

    @Test
    void deserialisation_ancienJsonSansReserve_etAvecReserveVide() {
        LigneOperation sans = mapper.readValue("{\"id\":\"a\",\"valeur\":-5.0}", LigneOperation.class);
        assertNull(sans.getReserve());
        LigneOperation avec = mapper.readValue("{\"id\":\"b\",\"valeur\":-300.0,\"reserve\":{}}", LigneOperation.class);
        assertNotNull(avec.getReserve());
        assertEquals(ReserveAlerteEnum.AUCUNE, avec.getReserve().getAlerte());
    }
}
