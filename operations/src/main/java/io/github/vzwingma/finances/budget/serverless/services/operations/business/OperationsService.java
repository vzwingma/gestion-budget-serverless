package io.github.vzwingma.finances.budget.serverless.services.operations.business;


import io.github.vzwingma.finances.budget.serverless.services.operations.utils.ReserveUtils;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.IdsCategoriesEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.BudgetMensuel;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.TotauxCategorie;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LibelleBrutOperations;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LibelleCategorieOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationEtatEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationTypeEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IOperationsAppProvider;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IOperationsRepository;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IParametragesDistantPort;
import io.github.vzwingma.finances.budget.serverless.services.operations.utils.BudgetDataUtils;
import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperationTypeEnum;
import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.model.SsCategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.trace.BusinessTraceContext;
import io.github.vzwingma.finances.budget.services.communs.data.trace.BusinessTraceContextKeyEnum;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Service fournissant les calculs de budget sur les opérations
 *
 * @author vzwingma
 */
@ApplicationScoped
@NoArgsConstructor
@Setter
public class OperationsService implements IOperationsAppProvider {


    // Logger
    private static final Logger LOGGER = LoggerFactory.getLogger(OperationsService.class);

    private static final Pattern SEPARATEUR_COMMENTAIRE = Pattern.compile("\\s+-(\\s|$)");

    @Inject
    IOperationsRepository dataOperationsProvider;

    @Inject
    IParametragesDistantPort parametragesService;

    /**
     * Horloge applicative UTC (ADR-004). Valeur par défaut {@link Clock#systemUTC()} pour les instances
     * non gérées par le conteneur CDI (tests directs via {@code new OperationsService()}), écrasée par
     * injection CDI (champ, cohérent avec le reste de la classe) pour les instances gérées par le conteneur.
     */
    @Inject
    Clock clock = Clock.systemUTC();
    /**
     * Calcul des soldes
     *
     * @param operations            opérations
     * @param soldes                soldes
     * @param totauxCategorieMap    map des totaux par catégorie
     * @param totauxSsCategoriesMap map des totaux par sous catégorie
     */
    @Override
    public void calculSoldes(List<LigneOperation> operationsBudget, BudgetMensuel.Soldes soldes,
                             Map<String, TotauxCategorie> totauxCategorieMap,
                             Map<String, TotauxCategorie> totauxSsCategoriesMap,
                             Map<String, TotauxCategorie> totauxTypesCategoriesMap) {

        // Liste absente : aucun total à calculer (jamais de NullPointerException)
        if (operationsBudget == null) {
            LOGGER.debug("Aucune opération : soldes et totaux inchangés");
            return;
        }
        final List<LigneOperation> operations = operationsBudget;

        // Réserves (ADR-014) : restant et alerte calculés ; la valeur prise en compte dans les soldes est le restant (état figé : prévue)
        final Map<String, Double> valeursReserves = ReserveUtils.calculReserves(operations);

        for (LigneOperation operation : operations) {
            LOGGER.trace("     > {}", operation);
            final Double valeurOperation = ReserveUtils.isReserve(operation) && valeursReserves.containsKey(operation.getId())
                    ? valeursReserves.get(operation.getId()) : operation.getValeur();

            // Calcul par catégorie
            calculBudgetTotalCategories(totauxCategorieMap, operation, valeurOperation);
            // Calcul par sous catégories
            calculBudgetTotalSsCategories(totauxSsCategoriesMap, operation, valeurOperation);
            // Calcul par type catégories
            calculBudgetTotalTypesCategories(totauxTypesCategoriesMap, operation, valeurOperation);
            // Calcul des totaux
            if (operation.getEtat().equals(OperationEtatEnum.REALISEE)) {
                BudgetDataUtils.ajouteASoldeNow(soldes, valeurOperation);
                BudgetDataUtils.ajouteASoldeFin(soldes, valeurOperation);
            } else if (operation.getEtat().equals(OperationEtatEnum.PREVUE)) {
                BudgetDataUtils.ajouteASoldeFin(soldes, valeurOperation);
            }
        }
        LOGGER.debug("Solde prévu\t| {} | {}", soldes.getSoldeAtMaintenant(), soldes.getSoldeAtFinMoisCourant());
        LOGGER.debug("Totaux par catégorie : {}", totauxCategorieMap);
        LOGGER.debug("Totaux par sous-catégorie : {}", totauxSsCategoriesMap);
        LOGGER.debug("Totaux par type de catégorie : {}", totauxTypesCategoriesMap);
    }


