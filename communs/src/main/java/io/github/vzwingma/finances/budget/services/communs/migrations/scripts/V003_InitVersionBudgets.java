package io.github.vzwingma.finances.budget.services.communs.migrations.scripts;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Updates;
import io.github.vzwingma.finances.budget.services.communs.migrations.IMongoMigration;
import io.quarkus.mongodb.reactive.ReactiveMongoClient;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.bson.Document;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Migration V003 : initialisation du champ {@code version} (verrou optimiste, ADR-011) des documents de la collection
 * {@code budgets} qui n'en ont pas : {@code updateMany({version:{$exists:false}}, {$set:{version:0}})}.
 * <p>
 * Idempotente : un document qui porte déjà {@code version} n'est jamais sélectionné, donc jamais réinitialisé (une
 * rejouée ne peut pas écraser une version incrémentée par une écriture). Exécutée sous le verrou de réservation de l'ADR-006.
 * Le code d'écriture tolère l'absence du champ ({@code version} absente ou égale à 0) : il reste correct même si une
 * écriture précède l'exécution de la migration.
 *
 * @author vzwingma
 */
@ApplicationScoped
public class V003_InitVersionBudgets implements IMongoMigration {

    private static final Logger LOG = LoggerFactory.getLogger(V003_InitVersionBudgets.class);

    static final String COLLECTION_BUDGETS = "budgets";
    static final String CHAMP_VERSION = "version";

    private final ReactiveMongoClient mongoClient;
    private final String nomBase;

    /**
     * @param mongoClient client MongoDB réactif
     * @param nomBase     nom de la base ({@code quarkus.mongodb.database})
     */
    @Inject
    public V003_InitVersionBudgets(ReactiveMongoClient mongoClient,
                                   @ConfigProperty(name = "quarkus.mongodb.database") String nomBase) {
        this.mongoClient = mongoClient;
        this.nomBase = nomBase;
    }

    @Override
    public String version() {
        return "V003";
    }

    @Override
    public String description() {
        return "Initialisation du champ version (verrou optimiste) des budgets";
    }

    @Override
    public Uni<Void> migrate() {
        return mongoClient.getDatabase(nomBase).getCollection(COLLECTION_BUDGETS, Document.class)
                .updateMany(Filters.exists(CHAMP_VERSION, false), Updates.set(CHAMP_VERSION, 0L))
                .invoke(resultat -> LOG.info("[MIGRATIONS] V003 : champ version initialisé sur {} budget(s)", resultat.getModifiedCount()))
                .replaceWithVoid();
    }
}
