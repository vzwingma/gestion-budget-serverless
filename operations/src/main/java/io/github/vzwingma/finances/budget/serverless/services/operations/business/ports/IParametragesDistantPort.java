package io.github.vzwingma.finances.budget.serverless.services.operations.business.ports;

import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.model.SsCategorieOperations;
import io.smallrye.mutiny.Uni;

import java.util.List;

/**
 * Port sortant : accès aux catégories d'opérations exposées par le service distant {@code parametrages}.
 * Implémenté par un adaptateur du SPI ; le métier ne dépend d'aucune technologie de transport.
 */
public interface IParametragesDistantPort {

    /**
     * Recherche d'une catégorie ou d'une sous catégorie d'opérations à partir de son id
     *
     * @param idCategorie de la catégorie ou de la sous catégorie
     * @return catégorie correspondante. Null sinon
     */
    Uni<SsCategorieOperations> getSsCategorieParId(String idCategorie);

    /**
     * Liste des catégories
     *
     * @return liste de catégories
     */
    Uni<List<CategorieOperations>> getCategories();
}
