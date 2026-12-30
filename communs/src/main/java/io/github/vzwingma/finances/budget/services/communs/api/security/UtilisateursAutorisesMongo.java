package io.github.vzwingma.finances.budget.services.communs.api.security;

import com.mongodb.client.model.Filters;
import io.quarkus.mongodb.FindOptions;
import io.quarkus.mongodb.reactive.ReactiveMongoClient;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.bson.Document;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Utilisateurs autorisés = documents de la collection {@code utilisateurs} (champ {@code login} = email Google, index créé par la
 * migration V002). La collection est lue directement car l'entité {@code Utilisateur} appartient au service utilisateurs, alors que
 * le contrôle s'applique aux 4 services, qui partagent la même base.
 * <p>
 * Aucun cache : un utilisateur retiré de la collection perd l'accès dès la requête suivante.
 */
@ApplicationScoped
public class UtilisateursAutorisesMongo implements IUtilisateursAutorises {

    static final String COLLECTION_UTILISATEURS = "utilisateurs";
    static final String ATTRIBUT_LOGIN = "login";

    private final ReactiveMongoClient mongoClient;
    private final String database;

    @Inject
    public UtilisateursAutorisesMongo(ReactiveMongoClient mongoClient,
                                      @ConfigProperty(name = "quarkus.mongodb.database") String database) {
        this.mongoClient = mongoClient;
        this.database = database;
    }

    @Override
    public Uni<Boolean> estAutorise(String email) {
        return Uni.createFrom().deferred(() -> mongoClient.getDatabase(database)
                        .getCollection(COLLECTION_UTILISATEURS, Document.class)
                        .find(Filters.eq(ATTRIBUT_LOGIN, email), new FindOptions().limit(1))
                        .collect().first())
                .map(utilisateur -> utilisateur != null)
                .onFailure().transform(UtilisateursIndisponiblesException::new);
    }
}
