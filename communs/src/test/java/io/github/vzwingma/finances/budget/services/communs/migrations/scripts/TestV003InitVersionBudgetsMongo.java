package io.github.vzwingma.finances.budget.services.communs.migrations.scripts;

import com.mongodb.client.model.Filters;
import io.github.vzwingma.finances.budget.services.communs.migrations.MigrationRecord;
import io.github.vzwingma.finances.budget.services.communs.migrations.MigrationRepository;
import io.quarkus.mongodb.reactive.ReactiveMongoClient;
import io.quarkus.mongodb.reactive.ReactiveMongoCollection;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import org.bson.Document;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AP004 T4.3 : {@link V003_InitVersionBudgets} contre un vrai MongoDB (Quarkus Dev Services, Docker requis : exécuté par la CI,
 * exclu du profil {@code ci-sans-mongo}). Documents sans {@code version} initialisés à 0, document déjà à 5 conservé, rejeu sans
 * effet (idempotence), et exécution par le runner ADR-006 dans l'ordre V001 &lt; V002 &lt; V003.
 * <p>
 * Chaque test crée ses documents avec un identifiant unique et les supprime un par un (jamais de suppression globale : la collection
 * {@code budgets} de la base de test peut être partagée avec d'autres classes).
 *
 * @author QALvin
 */
@QuarkusTest
class TestV003InitVersionBudgetsMongo {

    @Inject
    ReactiveMongoClient mongoClient;

    @Inject
    V003_InitVersionBudgets migration;

    @Inject
    MigrationRepository migrationRepository;

    @ConfigProperty(name = "quarkus.mongodb.database")
    String nomBase;

    private final List<String> idsCrees = new ArrayList<>();

    private ReactiveMongoCollection<Document> budgets() {
        return mongoClient.getDatabase(nomBase).getCollection("budgets", Document.class);
    }

    private String insere(Document extra) {
        // idCompteBancaire distinct : l'index {idCompteBancaire, annee, mois} de V002 n'est pas unique, mais on évite toute collision
        String id = "v3_" + UUID.randomUUID().toString().substring(0, 8) + "_2026_1";
        Document doc = new Document("_id", id).append("idCompteBancaire", id).append("annee", 2026).append("mois", "JANUARY").append("actif", true);
        extra.forEach(doc::append);
        budgets().insertOne(doc).await().indefinitely();
        idsCrees.add(id);
        return id;
    }

    private Document lit(String id) {
        return budgets().find(Filters.eq("_id", id)).collect().first().await().indefinitely();
    }

    private Uni<List<String>> attendV003() {
        return migrationRepository.listerVersionsAppliquees()
                .onItem().transformToUni(appliquees -> appliquees.contains("V003")
                        ? Uni.createFrom().item(appliquees)
                        : Uni.createFrom().voidItem().onItem().delayIt().by(Duration.ofMillis(200))
                                .chain(this::attendV003));
    }

    @BeforeEach
    void init() {
        idsCrees.clear();
    }

    @AfterEach
    void nettoie() {
        idsCrees.forEach(id -> budgets().deleteOne(Filters.eq("_id", id)).await().indefinitely());
    }

    @Test
    void documentsSansVersion_passentAZero() {
        String sansChamp = insere(new Document());
        String autreSansChamp = insere(new Document("soldes", new Document("soldeAtMaintenant", 12.5)));

        migration.migrate().await().indefinitely();

        assertEquals(0L, ((Number) lit(sansChamp).get("version")).longValue());
        Document autre = lit(autreSansChamp);
        assertEquals(0L, ((Number) autre.get("version")).longValue());
        // le reste du document est intact
        assertEquals(12.5, autre.get("soldes", Document.class).getDouble("soldeAtMaintenant"));
        assertEquals(true, autre.getBoolean("actif"));
    }

    @Test
    void documentDejaVersionne_resteInchange() {
        String id = insere(new Document("version", 5L));

        migration.migrate().await().indefinitely();

        assertEquals(5L, ((Number) lit(id).get("version")).longValue(), "une version incrémentée par une écriture ne doit jamais être réinitialisée");
    }

    @Test
    void rejeu_estIdempotent() {
        String sansChamp = insere(new Document());
        String versionne = insere(new Document("version", 7L));

        migration.migrate().await().indefinitely();
        Document apresPremier = lit(sansChamp);
        // une écriture applicative incrémente la version entre deux exécutions
        budgets().updateOne(Filters.eq("_id", sansChamp), new Document("$inc", new Document("version", 1L))).await().indefinitely();
        migration.migrate().await().indefinitely();
        migration.migrate().await().indefinitely();

        assertEquals(0L, ((Number) apresPremier.get("version")).longValue());
        assertEquals(1L, ((Number) lit(sansChamp).get("version")).longValue(), "le rejeu ne doit pas ramener la version à 0");
        assertEquals(7L, ((Number) lit(versionne).get("version")).longValue());
    }

    @Test
    void runnerAdr006_appliqueV001V002V003_dansLOrdre() {
        // Le runner s'exécute de façon asynchrone au démarrage : attente (bornée) de la finalisation de V003
        List<String> versions = attendV003().await().atMost(Duration.ofSeconds(20));
        assertTrue(versions.containsAll(List.of("V001", "V002", "V003")), "versions appliquées : " + versions);

        MigrationRecord v1 = migrationRepository.findById("V001").await().indefinitely();
        MigrationRecord v2 = migrationRepository.findById("V002").await().indefinitely();
        MigrationRecord v3 = migrationRepository.findById("V003").await().indefinitely();
        assertNotNull(v3);
        assertEquals(MigrationRecord.MigrationStatutEnum.SUCCES, v3.getStatut());
        assertFalse(v2.getDateExecution().isBefore(v1.getDateExecution()), "V002 ne doit pas précéder V001");
        assertFalse(v3.getDateExecution().isBefore(v2.getDateExecution()), "V003 ne doit pas précéder V002");
    }
}
