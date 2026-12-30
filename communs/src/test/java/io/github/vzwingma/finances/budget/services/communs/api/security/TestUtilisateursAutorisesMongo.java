package io.github.vzwingma.finances.budget.services.communs.api.security;

import com.mongodb.MongoTimeoutException;
import com.mongodb.client.model.Filters;
import io.quarkus.mongodb.FindOptions;
import io.quarkus.mongodb.reactive.ReactiveMongoClient;
import io.quarkus.mongodb.reactive.ReactiveMongoCollection;
import io.quarkus.mongodb.reactive.ReactiveMongoDatabase;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Tests de {@link UtilisateursAutorisesMongo} : recherche exacte sur {@code login}, refus si absent, échec explicite si base injoignable.
 */
class TestUtilisateursAutorisesMongo {

    private ReactiveMongoCollection<Document> collection;
    private UtilisateursAutorisesMongo utilisateurs;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ReactiveMongoClient client = mock(ReactiveMongoClient.class);
        ReactiveMongoDatabase database = mock(ReactiveMongoDatabase.class);
        collection = mock(ReactiveMongoCollection.class);
        when(client.getDatabase("base-test")).thenReturn(database);
        when(database.getCollection("utilisateurs", Document.class)).thenReturn(collection);
        utilisateurs = new UtilisateursAutorisesMongo(client, "base-test");
    }

    private void resultat(String email, Multi<Document> resultat) {
        when(collection.find(eq(Filters.eq("login", email)), any(FindOptions.class))).thenReturn(resultat);
    }

    @Test
    void loginPresent_autorise() {
        resultat("a@b.com", Multi.createFrom().item(new Document("login", "a@b.com")));
        assertTrue(utilisateurs.estAutorise("a@b.com").await().indefinitely());
    }

    @Test
    void loginAbsent_refuse() {
        resultat("inconnu@b.com", Multi.createFrom().empty());
        assertFalse(utilisateurs.estAutorise("inconnu@b.com").await().indefinitely());
    }

    @Test
    void baseInjoignable_echecEtNonAutorisation() {
        resultat("a@b.com", Multi.createFrom().failure(new MongoTimeoutException("timeout")));
        Uni<Boolean> reponse = utilisateurs.estAutorise("a@b.com");
        assertThrows(UtilisateursIndisponiblesException.class, () -> reponse.await().indefinitely());
    }
}
