package io.github.vzwingma.finances.budget.services.communs.api.security;

import io.quarkus.mongodb.reactive.ReactiveMongoClient;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.bson.Document;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link UtilisateursAutorisesMongo} sur une base MongoDB réelle (Dev Services) : seul un {@code login} présent est autorisé.
 */
@QuarkusTest
class TestUtilisateursAutorisesMongoReel {

    private static final String LOGIN = "autorise.test@world.com";

    @Inject
    IUtilisateursAutorises utilisateursAutorises;

    @Inject
    ReactiveMongoClient mongoClient;

    @ConfigProperty(name = "quarkus.mongodb.database")
    String database;

    @BeforeEach
    void creerUtilisateur() {
        mongoClient.getDatabase(database).getCollection("utilisateurs")
                .insertOne(new Document("login", LOGIN)).await().indefinitely();
    }

    @AfterEach
    void supprimerUtilisateur() {
        mongoClient.getDatabase(database).getCollection("utilisateurs")
                .deleteMany(new Document("login", LOGIN)).await().indefinitely();
    }

    @Test
    void seulUnLoginPresentEstAutorise() {
        assertTrue(utilisateursAutorises.estAutorise(LOGIN).await().indefinitely());
        assertFalse(utilisateursAutorises.estAutorise("inconnu@world.com").await().indefinitely());
        assertFalse(utilisateursAutorises.estAutorise("AUTORISE.test@world.com").await().indefinitely(), "comparaison exacte, casse comprise");
    }
}