    /**
     * Calcul du total de la catégorie du budget via l'opération en cours
     *
     * @param totauxCategorieMap à calculer
     * @param operation          opération à traiter
     * @param valeurOperation    valeur prise en compte (restant pour une réserve)
     */
    private void calculBudgetTotalCategories(Map<String, TotauxCategorie> totauxCategorieMap, LigneOperation operation, Double valeurOperation) {

        if (operation.getCategorie() != null && operation.getCategorie().getId() != null) {
            TotauxCategorie valeursCat = new TotauxCategorie();
            if (totauxCategorieMap.get(operation.getCategorie().getId()) != null) {
                valeursCat = totauxCategorieMap.get(operation.getCategorie().getId());
            }
            valeursCat.setLibelleCategorie(operation.getCategorie().getLibelle());
            if (operation.getEtat().equals(OperationEtatEnum.REALISEE)) {
                valeursCat.ajouterATotalAtMaintenant(valeurOperation);
                valeursCat.ajouterATotalAtFinMoisCourant(valeurOperation);
            } else if (operation.getEtat().equals(OperationEtatEnum.PREVUE)) {
                valeursCat.ajouterATotalAtFinMoisCourant(valeurOperation);
            }
            LOGGER.trace("Total par catégorie [idCat={} : {}]", operation.getCategorie().getId(), valeursCat);
            totauxCategorieMap.put(operation.getCategorie().getId(), valeursCat);
        } else {
            LOGGER.warn("L'opération [{}] n'a pas de catégorie [{}]", operation, operation.getCategorie());
        }
    }

    /**
     * Calcul du total de la sous catégorie du budget via l'opération en cours
     *
     * @param totauxSsCategoriesMap à calculer
     * @param operation             opération à traiter
     */
    private void calculBudgetTotalSsCategories(Map<String, TotauxCategorie> totauxSsCategoriesMap, LigneOperation operation, Double valeurOperation) {
        if (operation.getSsCategorie() != null && operation.getSsCategorie().getId() != null) {
            TotauxCategorie valeursSsCat = new TotauxCategorie();
            if (totauxSsCategoriesMap.get(operation.getSsCategorie().getId()) != null) {
                valeursSsCat = totauxSsCategoriesMap.get(operation.getSsCategorie().getId());
            }
            valeursSsCat.setLibelleCategorie(operation.getSsCategorie().getLibelle());
            if (operation.getEtat().equals(OperationEtatEnum.REALISEE)) {
                valeursSsCat.ajouterATotalAtMaintenant(valeurOperation);
                valeursSsCat.ajouterATotalAtFinMoisCourant(valeurOperation);
            }
            if (operation.getEtat().equals(OperationEtatEnum.PREVUE)) {
                valeursSsCat.ajouterATotalAtFinMoisCourant(valeurOperation);
            }
            LOGGER.trace("Total par ss catégorie [idSsCat={} : {}]", operation.getSsCategorie().getId(), valeursSsCat);
            totauxSsCategoriesMap.put(operation.getSsCategorie().getId(), valeursSsCat);
        } else {
            LOGGER.warn("L'opération [{}]  n'a pas de sous-catégorie [{}]", operation, operation.getSsCategorie());
        }
    }


