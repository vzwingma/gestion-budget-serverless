package io.github.vzwingma.finances.budget.serverless.services.operations.test.aval;

import io.github.vzwingma.finances.budget.serverless.services.operations.spi.MongoDbTestResource;
import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.List;
import java.util.Map;

/**
 * Profil de test (AP004 T4.3) : MongoDB Testcontainers réel ({@link MongoDbTestResource}, Docker requis : CI) <b>et</b> clients REST pointant
 * vers les faux avals locaux ({@link FauxAval}). Permet des tests de bout en bout du verrou optimiste (adaptateur, service, ressource REST).
 * Base dédiée, Dev Services désactivé.
 */
public class ProfilMongoFauxAval implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of(
                "quarkus.mongodb.database", "operations-version-it",
                "quarkus.mongodb.devservices.enabled", "false",
                "quarkus.rest-client.comptes-service.url", "http://127.0.0.1:" + FauxAval.port(FauxAval.PROP_PORT_COMPTES),
                "quarkus.rest-client.parametrages-service.url", "http://127.0.0.1:" + FauxAval.port(FauxAval.PROP_PORT_PARAMETRAGES));
    }

    @Override
    public List<TestResourceEntry> testResources() {
        return List.of(new TestResourceEntry(MongoDbTestResource.class));
    }
}
