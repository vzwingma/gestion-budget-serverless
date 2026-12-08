package io.github.vzwingma.finances.budget.serverless.services.parametrages.business;


import io.github.vzwingma.finances.budget.serverless.services.parametrages.business.ports.IParametrageAppProvider;
import io.github.vzwingma.finances.budget.serverless.services.parametrages.business.ports.IParametragesRepository;
import io.github.vzwingma.finances.budget.services.communs.data.abstrait.AbstractCategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.model.SsCategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * Service fournissant les paramètres
 *
 * @author vzwingma
 */
@ApplicationScoped
public class ParametragesService implements IParametrageAppProvider {


    /**
     * Logger
     */
    private static final Logger LOGGER = LoggerFactory.getLogger(ParametragesService.class);
    /**
     * Service Provider Interface des données
     */

    private final IParametragesRepository dataParams;


    /**
     * Constructeur
     *
     * @param parametrageRepository le repository des paramètres
     */
    @Inject
    public ParametragesService(IParametragesRepository parametrageRepository){
        this.dataParams = parametrageRepository;
    }


    /**
     * '
     *
     * @return liste des catégories
     */
    public Uni<List<CategorieOperations>> getCategories() {

        return dataParams.chargeCategories()
                .filter(c -> c.getListeSSCategories() != null && !c.getListeSSCategories().isEmpty())
                .filter(CategorieOperations::isActif)
                .map(this::cloneCategorie)
                //async call for log
                .invoke(c -> {
                    LOGGER.debug("[{}][{}] {}", c.isActif() ? "v" : "X", c.getId(), c);
                    c.getListeSSCategories().forEach(s -> LOGGER.debug("[{}][{}]\t{}\t\t[{}]", s.isActif() ? "v" : "X", s.getId(), s, s.getType()));
                })
                .collect().asList();
    }

    /**
     * @param idCategorie identifiant de la catégorie
     * @return la catégorie correspondante à l'id
     */
    @Override
    public Uni<AbstractCategorieOperations> getCategorieById(String idCategorie) {

        return getCategories()
                .flatMap(categories -> {
                    AbstractCategorieOperations categorie = null;
                    for (CategorieOperations c : categories) {
                        if (c.getId().equals(idCategorie)) {
                            categorie = c;
                        }
                        for (SsCategorieOperations s : c.getListeSSCategories()) {
                            if (s.getId().equals(idCategorie)) {
                                s.setCategorieParente(new SsCategorieOperations.CategorieParente(c.getId(), c.getLibelle()));
                                LOGGER.info("Sous Catégorie trouvée : {}/{}", s.getCategorieParente(), s);
                                categorie = s;
                            }
                        }
                    }
                    if (categorie == null) {
                        return Uni.createFrom().failure(new DataNotFoundException("[idCategorie=" + idCategorie + "] (Ss)Categorie non trouvée"));
                    } else {
                        return Uni.createFrom().item(categorie);
                    }
                });
    }


    /* (non-Javadoc)
     * @see java.lang.Object#clone()
     */
    private CategorieOperations cloneCategorie(CategorieOperations categorie) {
        // Appelé uniquement pour une catégorie active avec une liste de sous-catégories non vide (filtres de getCategories)
        CategorieOperations clone = new CategorieOperations();
        clone.setId(categorie.getId());
        clone.setActif(categorie.isActif());
        // Pas de clone de la catégorie parente pour éviter les récursions
        clone.setLibelle(categorie.getLibelle());
        Set<SsCategorieOperations> setSSCatsClones = new HashSet<>();
        categorie.getListeSSCategories()
                .stream()
                // #125
                .filter(SsCategorieOperations::isActif)
                .forEach(ssC -> {
                    SsCategorieOperations ssCClone = cloneSsCategorie(ssC);
                    // Réinjection de la catégorie parente
                    ssCClone.setCategorieParente(new SsCategorieOperations.CategorieParente(clone.getId(), clone.getLibelle()));
                    setSSCatsClones.add(ssCClone);
                });
        clone.setListeSSCategories(setSSCatsClones);
        return clone;
    }


    /* (non-Javadoc)
     * @see java.lang.Object#clone()
     */
    private SsCategorieOperations cloneSsCategorie(SsCategorieOperations categorie) {
        // Appelé uniquement pour une sous-catégorie active (filtre dans cloneCategorie)
        SsCategorieOperations clone = new SsCategorieOperations();
        clone.setId(categorie.getId());
        clone.setActif(categorie.isActif());
        clone.setType(categorie.getType());
        // Réserves mensuelles (ADR-014) : autorisation portée par la base, à propager aux consommateurs (operations)
        clone.setReserveAutorisee(categorie.isReserveAutorisee());
        // Pas de clone de la catégorie parente pour éviter les récursions
        clone.setLibelle(categorie.getLibelle());
        return clone;
    }
}