    /**
     * Calcul du total de la sous catégorie du budget via l'opération en cours
     *
     * @param totauxTypesCategoriesMap à calculer
     * @param operation             opération à traiter
     */
    private void calculBudgetTotalTypesCategories(Map<String, TotauxCategorie> totauxTypesCategoriesMap, LigneOperation operation, Double valeurOperation) {
        if (operation.getSsCategorie() != null && operation.getSsCategorie().getId() != null) {
            if(operation.getSsCategorie().getType() == null){
                operation.getSsCategorie().setType(CategorieOperationTypeEnum.ESSENTIEL);
            }

            TotauxCategorie valeursTypes = new TotauxCategorie();
            if (totauxTypesCategoriesMap.get(operation.getSsCategorie().getType().name()) != null) {
                valeursTypes = totauxTypesCategoriesMap.get(operation.getSsCategorie().getType().name());
            }
            valeursTypes.setLibelleCategorie(operation.getSsCategorie().getType().name());
            if (operation.getEtat().equals(OperationEtatEnum.REALISEE)) {
                valeursTypes.ajouterATotalAtMaintenant(valeurOperation);
                valeursTypes.ajouterATotalAtFinMoisCourant(valeurOperation);
            }
            if (operation.getEtat().equals(OperationEtatEnum.PREVUE)) {
                valeursTypes.ajouterATotalAtFinMoisCourant(valeurOperation);
            }
            LOGGER.trace("Total par type catégorie [typeCat={} : {}]", operation.getSsCategorie().getType(), valeursTypes);
            totauxTypesCategoriesMap.put(operation.getSsCategorie().getType().name(), valeursTypes);
        } else {
            LOGGER.warn("L'opération [{}]  n'a pas de sous-catégorie [{}]", operation, operation.getSsCategorie());
        }
    }


    /**
     * action de mise à jour d'une ligne de dépense dans la liste d'un budget
     * @param operations               liste des opérations à mettre à jour budget
     * @param ligneOperation           ligne de dépense à ajouter ou à mettre à jour
     * @param auteur                   auteur de l'action
     * @param ssCategorieRemboursement catégorie Remboursement
     * @throws DataNotFoundException en cas de catégorie de remboursement non trouvée pour une opération remboursable
     */
    @Override
    public void addOrReplaceOperation(List<LigneOperation> operations, LigneOperation ligneOperation, String auteur, SsCategorieOperations ssCategorieRemboursement) throws DataNotFoundException {
        BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.OPERATION, ligneOperation.getId());
        // Si mise à jour d'une opération, on l'enlève
        LigneOperation ligneOperationToUpdate = operations.stream().filter(op -> op.getId().equals(ligneOperation.getId())).findFirst().orElse(null);

        int rangMaj = operations.indexOf(ligneOperation);
        operations.removeIf(op -> op.getId().equals(ligneOperation.getId()));

