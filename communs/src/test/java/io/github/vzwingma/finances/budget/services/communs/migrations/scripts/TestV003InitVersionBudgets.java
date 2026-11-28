package io.github.vzwingma.finances.budget.services.communs.migrations.scripts;

import com.mongodb.MongoClientSettings;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.result.UpdateResult;
import io.quarkus.mongodb.reactive.ReactiveMongoClient;
import io.quarkus.mongodb.reactive.ReactiveMongoCollection;
import io.quarkus.mongodb.reactive.ReactiveMongoDatabase;
import io.smallrye.mutiny.Uni;
import org.bson.BsonDocument;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests unitaires (sans Mongo ni Docker) de {@link V003_InitVersionBudgets} : le client Mongo est mocké. Le comportement réel
 * (documents sans {@code version}, document déjà à 5, idempotence, runner ADR-006) est couvert par {@code TestV003InitVersionBudgetsMongo}.
 *
 * @author QALvin
 */
class TestV003InitVersionBudgets {

    private ReactiveMongoCollection<Document> budgets;
    private V003_InitVersionBudgets migration;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setup() {
        ReactiveMongoClient client = mock(ReactiveMongoClient.class);
        ReactiveMongoDatabase base = mock(ReactiveMongoDatabase.class);
        budgets = mock(ReactiveMongoCollection.class);
        when(client.getDatabase("ma-base")).thenReturn(base);
        when(base.getCollection("budgets", Document.class)).thenReturn(budgets);
        migration = new V003_InitVersionBudgets(client, "ma-base");
    }

    private static String json(Bson bson) {
        return bson.toBsonDocument(BsonDocument.class, MongoClientSettings.getDefaultCodecRegistry()).toJson();
    }

    @Test
    void identite_V003_avecDescription() {
        assertEquals("V003", migration.version());
        assertFalse(migration.description().isBlank());
    }

    @Test
    void migrate_ciblesUniquementLesDocumentsSansVersion_etPoseZero() {
        when(budgets.updateMany(any(Bson.class), any(Bson.class))).thenReturn(Uni.createFrom().item(UpdateResult.acknowledged(3, 3L, null)));

        migration.migrate().await().indefinitely();

        ArgumentCaptor<Bson> filtre = ArgumentCaptor.forClass(Bson.class);
        ArgumentCaptor<Bson> miseAJour = ArgumentCaptor.forClass(Bson.class);
        verify(budgets).updateMany(filtre.capture(), miseAJour.capture());
        // idempotence : seul un document SANS version est sélectionné, un document à 5 n'est jamais réinitialisé
        assertEquals("{\"version\": {\"$exists\": false}}", json(filtre.getValue()));
        assertEquals("{\"$set\": {\"version\": 0}}", json(miseAJour.getValue()).replace("{\"$numberLong\": \"0\"}", "0"));
        // aucune réécriture hors updateMany (pas d'upsert)
        verify(budgets, never()).updateMany(any(Bson.class), any(Bson.class), any(UpdateOptions.class));
    }

    @Test
    void migrate_zeroDocumentModifie_aboutit() {
        when(budgets.updateMany(any(Bson.class), any(Bson.class))).thenReturn(Uni.createFrom().item(UpdateResult.acknowledged(0, 0L, null)));

        migration.migrate().await().indefinitely();

        verify(budgets).updateMany(any(Bson.class), any(Bson.class));
    }

    @Test
    void migrate_erreurMongo_remonte() {
        RuntimeException panne = new IllegalStateException("mongo indisponible");
        when(budgets.updateMany(any(Bson.class), any(Bson.class))).thenReturn(Uni.createFrom().failure(panne));

        Throwable erreur = assertThrows(Throwable.class, () -> migration.migrate().await().indefinitely());

        assertTrue(erreur == panne || erreur.getCause() == panne);
        assertSame(panne, erreur.getCause() != null ? erreur.getCause() : erreur);
    }
}
