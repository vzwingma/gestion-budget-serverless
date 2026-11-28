package io.github.vzwingma.finances.budget.serverless.services.parametrages.business.ports;

import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperations;
import io.smallrye.mutiny.Multi;

/**
 * Service Provider Interface pour fournir les paramètres
 *
 * @author vzwingma
 */
public interface IParametragesRepository {


    /**
     * @return la liste des catégories
     */
    Multi<CategorieOperations> chargeCategories();
}