        if (ligneOperation.getEtat() != null) {
            LigneOperation ligneUpdatedOperation = completeOperationAttributes(ligneOperation, auteur);
            LigneOperation ligneUpdatedPeriodicOperation = completePeriodiciteOperation(ligneUpdatedOperation, ligneOperationToUpdate);
            if (rangMaj >= 0) {
                LOGGER.info("Mise à jour de l'opération : {}", ligneUpdatedPeriodicOperation);
                operations.add(rangMaj, ligneUpdatedPeriodicOperation);
            } else {
                LOGGER.info("Ajout de l'opération : {}", ligneUpdatedPeriodicOperation);
                operations.add(ligneUpdatedPeriodicOperation);

                // Création du remboursement si besoin
                if (ligneUpdatedPeriodicOperation.getSsCategorie() != null
                        && ligneUpdatedPeriodicOperation.getCategorie() != null
                        && BudgetDataUtils.isSsCategorieRemboursable(ligneUpdatedPeriodicOperation.getSsCategorie())) {

                    if (ssCategorieRemboursement != null) {
                        LigneOperation operationRemboursement = createOperationRemboursement(ligneUpdatedPeriodicOperation, auteur, ssCategorieRemboursement);
                        LOGGER.info("Ajout de l'opération de remboursement : {}", operationRemboursement);
                        operations.add(operationRemboursement);
                    } else {
                        throw new DataNotFoundException("Catégorie Remboursement non trouvée. Impossible de créer l'opération de remboursement");
                    }
                }
            }
        } else {
            LOGGER.info("Suppression d'une opération : {}", ligneOperation);
        }
    }


    /**
     * @param ligneOperation opération à compléter (ou à mettre à jour)
     * @return ligneOperation màj
     */
    private LigneOperation completeOperationAttributes(LigneOperation ligneOperation, String auteur) {
        // Autres infos
        if (ligneOperation.getAutresInfos() == null) {
            ligneOperation.setAutresInfos(new LigneOperation.AddInfos());
        }
        ligneOperation.getAutresInfos().setDateMaj(LocalDateTime.now(clock));
        ligneOperation.getAutresInfos().setAuteur(auteur);

        // Date opération suivant Etat
        if (OperationEtatEnum.REALISEE.equals(ligneOperation.getEtat())
                && ligneOperation.getAutresInfos().getDateOperation() == null) {
            ligneOperation.getAutresInfos().setDateOperation(LocalDate.now(clock));
        } else if (OperationEtatEnum.REPORTEE.equals(ligneOperation.getEtat())) {
            ligneOperation.getAutresInfos().setDateOperation(null);
        }
        return ligneOperation;
    }


    /**
     * Calcul de la périodidité d'une opération
     *
     * @param ligneOperation       opération à compléter (ou à mettre à jour)
     * @param oldOperationToUpdate ancienne version de l'opération si elle existe
     * @return ligneOperation màj
     */
    private LigneOperation completePeriodiciteOperation(LigneOperation ligneOperation, LigneOperation oldOperationToUpdate) {

        // Périodicité
        if (ligneOperation.getMensualite() != null) {
            LigneOperation.Mensualite mensualite = ligneOperation.getMensualite();

            // Changement de périodicité, on reporte la prochaine échéance
            if (oldOperationToUpdate != null
                    && oldOperationToUpdate.getMensualite() != null
                    && oldOperationToUpdate.getMensualite().getPeriode() != mensualite.getPeriode()) {
                LOGGER.debug("L'opération change de périodicité : {} -> {}", oldOperationToUpdate.getMensualite().getPeriode(), mensualite.getPeriode());
                mensualite.setProchaineEcheance(-1);
            }
            // Init de la prochaine échéance
            if (mensualite.getProchaineEcheance() == -1 && mensualite.getPeriode().getNbMois() > 0) {
                mensualite.setProchaineEcheance(mensualite.getPeriode().getNbMois());
            }
            // Raz de la prochaine échéance
            else if (mensualite.getPeriode().getNbMois() == 0) {
                mensualite.setProchaineEcheance(-1);
            }
        }

        return ligneOperation;
    }


    /**
     * Si frais remboursable : ajout du remboursement en prévision
     * #62 : et en mode création
     *
     * @param operationSource ligne d'opération source, ajoutée
     * @return ligne de remboursement
     */

    LigneOperation createOperationRemboursement(LigneOperation operationSource, String auteur, SsCategorieOperations ssCategorieRemboursement) {
        // Workaround de #26
        // La sous-catégorie vient du cache des catégories (AP004 T2.6) : instance partagée entre requêtes, qui ne doit jamais être
        // modifiée. On travaille sur une copie locale ; ce point est le seul endroit où une catégorie en cache était modifiée.
        SsCategorieOperations.CategorieParente categorieParente = new SsCategorieOperations.CategorieParente(IdsCategoriesEnum.CAT_RENTREES.getId(), IdsCategoriesEnum.CAT_RENTREES.getLibelle());
        SsCategorieOperations ssCategorieCopie = new SsCategorieOperations(ssCategorieRemboursement.getId());
        ssCategorieCopie.setLibelle(ssCategorieRemboursement.getLibelle());
        ssCategorieCopie.setActif(ssCategorieRemboursement.isActif());
        ssCategorieCopie.setType(ssCategorieRemboursement.getType());
        ssCategorieCopie.setCategorieParente(categorieParente);
        // Si l'opération est une opération de remboursement, on ajoute la catégorie de remboursement
        return completeOperationAttributes(new LigneOperation(
                        ssCategorieCopie,
                        operationSource.getLibelle(),
                        OperationTypeEnum.CREDIT,
                        Math.abs(operationSource.getValeur()),
                        OperationEtatEnum.REPORTEE),
                        auteur);
    }


    @Override
    public void addOperationVirementInterne(List<LigneOperation> operations, LigneOperation ligneOperationSource, String libelleOperationCible, String auteur) {

        // #59 : Cohérence des états
        OperationEtatEnum etatDepenseTransfert;
        switch (ligneOperationSource.getEtat()) {
            case ANNULEE -> etatDepenseTransfert = OperationEtatEnum.ANNULEE;
            case REPORTEE -> etatDepenseTransfert = OperationEtatEnum.REPORTEE;
            // pour tous les autres cas, on prend l'état de l'opération source
            default -> etatDepenseTransfert = OperationEtatEnum.PREVUE;
        }
        // fix #28 : Opération source est forcément en DEBIT
        ligneOperationSource.setTypeOperation(OperationTypeEnum.DEPENSE);

        LigneOperation.Mensualite mensualiteTransfert = null;
        if (ligneOperationSource.getMensualite() != null) {
            mensualiteTransfert = new LigneOperation.Mensualite();
            mensualiteTransfert.setPeriode(ligneOperationSource.getMensualite().getPeriode());
            mensualiteTransfert.setProchaineEcheance(ligneOperationSource.getMensualite().getProchaineEcheance());
            mensualiteTransfert.setDateFin(ligneOperationSource.getMensualite().getDateFin());
        }

        // Catégorie de virements
        LigneOperation.Categorie catVirementInterne = new LigneOperation.Categorie();
        catVirementInterne.setId(IdsCategoriesEnum.CAT_RENTREES.getId());
        catVirementInterne.setLibelle(IdsCategoriesEnum.CAT_RENTREES.getLibelle());
        LigneOperation.SsCategorie sscatVirementInterne = new LigneOperation.SsCategorie();
        sscatVirementInterne.setId(IdsCategoriesEnum.SS_CAT_RENTREE_VIREMENT_INTERNE.getId());
        sscatVirementInterne.setLibelle(IdsCategoriesEnum.SS_CAT_RENTREE_VIREMENT_INTERNE.getLibelle());
        sscatVirementInterne.setType(CategorieOperationTypeEnum.REVENUS);

        LigneOperation ligneRentreeVirementInterne = completeOperationAttributes(
                new LigneOperation(
                        catVirementInterne,
                        sscatVirementInterne,
                        libelleOperationCible,
                        OperationTypeEnum.CREDIT,
                        Math.abs(ligneOperationSource.getValeur()),
                        etatDepenseTransfert, mensualiteTransfert),
                        auteur);
        LOGGER.debug("Ajout de l'opération Virement interne [{}] dans le budget", ligneRentreeVirementInterne);

        operations.add(ligneRentreeVirementInterne);
    }

    /**
     * Récupération des libellés des opérations
     *
     * @param idCompte id du compte
     * @return liste des libellés des opérations
     */
