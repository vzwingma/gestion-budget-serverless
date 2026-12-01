package io.github.vzwingma.finances.budget.services.communs.business;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * AP004 T4.2-P (T4.3, option P2 « ports purs partiels » du plan 004, Phase 4 ; pas d'ADR dédié) : les ports de {@code business/ports} du module {@code communs} sont purs. Aucun n'importe ni ne
 * cite {@code io.quarkus.mongodb.panache}, {@code org.bson} ni {@code com.mongodb} : la persistance reste un détail de
 * l'adaptateur {@code spi}. Pas d'ArchUnit dans le projet : lecture des sources (le test s'exécute depuis le répertoire du module).
 *
 * @author QALvin
 */
class PortsPursArchitectureTest {

    private static final Path REPERTOIRE_PORTS = Path.of("src", "main", "java", "io/github/vzwingma/finances/budget/services/communs".replace('/', java.io.File.separatorChar), "business", "ports");

    private static final List<String> INTERDITS = List.of("io.quarkus.mongodb", "org.bson", "com.mongodb");

    @Test
    void aucunPortNImporteOuNeCiteUnTypeDePersistanceMongo() throws IOException {
        // communs ne porte aucun port à ce jour (répertoire absent du dépôt) : le garde-fou s'applique dès qu'un port y est ajouté
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(REPERTOIRE_PORTS), "aucun port dans communs");
        try (Stream<Path> fichiers = Files.list(REPERTOIRE_PORTS)) {
            List<Path> ports = fichiers.filter(f -> f.toString().endsWith(".java")).toList();
            for (Path port : ports) {
                String contenu = Files.readString(port);
                for (String interdit : INTERDITS) {
                    assertFalse(contenu.contains(interdit), "le port " + port.getFileName() + " ne doit pas référencer " + interdit);
                }
            }
        }
    }
}
