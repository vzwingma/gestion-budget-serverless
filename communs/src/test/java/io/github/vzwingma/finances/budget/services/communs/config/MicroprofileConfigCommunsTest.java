package io.github.vzwingma.finances.budget.services.communs.config;

import io.github.vzwingma.finances.budget.services.communs.observabilite.MetricsLog;
import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AP004 T2.2 (R4, R6) : contenu du fichier {@code META-INF/microprofile-config.properties} de communs, lu tel quel.
 * Garde-fou contre une clé « sans préfixe » qui désactiverait Dev Services MongoDB ou ferait appeler Google pendant les
 * tests, et contre la perte du masquage du jeton par {@code OidcProvider}.
 */
class MicroprofileConfigCommunsTest {

    private static Properties charger() throws IOException {
        Properties proprietes = new Properties();
        try (InputStream flux = MicroprofileConfigCommunsTest.class.getClassLoader().getResourceAsStream("META-INF/microprofile-config.properties")) {
            assertNotNull(flux, "META-INF/microprofile-config.properties introuvable dans communs");
            proprietes.load(new InputStreamReader(flux, StandardCharsets.UTF_8));
        }
        return proprietes;
    }

    @Test
    void cleSansEffetEnTest_toujoursPrefixeeDevProd() throws IOException {
        Properties p = charger();
        for (String cle : new String[]{"quarkus.mongodb.connection-string", "quarkus.oidc.auth-server-url",
                "quarkus.http.cors.origins", "quarkus.http.cors.access-control-allow-credentials"}) {
            assertNull(p.getProperty(cle), cle + " ne doit jamais être défini sans préfixe de profil (R4)");
            assertNotNull(p.getProperty("%dev,prod." + cle), "%dev,prod." + cle + " attendu");
        }
        assertEquals("https://accounts.google.com", p.getProperty("%dev,prod.quarkus.oidc.auth-server-url"));
    }

    @Test
    void masquageDuJetonParOidcProvider() throws IOException {
        assertEquals("ERROR", charger().getProperty("quarkus.log.category.\"io.quarkus.oidc.runtime.OidcProvider\".level"));
    }

    @Test
    void contournement55278_etTimeoutsMongo() throws IOException {
        Properties p = charger();
        assertEquals("false", p.getProperty("quarkus.rest.jackson.optimization.enable-reflection-free-serializers"));
        assertEquals("5S", p.getProperty("quarkus.mongodb.server-selection-timeout"));
        assertEquals("3S", p.getProperty("quarkus.mongodb.connect-timeout"));
        assertEquals("8S", p.getProperty("quarkus.mongodb.read-timeout"));
    }

    @Test
    void cleQuiDoitResterDansLesModules() throws IOException {
        Properties p = charger();
        for (String cle : new String[]{"quarkus.application.name", "quarkus.http.port", "quarkus.oidc.info-public.tenant-paths"}) {
            assertNull(p.getProperty(cle), cle + " est propre à chaque module");
        }
    }

    @Test
    void categorieMetriques_infoPourTousLesProfils_independanteDeQuarkusLogLevel() throws IOException {
        String cle = "quarkus.log.category.\"" + MetricsLog.CATEGORIE + "\".level";
        Properties p = charger();
        assertEquals("INFO", p.getProperty(cle));
        // aucune variante par profil (SmallRye résout %profil.cle avant cle) ni référence à QUARKUS_LOG_LEVEL
        for (String nom : p.stringPropertyNames()) {
            if (nom.contains(MetricsLog.CATEGORIE)) {
                assertEquals(cle, nom, "la catégorie des métriques ne doit pas avoir de variante par profil");
                assertFalse(p.getProperty(nom).contains("QUARKUS_LOG_LEVEL"));
            }
        }
        // résolu par MicroProfile Config (profil test) : INFO
        assertEquals("INFO", ConfigProvider.getConfig().getValue(cle, String.class));
        assertEquals("io.github.vzwingma.finances.budget.metrics", MetricsLog.CATEGORIE);
    }

    // ====== AP004 T3.3 (ADR-010) : corrélation par awsTraceId, plus d'OpenTelemetry ======

    @Test
    void formatDeLog_afficheAwsTraceId_plusDeTraceIdSpanIdParentId() throws IOException {
        Properties p = charger();
        for (String cle : new String[]{"quarkus.log.console.format", "%prod.quarkus.log.console.format"}) {
            String format = p.getProperty(cle);
            assertNotNull(format, cle);
            assertTrue(format.contains("%X{awsTraceId}"), cle + " doit afficher le MDC awsTraceId : " + format);
            for (String interdit : new String[]{"traceId", "spanId", "parentId", "sampled"}) {
                assertFalse(format.contains("%X{" + interdit + "}"), cle + " ne doit plus afficher " + interdit + " (OpenTelemetry retiré) : " + format);
            }
        }
    }

    @Test
    void aucunePropriete_quarkusOtel_nimongodbMetrics_dansLaConfigurationDesModules() throws IOException {
        List<Path> fichiers = new ArrayList<>();
        // communs (classpath) puis les modules frères, lus depuis les sources (surefire : répertoire courant = module)
        for (String module : new String[]{"comptes", "operations", "parametrages", "utilisateurs"}) {
            Path fichier = Path.of("..", module, "src", "main", "resources", "application.properties");
            if (Files.exists(fichier)) {
                fichiers.add(fichier);
            }
        }
        List<Properties> configurations = new ArrayList<>();
        configurations.add(charger());
        for (Path fichier : fichiers) {
            Properties p = new Properties();
            try (var flux = Files.newBufferedReader(fichier, StandardCharsets.UTF_8)) {
                p.load(flux);
            }
            configurations.add(p);
        }
        for (Properties p : configurations) {
            for (String cle : p.stringPropertyNames()) {
                assertFalse(cle.contains("quarkus.otel"), "propriété OpenTelemetry résiduelle : " + cle);
                assertFalse(cle.contains("mongodb.metrics"), "propriété de métriques MongoDB résiduelle : " + cle);
                assertFalse(cle.contains("opentelemetry"), "propriété OpenTelemetry résiduelle : " + cle);
            }
        }
    }
}