@Override
    public Multi<LibelleCategorieOperation> getLibellesOperations(String idCompte) {


        LOGGER.debug("Récupération des libellés des opérations");
        // Les deux sources sont chargées en parallèle ; l'agrégation nécessite la totalité des libellés
        return Uni.combine().all().unis(
                        parametragesService.getCategories(),
                        dataOperationsProvider.getLibellesOperations(idCompte).collect().asList())
                .with(OperationsService::agregerLibelles)
                .onItem().transformToMulti(libelles -> Multi.createFrom().iterable(libelles));
    }

    /**
     * Agrégation des libellés bruts (groupés par libellé, catégorie, sous-catégorie) : normalisation des libellés,
     * exclusion des sous-catégories inactives, somme des compteurs, conservation des libellés utilisés plus d'une fois
     * et, pour chaque libellé, du couple (catégorie, sous-catégorie) le plus fréquent.
     * <ul>
     *     <li>Les variantes de casse (« Courses », « COURSES ») forment un seul libellé, présenté sous sa forme la plus fréquente.</li>
     *     <li>À fréquence égale (ex. libellé qui a changé de catégorie), l'usage le plus récent l'emporte.</li>
     * </ul>
     *
     * @param categories    catégories paramétrées
     * @param libellesBruts libellés bruts groupés avec leur compteur
     * @return libellés triés par ordre alphabétique
     */
    static List<LibelleCategorieOperation> agregerLibelles(List<CategorieOperations> categories, List<LibelleBrutOperations> libellesBruts) {
        Set<String> idsSsCategoriesActives = categories.stream()
                .flatMap(cat -> cat.getListeSSCategories().stream())
                .filter(SsCategorieOperations::isActif)
                .map(SsCategorieOperations::getId)
                .collect(Collectors.toSet());

        return libellesBruts.stream()
                .filter(brut -> brut.libelle() != null && brut.categorieId() != null && idsSsCategoriesActives.contains(brut.ssCategorieId()))
                .map(brut -> new LibelleBrutOperations(normaliserLibelle(brut.libelle()), brut.categorieId(), brut.ssCategorieId(), brut.n(), brut.dernierBudget()))
                .filter(brut -> !brut.libelle().isEmpty())
                .collect(Collectors.groupingBy(brut -> brut.libelle().toLowerCase(Locale.ROOT)))
                .values().stream()
                .map(OperationsService::versLibelleCategorie)
                .filter(l -> l.getNbOccurrences() > 1)
                .sorted(Comparator.comparing(LibelleCategorieOperation::getLibelle))
                .toList();
    }

    /**
     * @param usages usages d'un même libellé (à la casse près), non vide
     * @return libellé sous sa forme la plus fréquente, avec sa catégorie la plus fréquente et le compteur de celle-ci
     */
    private static LibelleCategorieOperation versLibelleCategorie(List<LibelleBrutOperations> usages) {
        LibelleBrutOperations categorie = plusFrequent(usages, u -> u.categorieId() + "|" + u.ssCategorieId());
        LibelleCategorieOperation libelleCategorieOperation = new LibelleCategorieOperation();
        libelleCategorieOperation.setLibelle(plusFrequent(usages, LibelleBrutOperations::libelle).libelle());
        libelleCategorieOperation.setCategorieId(categorie.categorieId());
        libelleCategorieOperation.setSsCategorieId(categorie.ssCategorieId());
        libelleCategorieOperation.setNbOccurrences(categorie.n());
        return libelleCategorieOperation;
    }

    /**
     * Cumule les usages par clé et retient le plus fréquent ; à égalité le plus récent, puis la clé (résultat déterministe).
     */
    private static LibelleBrutOperations plusFrequent(List<LibelleBrutOperations> usages, Function<LibelleBrutOperations, String> cle) {
        Comparator<String> dateBudget = Comparator.nullsFirst(Comparator.naturalOrder());
        return usages.stream()
                .collect(Collectors.toMap(cle, Function.identity(),
                        (a, b) -> new LibelleBrutOperations(a.libelle(), a.categorieId(), a.ssCategorieId(), a.n() + b.n(),
                                dateBudget.compare(a.dernierBudget(), b.dernierBudget()) >= 0 ? a.dernierBudget() : b.dernierBudget())))
                .values().stream()
                .max(Comparator.comparingInt(LibelleBrutOperations::n)
                        .thenComparing(LibelleBrutOperations::dernierBudget, dateBudget)
                        .thenComparing(cle))
                .orElseThrow();
    }

    /**
     * Suppression des tags [xxx] et du commentaire " - xxx". Seul un tiret précédé d'un espace sépare le commentaire :
     * les tirets internes au libellé (ex. « Coca-Cola ») sont conservés.
     *
     * @param libelle libellé brut
     * @return libellé normalisé
     */
    static String normaliserLibelle(String libelle) {
        return SEPARATEUR_COMMENTAIRE.split(BudgetDataUtils.deleteTagFromString(libelle), 2)[0].trim();
    }

    /**
     * @param idCompte id du compte
     * @return intervalle des budgets mensuels pour un compte
     */
    @Override
    public Uni<Instant[]> getIntervalleBudgets(String idCompte) {
        LOGGER.debug("Récupération de l'intervalle des budgets mensuels pour le compte [{}]", idCompte);
        return dataOperationsProvider.chargeIntervalleBudgets(idCompte);
    }


    @Override
    public void deleteOperation(List<LigneOperation> operations, String idOperation) {
        // Si suppression d'une opération, on l'enlève
        if (operations.removeIf(op -> op.getId().equals(idOperation))) {
            LOGGER.info("Suppression d'une Opération : {}", idOperation);
        } else {
            LOGGER.warn("[idBudget={}][idOperation={}] Impossible de supprimer l'opération. Introuvable", operations, idOperation);
        }
    }
}
