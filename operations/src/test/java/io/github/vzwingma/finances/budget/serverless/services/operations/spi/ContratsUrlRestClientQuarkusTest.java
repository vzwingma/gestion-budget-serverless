package io.github.vzwingma.finances.budget.serverless.services.operations.spi;

import com.sun.net.httpserver.HttpServer;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IComptesDistantPort;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IParametragesDistantPort;
import io.quarkus.cache.Cache;
import io.quarkus.cache.CacheName;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Preuve P-URL : le remplacement des variables de chemin ({@code /{idCompte}}, {@code /{idCategorie}}) des clients REST
 * produit l'URL attendue, sans accolade ni encodage d'accolade, face a un faux aval JDK {@link HttpServer}
 * qui enregistre les chemins bruts recus (WireMock n'est pas une dependance du projet).
 */
@QuarkusTest
@TestProfile(ContratsUrlRestClientQuarkusTest.ProfilFauxAval.class)
class ContratsUrlRestClientQuarkusTest {

    // Proprietes systeme : profil et test peuvent etre charges par des classloaders differents
    private static final int PORT_COMPTES = port("test.url.port.comptes");
    private static final int PORT_PARAMETRAGES = port("test.url.port.parametrages");

    public static class ProfilFauxAval implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "quarkus.rest-client.comptes-service.url", "http://127.0.0.1:" + PORT_COMPTES,
                    "quarkus.rest-client.parametrages-service.url", "http://127.0.0.1:" + PORT_PARAMETRAGES);
        }
    }

    @Inject
    @RestClient
    IComptesRestClient comptesClient;

    @Inject
    @RestClient
    IParametragesRestClient parametragesClient;

    @Inject
    IComptesDistantPort comptesPort;

    @Inject
    IParametragesDistantPort parametragesPort;

    @CacheName(IParametragesRestClient.CATEGORIES_CACHE)
    Cache cacheCategories;

    private final List<String> requetesComptes = new CopyOnWriteArrayList<>();
    private final List<String> requetesParametrages = new CopyOnWriteArrayList<>();
    private HttpServer serveurComptes;
    private HttpServer serveurParametrages;

    @BeforeEach
    void setup() throws IOException {
        cacheCategories.invalidateAll().await().indefinitely();
        serveurComptes = demarrer(PORT_COMPTES, requetesComptes, "{\"id\":\"C1\",\"libelle\":\"Compte\",\"actif\":true}");
        serveurParametrages = demarrer(PORT_PARAMETRAGES, requetesParametrages, "{\"id\":\"X\",\"libelle\":\"Sous cat\"}");
    }

    @AfterEach
    void teardown() {
        serveurComptes.stop(0);
        serveurParametrages.stop(0);
    }

    @Test
    void clientComptes_getCompteById_variableRemplacee() {
        assertNotNull(comptesClient.getCompteById("C1").await().indefinitely());

        assertEquals(List.of("/comptes/v2/C1"), requetesComptes, "chemin brut recu par l'aval");
        assertAucuneAccolade(requetesComptes);
    }

    @Test
    void clientParametrages_getSsCategorieParId_variableRemplacee() {
        assertNotNull(parametragesClient.getSsCategorieParId("X").await().indefinitely());

        assertEquals(List.of("/parametres/v2/categories/X"), requetesParametrages, "chemin brut recu par l'aval");
        assertAucuneAccolade(requetesParametrages);
    }

    @Test
    void portComptes_getCompteById_variableRemplacee() {
        assertNotNull(comptesPort.getCompteById("C1").await().indefinitely());

        assertEquals(List.of("/comptes/v2/C1"), requetesComptes);
        assertAucuneAccolade(requetesComptes);
    }

    @Test
    void portParametrages_getSsCategorieParId_variableRemplacee() {
        cacheCategories.invalidateAll().await().indefinitely();
        assertNotNull(parametragesPort.getSsCategorieParId("X").await().indefinitely());

        assertEquals(List.of("/parametres/v2/categories/X"), requetesParametrages);
        assertAucuneAccolade(requetesParametrages);
    }

    private static void assertAucuneAccolade(List<String> chemins) {
        assertFalse(chemins.isEmpty(), "au moins une requete attendue");
        for (String chemin : chemins) {
            assertFalse(chemin.contains("{") || chemin.contains("}"), "accolade dans " + chemin);
            String minuscule = chemin.toLowerCase();
            assertFalse(minuscule.contains("%7b") || minuscule.contains("%7d"), "accolade encodee dans " + chemin);
        }
    }

    private static HttpServer demarrer(int port, List<String> chemins, String corps) throws IOException {
        HttpServer serveur = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        serveur.createContext("/", exchange -> {
            try {
                // getRawPath : chemin brut tel que recu (pas de decodage)
                chemins.add(exchange.getRequestURI().getRawPath());
                byte[] octets = corps.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, octets.length);
                exchange.getResponseBody().write(octets);
            } finally {
                exchange.close();
            }
        });
        serveur.start();
        return serveur;
    }

    private static synchronized int port(String propriete) {
        Integer existant = Integer.getInteger(propriete);
        if (existant != null) {
            return existant;
        }
        try (ServerSocket s = new ServerSocket(0)) {
            System.setProperty(propriete, String.valueOf(s.getLocalPort()));
            return s.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
