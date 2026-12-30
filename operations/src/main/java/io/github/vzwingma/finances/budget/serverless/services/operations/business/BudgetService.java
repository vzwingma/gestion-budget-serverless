package io.github.vzwingma.finances.budget.serverless.services.operations.business;


import com.mongodb.MongoException;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.IdsCategoriesEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.BudgetMensuel;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.ProjectionBudgetSoldes;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LibelleCategorieOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationEtatEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.OperationPeriodiciteEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IBudgetAppProvider;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IOperationsAppProvider;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IComptesDistantPort;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IOperationsRepository;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IParametragesDistantPort;
import io.github.vzwingma.finances.budget.serverless.services.operations.utils.BudgetDataUtils;
import io.github.vzwingma.finances.budget.serverless.services.operations.utils.ReserveUtils;
import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperationTypeEnum;
import io.github.vzwingma.finances.budget.services.communs.data.model.CompteBancaire;
import io.github.vzwingma.finances.budget.services.communs.data.model.SsCategorieOperations;
import io.github.vzwingma.finances.budget.services.communs.data.trace.BusinessTraceContext;
import io.github.vzwingma.finances.budget.services.communs.data.trace.BusinessTraceContextKeyEnum;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.BadParametersException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.ConflictException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.BudgetNotFoundException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.CompteClosedException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DataNotFoundException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.DonneeCorrompueException;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.ModificationConcurrenteException;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.tuples.Tuple2;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.Month;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/**
 * Service fournissant les budgets
 *
 * @author vzwingma
 */
@ApplicationScoped
@NoArgsConstructor
@Setter
public class BudgetService implements IBudgetAppProvider {


    /**
     * Logger
     */
    private static final Logger LOGGER = LoggerFactory.getLogger(BudgetService.class);
    /**
     * Service Provider Interface des données
     */
    @Inject
    IOperationsRepository dataOperationsProvider;

    @Inject
    IComptesDistantPort comptesService;

    @Inject
    IOperationsAppProvider operationsAppProvider;

    @Inject
    IParametragesDistantPort parametragesService;

    /**
     * Nombre maximal de mois intermédiaires sans budget créés pour un compte actif (F4)
     */
    static final int MAX_MOIS_REMPLISSAGE = 24;

    /**
     * Nombre maximal de relances du cas d'usage complet (relecture comprise) sur conflit de version, avant de répondre 409 (ADR-011)
     */
    static final int MAX_RELANCES_CONFLIT = 2;

    /**
     * Conflit de version après lequel le cas d'usage ne doit plus être relancé : une écriture du virement est déjà enregistrée et
     * sa compensation a échoué. Reste une {@link ModificationConcurrenteException} (409) pour l'appelant.
     */
    private static final class ConflitNonRelancable extends ModificationConcurrenteException {
        private static final long serialVersionUID = 1L;
    }

    private static boolean isConflitRelancable(Throwable erreur) {
        return erreur instanceof ModificationConcurrenteException && !(erreur instanceof ConflitNonRelancable);
    }

    /**
     * Exécute un cas d'usage d'écriture (relecture comprise) et le relance, au plus {@link #MAX_RELANCES_CONFLIT} fois, sur conflit
     * de version (verrou optimiste, ADR-011). Au-delà, le {@link ModificationConcurrenteException} (409) est propagé.
     * Le fournisseur est ré-évalué à chaque tentative : il doit relire les données et ne pas dépendre de l'état d'une tentative précédente.
     */
    private <T> Uni<T> avecRelanceSurConflit(Supplier<Uni<T>> casDUsage) {
        // La première tentative est assemblée immédiatement (comme avant l'introduction du verrou) ; les relances le sont à la demande
        return relanceSurConflit(casDUsage.get(), casDUsage, MAX_RELANCES_CONFLIT);
    }

    private <T> Uni<T> relanceSurConflit(Uni<T> tentative, Supplier<Uni<T>> casDUsage, int relancesRestantes) {
        return tentative.onFailure(BudgetService::isConflitRelancable).recoverWithUni(erreur -> {
            if (relancesRestantes <= 0) {
                LOGGER.warn("Modification concurrente persistante après {} relance(s) : 409", MAX_RELANCES_CONFLIT);
                return Uni.createFrom().<T>failure(erreur);
            }
            LOGGER.warn("Modification concurrente détectée : relance du cas d'usage ({} restante(s))", relancesRestantes);
            return relanceSurConflit(casDUsage.get(), casDUsage, relancesRestantes - 1);
        });
    }

    Clock clock = Clock.systemUTC();
    /**
     * Chargement du budget du mois courant
     *
     * @param idCompte compte
     * @param mois     mois
     * @param annee    année
     * @return budget mensuel chargé et initialisé à partir des données précédentes
     */
    @Override
    public Uni<BudgetMensuel> getBudgetMensuel(String idCompte, Month mois, int annee) {
        BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.COMPTE, idCompte).put(BusinessTraceContextKeyEnum.BUDGET, BudgetMensuel.getBudgetId(idCompte, mois, annee));
        LOGGER.debug("Chargement du budget de {}/{}", mois, annee);
        return this.comptesService.getCompteById(idCompte)
                .invoke(compte -> LOGGER.debug("-> Compte correspondant : {}", compte))
                .onItem().ifNotNull()
                .transformToUni(compte -> {
                    if (Boolean.TRUE.equals(compte.isActif())) {
                        // Un conflit (création concurrente d'un mois) ne doit pas faire échouer l'affichage : la relecture voit le budget créé
                        return avecRelanceSurConflit(() -> chargerBudgetMensuelSurCompteActif(compte, mois, annee, ModeChargement.AFFICHAGE));
                    } else {
                        return chargerBudgetMensuelSurCompteInactif(compte, mois, annee);
                    }
                });
    }



    /**
     * Chargement du budget mensuel
     *
     * @param idBudget id du budget
     * @return budget mensuel
     */
    @Override
    public Uni<BudgetMensuel> getBudgetMensuel(String idBudget) {
        BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.BUDGET, idBudget);
        return this.dataOperationsProvider.chargeBudgetMensuel(idBudget);
    }

    @Override
    public Uni<BudgetMensuel> getVirementsRecus(String idCompte, Month mois, int annee) {
        final BudgetMensuel budgetReduit = new BudgetMensuel();
        budgetReduit.setIdCompteBancaire(idCompte);
        budgetReduit.setMois(mois);
        budgetReduit.setAnnee(annee);
        budgetReduit.setId();
        return this.dataOperationsProvider.chargeBudgetMensuel(budgetReduit.getId())
                .invoke(budget -> {
                    budgetReduit.setActif(budget.isActif());
                    budgetReduit.setListeOperations(budget.getListeOperations().stream()
                            .filter(op -> op.getSsCategorie() != null
                                    && IdsCategoriesEnum.SS_CAT_RENTREE_VIREMENT_INTERNE.getId().equals(op.getSsCategorie().getId()))
                            .toList());
                })
                .replaceWith(budgetReduit)
                .onFailure(BudgetNotFoundException.class).recoverWithItem(budgetReduit);
    }

    /**
     * Retourne le solde et les totaux par catégorie pour un budget mensuel (ou la liste des budgets mensuels) pour un compte et une année donnée
     * @param idCompte identifiant du compte
     * @param mois mois (facultatif)
     * @param annee année
     * @return liste des soldes et totaux par catégorie
     */
    @Override
    public Multi<ProjectionBudgetSoldes> getSoldesBudgetMensuel(String idCompte, Month mois, Integer annee){
        BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.COMPTE, idCompte);
        return this.dataOperationsProvider.chargeSoldesBudgetMensuel(idCompte, mois, annee);
    }
    /**
     * Chargement du budget et du compte en double Uni, <b>en parallèle</b> (AP004 T2.5) : l'identifiant du compte est déduit
     * de l'identifiant du budget, ce qui évite d'attendre la lecture Mongo avant l'appel au service comptes.
     * <ul>
     *   <li>Budget introuvable : 404, prioritaire sur toute erreur de lecture du compte (même si celle-ci survient en premier).</li>
     *   <li>Compte du budget différent de celui déduit de l'identifiant : {@link DonneeCorrompueException} (500).</li>
     *   <li>Compte clos : {@link CompteClosedException} (406).</li>
     * </ul>
     *
     * @param idBudget id du budget
     * @return tuple (budget, compte)
     */
    private Uni<Tuple2<BudgetMensuel, CompteBancaire>> getBudgetAndCompteActif(String idBudget) {
        BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.BUDGET, idBudget);
        final String idCompte;
        try {
            idCompte = BudgetDataUtils.getCompteFromBudgetId(idBudget);
        } catch (BudgetNotFoundException e) {
            return Uni.createFrom().failure(e);
        }
        // L'échec de lecture du compte est différé (Resultat) : il ne peut pas masquer un échec du budget, qui reste prioritaire
        Uni<ResultatLecture> compte = this.comptesService.getCompteById(idCompte)
                .map(ResultatLecture::succes)
                .onFailure().recoverWithItem(ResultatLecture::echec);
        return Uni.combine().all().unis(getBudgetMensuel(idBudget), compte).asTuple()
                // Vérification du budget et du compte
                .chain(tuple -> {
                    BudgetMensuel budget = tuple.getItem1();
                    ResultatLecture resultatCompte = tuple.getItem2();
                    if (resultatCompte.erreur() != null) {
                        return Uni.<Tuple2<BudgetMensuel, CompteBancaire>>createFrom().failure(resultatCompte.erreur());
                    }
                    CompteBancaire compteBancaire = resultatCompte.compte();
                    if (compteBancaire == null) {
                        return Uni.createFrom().failure(new DataNotFoundException("Compte bancaire " + idCompte + " non trouvé"));
                    }
                    if (!idCompte.equals(budget.getIdCompteBancaire())) {
                        LOGGER.error("Budget {} incohérent : compte {} attendu, compte {} stocké", idBudget, idCompte, budget.getIdCompteBancaire());
                        return Uni.createFrom().failure(new DonneeCorrompueException("Budget " + idBudget + " incohérent : le compte stocké ne correspond pas à l'identifiant du budget"));
                    }
                    BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.COMPTE, compteBancaire.getId());

                    if (!Boolean.TRUE.equals(compteBancaire.isActif())) {
                        LOGGER.warn("Impossible de modifier ou créer une opération. Le compte {} est cloturé", budget.getIdCompteBancaire());
                        return Uni.createFrom().failure(new CompteClosedException("Impossible de modifier ou créer une opération. Le compte " + budget.getIdCompteBancaire() + " est cloturé"));
                    }
                    return Uni.createFrom().item(Tuple2.of(budget, compteBancaire));
                });
    }

    /**
     * Résultat de la lecture du compte, avec l'erreur éventuelle différée (voir {@link #getBudgetAndCompteActif})
     */
    private record ResultatLecture(CompteBancaire compte, Throwable erreur) {
        static ResultatLecture succes(CompteBancaire compte) {
            return new ResultatLecture(compte, null);
        }

        static ResultatLecture echec(Throwable erreur) {
            return new ResultatLecture(null, erreur);
        }
    }


    /**
     * Chargement du budget du mois courant pour le compte actif
     *
     * @param compteBancaire compte
     * @param mois           mois
     * @param annee          année
     * @param mode           {@link ModeChargement#AFFICHAGE} (mode dégradé toléré sur M-1) ou {@link ModeChargement#ECRITURE} (échec sur M-1)
     * @return budget mensuel chargé et initialisé à partir des données précédentes
     */
    private Uni<BudgetMensuel> chargerBudgetMensuelSurCompteActif(CompteBancaire compteBancaire, Month mois, int annee, ModeChargement mode) {
        LOGGER.debug("Chargement du budget de {}/{} sur compte actif ", mois, annee);

        return this.dataOperationsProvider.chargeBudgetMensuel(compteBancaire, mois, annee)
                .onItem().transform(Optional::of)
                // Seule l'absence réelle du budget déclenche l'init d'un nouveau budget (Optional vide).
                // Toute autre erreur (technique : Mongo, timeout...) remonte, sans jamais initialiser/écraser un budget vierge.
                .onFailure(BudgetNotFoundException.class)
                .recoverWithItem(Optional::empty)
                .onItem()
                .transformToUni(budgetExistant -> budgetExistant.isPresent()
                        // rechargement du solde mois précédent (s'il a changé), uniquement pour un budget existant
                        ? recalculSoldeAFinMoisPrecedent(budgetExistant.get(), compteBancaire, mode)
                        // un budget nouvellement initialisé porte déjà le solde de fin du mois précédent, et doit être enregistré
                        : initNewBudget(compteBancaire, mois, annee).map(budgetInitialise -> new ChargementBudget(budgetInitialise, true)))
                .invoke(chargement -> LOGGER.debug("Budget mensuel chargé : {}", chargement.budget()))
                // recalcul de tous les soldes du budget courant
                .onItem().ifNotNull()
                .invoke(chargement -> recalculSoldes(chargement.budget()))
                // Sauvegarde du budget, seulement si nécessaire (F5, ADR-011) : budget nouveau ou report du solde M-1 modifié
                .chain(chargement -> sauvegardeSiNecessaire(chargement, mode));
    }

    /**
     * Enregistre le budget chargé uniquement si {@link ChargementBudget#aSauvegarder()} : un GET n'écrit plus un budget inchangé.
     * En {@link ModeChargement#AFFICHAGE}, un conflit de version (budget créé ou mis à jour entre-temps par une autre requête) ne
     * fait pas échouer l'affichage : le budget est relu et servi tel que stocké. En {@link ModeChargement#ECRITURE}, le conflit est propagé
     * (le cas d'usage appelant le relance).
     */
    private Uni<BudgetMensuel> sauvegardeSiNecessaire(ChargementBudget chargement, ModeChargement mode) {
        if (!chargement.aSauvegarder()) {
            return Uni.createFrom().item(chargement.budget());
        }
        final Uni<BudgetMensuel> sauvegarde = sauvegardeBudget(chargement.budget()).replaceWith(chargement.budget());
        if (mode != ModeChargement.AFFICHAGE) {
            return sauvegarde;
        }
        return sauvegarde.onFailure(ModificationConcurrenteException.class).recoverWithUni(erreur -> {
            LOGGER.info("Budget {} modifié ou créé par une autre requête pendant l'affichage : relecture et affichage du budget stocké", chargement.budget().getId());
            return dataOperationsProvider.chargeBudgetMensuel(chargement.budget().getId()).invoke(this::recalculSoldes);
        });
    }

    /**
     * Usage du chargement d'un budget sur compte actif.
     * <ul>
     *     <li>{@link #AFFICHAGE} : lecture seule (GET budget). Une erreur technique sur M-1 est tolérée : M est servi avec son solde stocké, sans enregistrement ;</li>
     *     <li>{@link #ECRITURE} : le budget chargé va être modifié puis enregistré (ex. virement interne, compte destination).
     *     Une erreur technique sur M-1 fait échouer le chargement : un solde de report périmé ne doit jamais être enregistré.</li>
     * </ul>
     */
    private enum ModeChargement {
        AFFICHAGE, ECRITURE
    }

    /**
     * Budget chargé et indicateur de sauvegarde.
     *
     * @param budget       budget à servir
     * @param aSauvegarder {@code false} si le budget doit être servi sans être enregistré
     */
    private record ChargementBudget(BudgetMensuel budget, boolean aSauvegarder) {
    }

    /**
     * Garde : le mois d'un budget doit être renseigné pour calculer les mois précédent, suivant et l'écart.
     * Un mois absent est une donnée corrompue (500), pas une indisponibilité (503).
     *
     * @return l'exception à retourner en échec si le mois est absent, {@code null} sinon
     */
    private static DonneeCorrompueException erreurSiMoisAbsent(BudgetMensuel budget, String contexte) {
        return budget.getMois() == null
                ? new DonneeCorrompueException("Le budget " + budget.getId() + " n'a pas de mois : " + contexte)
                : null;
    }


    /**
     * Cette méthode est utilisée pour charger le budget mensuel d'un compte bancaire inactif pour un mois et une année spécifiques.
     * Elle utilise le service de fournisseur de données d'opérations pour récupérer le budget mensuel.
     *
     * @param compteBancaire Le compte bancaire inactif pour lequel le budget mensuel doit être chargé.
     * @param mois Le mois pour lequel le budget mensuel doit être chargé.
     * @param annee L'année pour laquelle le budget mensuel doit être chargé.
     * @return Un objet Uni contenant le budget mensuel si trouvé, ou une exception BudgetNotFoundException s'il n'est pas trouvé.
     */
    private Uni<BudgetMensuel> chargerBudgetMensuelSurCompteInactif(CompteBancaire compteBancaire, Month mois, int annee) {
        LOGGER.debug(" Chargement du budget sur compte inactif de {}/{}", mois, annee);

        // F3 : une seule requête, "dernier budget <= M" (le budget du mois M s'il existe, sinon le plus récent avant)
        return this.dataOperationsProvider.chargeDernierBudgetAvant(compteBancaire.getId(), mois, annee)
                .onItem().ifNull().failWith(() -> new BudgetNotFoundException("Aucun budget trouvé pour le compte inactif " + compteBancaire.getId() + " jusqu'à " + mois + "/" + annee))
                .onItem()
                .transform(budgetMensuel -> {
                    // On reporte l'état inactif du compte sur les anciens budgets
                    budgetMensuel.setIdCompteBancaire(compteBancaire.getId());
                    // L'état du budget est forcé à inactif
                    budgetMensuel.setActif(false);
                    return budgetMensuel;
                })
                .invoke(budgetMensuel -> LOGGER.info("Budget sur compte inactif de {}/{} chargé : {}", mois, annee, budgetMensuel));
    }


    /* ***********************************
     *  			CALCULS
     ***********************************/

    /**
     * Recalcul du solde à la fin du mois précédent
     * <ul>
     *     <li>M-1 lu : le solde de fin de M-1 est reporté sur M, M sera enregistré ;</li>
     *     <li>M-1 absent ({@link BudgetNotFoundException}) : premier mois du compte, solde stocké inchangé, M sera enregistré ;</li>
     *     <li>erreur Mongo sur M-1 en {@link ModeChargement#AFFICHAGE} : loggée en ERROR, M est servi avec le solde stocké et n'est pas enregistré
     *     (l'erreur ne fait pas échouer l'affichage d'un budget existant) ;</li>
     *     <li>erreur Mongo sur M-1 en {@link ModeChargement#ECRITURE} : l'erreur est propagée (503), rien n'est enregistré ;</li>
     *     <li>mois de M absent, ou soldes de M ou de M-1 absents : {@link DonneeCorrompueException} (500), jamais de mode dégradé ;</li>
     *     <li>toute autre exception (hors {@link MongoException}) est propagée.</li>
     * </ul>
     *
     * @param budgetMensuel  budget mensuel
     * @param compteBancaire compte
     * @param mode           mode de chargement
     * @return budget mensuel recalculé et indicateur de sauvegarde
     */
    private Uni<ChargementBudget> recalculSoldeAFinMoisPrecedent(final BudgetMensuel budgetMensuel, CompteBancaire compteBancaire, ModeChargement mode) {
        // Maj du budget ssi budget actif
        if (budgetMensuel != null && budgetMensuel.isActif()) {
            final DonneeCorrompueException moisAbsent = erreurSiMoisAbsent(budgetMensuel, "impossible de déterminer le mois précédent");
            if (moisAbsent != null) {
                return Uni.createFrom().failure(moisAbsent);
            }
            // Recalcul du résultat du mois précédent
            Month moisPrecedent = budgetMensuel.getMois().minus(1);
            int anneePrecedente = Month.DECEMBER.equals(moisPrecedent) ? budgetMensuel.getAnnee() - 1 : budgetMensuel.getAnnee();

            LOGGER.debug("Recalcul du solde à partir du budget du mois précédent du compte actif {} : {}/{}", compteBancaire, moisPrecedent, anneePrecedente);

            return this.dataOperationsProvider.chargeBudgetMensuel(compteBancaire, moisPrecedent, anneePrecedente)
                    .chain(budgetPrecedent -> reporterSoldeMoisPrecedent(budgetMensuel, budgetPrecedent))
                    // Premier mois du compte (budget précédent absent) : solde du mois précédent inchangé (0 pour un budget vierge), pas d'échec
                    .onFailure(BudgetNotFoundException.class)
                    .recoverWithItem(e -> {
                        LOGGER.debug("Pas de budget précédent {}/{} pour le compte {} : solde du mois précédent inchangé", moisPrecedent, anneePrecedente, compteBancaire.getId());
                        return new ChargementBudget(budgetMensuel, false);
                    })
                    // Erreur Mongo (technique) en affichage : le budget M existe, il est servi avec son solde stocké, sans être enregistré.
                    // En écriture, ou pour toute autre exception (donnée corrompue, NPE...), l'erreur remonte.
                    .onFailure(e -> mode == ModeChargement.AFFICHAGE && e instanceof MongoException)
                    .recoverWithItem(e -> {
                        LOGGER.error("Erreur technique lors du chargement du budget précédent {}/{} du compte {} : le budget {} est servi avec le solde stocké du mois précédent, sans enregistrement",
                                moisPrecedent, anneePrecedente, compteBancaire.getId(), budgetMensuel.getId(), e);
                        return new ChargementBudget(budgetMensuel, false);
                    });
        } else {
            LOGGER.debug("Budget inactif, pas de recalcul du solde à partir du budget du mois précédent du compte actif {}", compteBancaire);
            return Uni.createFrom().item(new ChargementBudget(budgetMensuel, false));
        }

    }

    /**
     * Report du solde de fin de M-1 sur M.
     *
     * @return budget M à enregistrer, ou échec {@link DonneeCorrompueException} (500) si les soldes de M ou de M-1 sont absents
     */
    private static Uni<ChargementBudget> reporterSoldeMoisPrecedent(BudgetMensuel budgetMensuel, BudgetMensuel budgetPrecedent) {
        if (budgetPrecedent == null || budgetPrecedent.getSoldes() == null) {
            return Uni.createFrom().failure(new DonneeCorrompueException("Le budget précédent du budget " + budgetMensuel.getId() + " n'a pas de soldes : impossible de reporter le solde de fin de mois"));
        }
        if (budgetMensuel.getSoldes() == null) {
            return Uni.createFrom().failure(new DonneeCorrompueException("Le budget " + budgetMensuel.getId() + " n'a pas de soldes : impossible de reporter le solde de fin du mois précédent"));
        }
        final Double soldeReporteAvant = budgetMensuel.getSoldes().getSoldeAtFinMoisPrecedent();
        budgetMensuel.getSoldes().setSoldeAtFinMoisPrecedent(budgetPrecedent.getSoldes().getSoldeAtFinMoisCourant());
        // Le budget n'est réécrit que si le report a réellement changé (F5, ADR-011)
        final boolean reportModifie = !Objects.equals(soldeReporteAvant, budgetMensuel.getSoldes().getSoldeAtFinMoisPrecedent());
        return Uni.createFrom().item(new ChargementBudget(budgetMensuel, reportModifie));
    }

    /**
     * Calcul des soldes du budget mensuel
     *
     * @param budget budget à calculer
     */
    @Override
    public void recalculSoldes(BudgetMensuel budget) {

        BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.BUDGET, budget.getId());
        LOGGER.info("(Re)Calcul des soldes du budget");
        BudgetDataUtils.razCalculs(budget);

        this.operationsAppProvider.calculSoldes(budget.getListeOperations(), budget.getSoldes(),
                budget.getTotauxParCategories(),
                budget.getTotauxParSSCategories(),
                budget.getTotauxParTypeCategories());
    }


    /**
     * Init new budget
     *
     * @param compteBancaire compte
     * @param mois           mois
     * @param annee          année
     * @return budget nouvellement créé
     */
    protected Uni<BudgetMensuel> initNewBudget(CompteBancaire compteBancaire, Month mois, int annee) {

        //Vérification du compte
        if (compteBancaire == null) {
            return Uni.createFrom().failure(new DataNotFoundException("Compte bancaire non trouvé"));
        } else if (Boolean.FALSE.equals(compteBancaire.isActif())) {
            return Uni.createFrom().failure(new CompteClosedException("Compte bancaire inactif"));
        }
        LOGGER.info("(Ré)initialisation du budget de {}/{}", mois, annee);
        final BudgetMensuel budgetInitVide = nouveauBudgetVide(compteBancaire, mois, annee);

        // MAJ Calculs à partir du mois précédent
        // Recherche du dernier budget connu <= M-1 : UNE seule lecture, quel que soit l'écart (F4).
        // Une erreur technique remonte (jamais de budget vierge sur erreur) ; seule l'absence (null) donne un budget vierge.
        final Month moisPrecedent = mois.minus(1);
        final int anneePrecedente = Month.DECEMBER.equals(moisPrecedent) ? annee - 1 : annee;
        BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.BUDGET, BudgetMensuel.getBudgetId(compteBancaire.getId(), moisPrecedent, anneePrecedente));
        LOGGER.debug("Recherche du dernier budget précédent pour initialisation");
        return this.dataOperationsProvider.chargeDernierBudgetAvant(compteBancaire.getId(), moisPrecedent, anneePrecedente)
                .onItem()
                .transformToUni(dernierBudget -> initialiserDepuisDernierBudget(compteBancaire, budgetInitVide, dernierBudget, moisPrecedent, anneePrecedente));
        // La sauvegarde du budget initialisé est réalisée dans le flux suivant
    }

    /**
     * Initialise le nouveau budget à partir du dernier budget connu (&le; M-1), sans relire les mois intermédiaires.
     * <ul>
     *     <li>aucun budget connu (nouveau compte) : budget vierge à solde 0</li>
     *     <li>écart de k mois (0 &le; k &le; {@value #MAX_MOIS_REMPLISSAGE}) : les k mois intermédiaires sont créés en mémoire à partir
     *     du dernier budget puis sauvegardés (1 écriture par mois créé, déjà clos), le dernier budget, relu par id juste avant sa clôture, est clos s'il est encore actif</li>
     *     <li>écart &gt; {@value #MAX_MOIS_REMPLISSAGE} : WARN, mois intermédiaires non créés, le solde du dernier budget connu est repris</li>
     * </ul>
     * Appels au dépôt pour initialiser M (hors lecture et écriture de M par l'appelant) : 1 lecture {@code chargeDernierBudgetAvant},
     * puis, si le dernier budget est actif, 1 relecture par id ({@code chargeBudgetMensuel(id)}) avant sa clôture, et au plus
     * k + 1 écritures (k mois créés + clôture du dernier budget).
     */
    private Uni<BudgetMensuel> initialiserDepuisDernierBudget(CompteBancaire compteBancaire, BudgetMensuel budgetInitVide,
                                                              BudgetMensuel dernierBudget, Month moisPrecedent, int anneePrecedente) {
        if (dernierBudget == null) {
            LOGGER.debug("Aucun budget précédent : budget vierge");
            return Uni.createFrom().item(budgetInitVide);
        }
        // Garde : le mois d'un budget lu doit être renseigné pour calculer l'écart (donnée non conforme sinon)
        final DonneeCorrompueException moisAbsent = erreurSiMoisAbsent(dernierBudget, "impossible de déterminer l'écart avec "
                + moisPrecedent + "/" + anneePrecedente + " (compte " + compteBancaire.getId() + ")");
        if (moisAbsent != null) {
            return Uni.createFrom().failure(moisAbsent);
        }
        final int ecartMois = (anneePrecedente * 12 + moisPrecedent.getValue()) - (dernierBudget.getAnnee() * 12 + dernierBudget.getMois().getValue());
        if (ecartMois > MAX_MOIS_REMPLISSAGE) {
            LOGGER.warn("Compte {} : {} mois sans budget avant {}/{} (limite {}). Mois intermédiaires non créés, solde repris du dernier budget connu {}",
                    compteBancaire.getId(), ecartMois, moisPrecedent, anneePrecedente, MAX_MOIS_REMPLISSAGE, dernierBudget.getId());
            recalculSoldes(dernierBudget);
            budgetInitVide.getSoldes().setSoldeAtFinMoisPrecedent(dernierBudget.getSoldes().getSoldeAtFinMoisCourant());
            return Uni.createFrom().item(budgetInitVide);
        }
        if (ecartMois > 0) {
            LOGGER.info("Compte {} : {} mois intermédiaire(s) à créer jusqu'à {}/{}", compteBancaire.getId(), ecartMois, moisPrecedent, anneePrecedente);
        }
        return creerMoisIntermediaires(compteBancaire, dernierBudget, Math.max(ecartMois, 0))
                .map(budgetPrecedent -> {
                    LOGGER.debug("Budget précédent : {}", budgetPrecedent);
                    return initBudgetFromBudgetPrecedent(budgetInitVide, budgetPrecedent);
                });
    }

    /**
     * Crée, en mémoire puis en base, les {@code restants} budgets suivant {@code precedent}, et renvoie le dernier (clos).
     * Chaque budget intermédiaire est créé clos (#115 : opérations prévues reportées) et sauvegardé une seule fois ; aucune lecture.
     * Le budget {@code precedent} est relu puis clos et sauvegardé s'il est encore actif (#115, voir {@link #cloreBudgetSiActif}).
     *
     * @param compteBancaire compte
     * @param precedent      dernier budget connu ou budget intermédiaire déjà créé
     * @param restants       nombre de mois restant à créer après {@code precedent}
     * @return le budget du mois M-1, clos
     */
    private Uni<BudgetMensuel> creerMoisIntermediaires(CompteBancaire compteBancaire, BudgetMensuel precedent, int restants) {
        final DonneeCorrompueException moisAbsent = erreurSiMoisAbsent(precedent, "impossible de créer le mois suivant (compte " + compteBancaire.getId() + ")");
        if (moisAbsent != null) {
            return Uni.createFrom().failure(moisAbsent);
        }
        return cloreBudgetSiActif(precedent)
                .onItem().transformToUni(precedentClos -> {
                    if (restants <= 0) {
                        return Uni.createFrom().item(precedentClos);
                    }
                    // La version relue à la clôture a le même identifiant : son mois est vérifié aussi
                    final DonneeCorrompueException moisClosAbsent = erreurSiMoisAbsent(precedentClos, "impossible de créer le mois suivant (compte " + compteBancaire.getId() + ")");
                    if (moisClosAbsent != null) {
                        return Uni.createFrom().<BudgetMensuel>failure(moisClosAbsent);
                    }
                    final Month moisSuivant = precedentClos.getMois().plus(1);
                    final int anneeSuivante = Month.JANUARY.equals(moisSuivant) ? precedentClos.getAnnee() + 1 : precedentClos.getAnnee();
                    final BudgetMensuel intermediaire = initBudgetFromBudgetPrecedent(nouveauBudgetVide(compteBancaire, moisSuivant, anneeSuivante), precedentClos);
                    appliquerEtatBudget(intermediaire, false);
                    recalculSoldes(intermediaire);
                    return sauvegardeBudget(intermediaire)
                            .onItem().transformToUni(sauvegarde -> creerMoisIntermediaires(compteBancaire, intermediaire, restants - 1));
                });
    }

    /**
     * Clôture automatique (#115) d'un budget encore actif : le budget est <strong>relu par id juste avant la clôture</strong>
     * (comme {@link #setBudgetActif(String, boolean)}), pour ne pas écraser une écriture concurrente survenue depuis la lecture
     * initiale (ajout, modification ou suppression d'opération sur le mois précédent). Les opérations prévues sont reportées
     * sur la version relue, puis recalcul et sauvegarde. Un budget déjà clos (instantané ou version relue) n'est pas réécrit.
     * <p>
     * Coût : 1 lecture par id supplémentaire, uniquement quand une clôture est nécessaire (au plus une par initialisation de budget).
     * La fenêtre de concurrence est réduite à l'intervalle lecture-écriture de la clôture, comme pour toute écriture du service.
     * Une absence du budget à la relecture donne une {@link BudgetNotFoundException} (404), une erreur technique remonte.
     */
    private Uni<BudgetMensuel> cloreBudgetSiActif(BudgetMensuel budget) {
        if (!budget.isActif()) {
            return Uni.createFrom().item(budget);
        }
        final DonneeCorrompueException moisAbsent = erreurSiMoisAbsent(budget, "impossible de le clore");
        if (moisAbsent != null) {
            return Uni.createFrom().failure(moisAbsent);
        }
        return dataOperationsProvider.chargeBudgetMensuel(budget.getId())
                .onItem().transformToUni(budgetRelu -> {
                    if (!budgetRelu.isActif()) {
                        // clos entre-temps par un autre appel : rien à réécrire
                        return Uni.createFrom().item(budgetRelu);
                    }
                    final DonneeCorrompueException moisReluAbsent = erreurSiMoisAbsent(budgetRelu, "impossible de le clore");
                    if (moisReluAbsent != null) {
                        return Uni.createFrom().<BudgetMensuel>failure(moisReluAbsent);
                    }
                    appliquerEtatBudget(budgetRelu, false);
                    recalculSoldes(budgetRelu);
                    return sauvegardeBudget(budgetRelu).replaceWith(budgetRelu);
                });
    }

    /**
     * Construit un budget vierge actif pour le compte, le mois et l'année.
     */
    private BudgetMensuel nouveauBudgetVide(CompteBancaire compteBancaire, Month mois, int annee) {
        BudgetMensuel budgetInitVide = new BudgetMensuel();
        budgetInitVide.setActif(true);
        budgetInitVide.setAnnee(annee);
        budgetInitVide.setMois(mois);
        budgetInitVide.setIdCompteBancaire(compteBancaire.getId());
        budgetInitVide.setNewBudget(true);
        budgetInitVide.setId();
        budgetInitVide.setDateMiseAJour(LocalDateTime.now(clock));
        return budgetInitVide;
    }

    /**
     * Initialisation du budget à partir du budget du mois précédent
     *
     * @param budgetInitVide  budget à initialiser
     * @param budgetPrecedent budget du mois précédent
     */
    private BudgetMensuel initBudgetFromBudgetPrecedent(BudgetMensuel budgetInitVide, BudgetMensuel budgetPrecedent) {

        // Calcul
        BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.BUDGET, budgetInitVide.getId());
        if (budgetPrecedent != null) {
            LOGGER.info("Initialisation du budget à partir du budget précédent {}", budgetPrecedent.getId());
            recalculSoldes(budgetPrecedent);
            budgetInitVide.setIdCompteBancaire(budgetPrecedent.getIdCompteBancaire());
            // #116 : Le résultat du moins précédent est le compte réel, pas le compte avancé
            budgetInitVide.getSoldes().setSoldeAtFinMoisPrecedent(budgetPrecedent.getSoldes().getSoldeAtFinMoisCourant());
            budgetInitVide.setDateMiseAJour(LocalDateTime.now(clock));
            if (budgetPrecedent.getListeOperations() != null) {

                // Recopie de toutes les opérations reportées, non périodique (hors réserves, recopiées ci-dessous)
                budgetInitVide.getListeOperations().addAll(
                        budgetPrecedent.getListeOperations()
                                .stream()
                                .filter(op -> op.getReserve() == null && OperationEtatEnum.REPORTEE.equals(op.getEtat())
                                        && (op.getMensualite() == null || OperationPeriodiciteEnum.PONCTUELLE.equals(op.getMensualite().getPeriode())))
                                // .peek(op -> LOGGER.info("Opération reportée à copier : {}", op))
                                .map(op -> BudgetDataUtils.cloneOperationToMoisSuivant(op, clock))
                                .toList());

                // Recopie des réserves ponctuelles ou mensuelles (ADR-014) : reconduites à l'identique chaque mois
                budgetInitVide.getListeOperations().addAll(
                        budgetPrecedent.getListeOperations()
                                .stream()
                                .filter(op -> op.getReserve() != null && !ReserveUtils.isReservePeriodique(op))
                                .map(op -> BudgetDataUtils.cloneOperationToMoisSuivant(op, clock))
                                .toList());

                // Recopie de toutes les opérations périodiques (dont les réserves trimestrielles, semestrielles et annuelles : actives à l'échéance seulement)
                budgetInitVide.getListeOperations().addAll(
                        budgetPrecedent.getListeOperations()
                                .stream()
                                .filter(op -> (op.getReserve() == null || ReserveUtils.isReservePeriodique(op)) && op.getMensualite() != null && !OperationPeriodiciteEnum.PONCTUELLE.equals(op.getMensualite().getPeriode()))
                                // .peek(op -> LOGGER.info("Opération périodique reportée à copier : {}", op))
                                // Les opérations périodiques peuvent créer de nouvelles opérations (période suivante)
                                .map(ligneOperation -> BudgetDataUtils.cloneOperationPeriodiqueToMoisSuivant(ligneOperation, budgetInitVide.getMois(), budgetInitVide.getAnnee(), clock))
                                .flatMap(List::stream)
                                .toList());
            }
        }
        return budgetInitVide;
    }


    /**
     * Réinitialisation du budget
     *
     * @param idBudget budget mensuel
     * @return budget mensuel réinitialisé
     */
    @Override
    public Uni<BudgetMensuel> reinitialiserBudgetMensuel(String idBudget) {
        LOGGER.info("Réinitialisation du budget {}", idBudget);
        return avecRelanceSurConflit(() -> getBudgetAndCompteActif(idBudget)
                // Si pas d'erreur, réinitialisation du budget
                .onItem()
                .transformToUni(tuple -> initNewBudget(tuple.getItem2(), tuple.getItem1().getMois(), tuple.getItem1().getAnnee())
                        // Le budget réinitialisé remplace le budget existant : il en reprend la version (verrou optimiste) et n'est pas une création
                        .invoke(budgetReinitialise -> {
                            budgetReinitialise.setVersion(tuple.getItem1().getVersion());
                            budgetReinitialise.setNewBudget(false);
                        }))
                // recalcul de tous les soldes du budget courant
                .onItem().ifNotNull()
                .invoke(this::recalculSoldes)
                // Sauvegarde du budget
                .call(this::sauvegardeBudget));
    }

    /**
     * Budget mensuel actif
     *
     * @param idBudget id budget
     * @return résultat de l'activation
     */
    @Override
    public Uni<Boolean> isBudgetMensuelActif(String idBudget) {
        return this.dataOperationsProvider.isBudgetActif(idBudget);
    }

    /**
     * Dés/Activation du budget mensuel
     *
     * @param idBudgetMensuel id budget mensuel
     * @param budgetActif     etat du budget
     * @return budget mensuel mis à jour
     */
    @Override
    public Uni<BudgetMensuel> setBudgetActif(String idBudgetMensuel, boolean budgetActif) {
        LOGGER.info("{} du budget", budgetActif ? "Réouverture" : "Fermeture");

        return avecRelanceSurConflit(() -> dataOperationsProvider.chargeBudgetMensuel(idBudgetMensuel)
                .map(budgetMensuel -> appliquerEtatBudget(budgetMensuel, budgetActif))
                .onItem()
                .ifNotNull()
                .invoke(this::recalculSoldes)
                // Sauvegarde du budget
                .call(this::sauvegardeBudget));

    }


    /**
     * Applique l'état actif/clos à un budget (en mémoire) : à la clôture, toutes les opérations prévues sont reportées (#119 #141).
     */
    private BudgetMensuel appliquerEtatBudget(BudgetMensuel budgetMensuel, boolean budgetActif) {
        budgetMensuel.setActif(budgetActif);
        budgetMensuel.setDateMiseAJour(LocalDateTime.now(clock));
        if (!budgetActif) {
            LOGGER.info("Toutes les opérations prévues sont reportées :");
            budgetMensuel.getListeOperations()
                    .stream()
                    .filter(op -> OperationEtatEnum.PREVUE.equals(op.getEtat()))
                    .forEach(op -> {
                        LOGGER.info("[idOperation:{}] {} -> REPORTEE", op.getId(), op.getLibelle());
                        op.setEtat(OperationEtatEnum.REPORTEE);
                    });
        }
        return budgetMensuel;
    }

    /**
     * sauvegarde du budget Courant
     *
     * @param budget budget à sauvegarder
     */

    private Uni<BudgetMensuel> sauvegardeBudget(BudgetMensuel budget) {
        budget.setDateMiseAJour(LocalDateTime.now(clock));
        return dataOperationsProvider.sauvegardeBudgetMensuel(budget);
    }


    /* ***********************************
     *  			OPERATIONS
     ***********************************/

    /**
     * Ajout d'une opération dans le budget
     *
     * @param idBudget       identifiant de budget
     * @param ligneOperation ligne de dépense à ajouter
     * @return budget mensuel mis à jour
     */
    @Override
    public Uni<BudgetMensuel> addOrUpdateOperationInBudget(String idBudget, LigneOperation ligneOperation, String auteur) {
        return addOrUpdateOperationInBudget(idBudget, ligneOperation, auteur, false);
    }

    @Override
    public Uni<BudgetMensuel> createOperationInBudget(String idBudget, LigneOperation ligneOperation, String auteur) {
        return addOrUpdateOperationInBudget(idBudget, ligneOperation, auteur, true);
    }

    private Uni<BudgetMensuel> addOrUpdateOperationInBudget(String idBudget, LigneOperation ligneOperation, String auteur, boolean creation) {

        // #125 : Type de la catégorie = ESSENTIEL si non défini
        if (ligneOperation.getSsCategorie() != null && ligneOperation.getSsCategorie().getType() == null) {
            ligneOperation.getSsCategorie().setType(CategorieOperationTypeEnum.ESSENTIEL);
        }

        if (ligneOperation.getReserve() != null) {
            return validerReserve(ligneOperation)
                    .chain(() -> avecRelanceSurConflit(() -> ecritureOperationDansBudget(idBudget, ligneOperation, auteur, creation, true)));
        }
        return avecRelanceSurConflit(() -> ecritureOperationDansBudget(idBudget, ligneOperation, auteur, creation, false));
    }

    /**
     * Validation d'une réserve (ADR-014) : état figé à prévue (ou planifiée, pour une réserve périodique hors échéance), sous-catégorie renseignée et autorisée (flag en base, côté paramétrages).
     * L'unicité par sous-catégorie et par mois est contrôlée à l'écriture, sur le budget relu.
     */
    private Uni<Void> validerReserve(LigneOperation ligneOperation) {
        final boolean planifieeHorsEcheance = OperationEtatEnum.PLANIFIEE.equals(ligneOperation.getEtat()) && ReserveUtils.isReservePeriodique(ligneOperation);
        if (ligneOperation.getEtat() != null && !OperationEtatEnum.PREVUE.equals(ligneOperation.getEtat()) && !planifieeHorsEcheance) {
            return Uni.createFrom().failure(new BadParametersException("Une réserve a un état figé (prévue) : changement d'état refusé"));
        }
        if (ligneOperation.getSsCategorie() == null || ligneOperation.getSsCategorie().getId() == null) {
            return Uni.createFrom().failure(new BadParametersException("Une réserve doit être rattachée à une sous-catégorie"));
        }
        return this.parametragesService.getSsCategorieParId(ligneOperation.getSsCategorie().getId())
                .onItem().transformToUni(ssCategorie -> ssCategorie != null && ssCategorie.isReserveAutorisee()
                        ? Uni.createFrom().voidItem()
                        : Uni.createFrom().<Void>failure(new BadParametersException("Les réserves ne sont pas autorisées sur la sous-catégorie " + ligneOperation.getSsCategorie().getId())));
    }

    /**
     * Une tentative du cas d'usage « ajout ou modification d'une opération » : relecture du budget, application, recalcul, sauvegarde.
     */
    private Uni<BudgetMensuel> ecritureOperationDansBudget(String idBudget, LigneOperation ligneOperation, String auteur, boolean creation, boolean reserve) {
        Uni<BudgetMensuel> budgetSurCompteActif = getBudgetAndCompteActif(idBudget)
                // Si pas d'erreur, update de l'opération
                .onItem()
                .transform(Tuple2::getItem1)
                .chain(budget -> reserve ? verifierUniciteReserve(budget, ligneOperation) : Uni.createFrom().item(budget))
                .invoke(budget -> {
                    if (creation) {
                        ligneOperation.setId(BudgetDataUtils.resoudreIdCreation(ligneOperation.getId(), idsOperations(budget)));
                    }
                    BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.OPERATION, ligneOperation.getId());
                });


        return Uni.combine().all().unis(
                        budgetSurCompteActif,
                        Uni.createFrom().item(ligneOperation),
                        // On ne va charger la catégorie Remboursement - que pour un frais remboursable
                        BudgetDataUtils.isSsCategorieRemboursable(ligneOperation.getSsCategorie()) ? this.parametragesService.getSsCategorieParId(IdsCategoriesEnum.SS_CAT_REMBOURSEMENT.getId()) : Uni.createFrom().item((SsCategorieOperations) null))
                .asTuple()
                // Ajout des opérations standard et remboursement (si non nulle)
                .onItem().transformToUni(tuple -> {
                    try {
                        this.operationsAppProvider.addOrReplaceOperation(tuple.getItem1().getListeOperations(), tuple.getItem2(), auteur, tuple.getItem3());
                        return Uni.createFrom().item(tuple);
                    } catch (DataNotFoundException e) {
                        return Uni.createFrom().failure(e);
                    }
                })
                .onItem().transform(Tuple2::getItem1)
                // recalcul de tous les soldes du budget courant
                .onItem().ifNotNull()
                .invoke(this::recalculSoldes)
                // Sauvegarde du budget
                .call(this::sauvegardeBudget);
    }

    /**
     * Une seule réserve par sous-catégorie et par mois (ADR-014).
     */
    private static Uni<BudgetMensuel> verifierUniciteReserve(BudgetMensuel budget, LigneOperation ligneOperation) {
        final boolean doublon = budget.getListeOperations().stream()
                .anyMatch(op -> op.getReserve() != null
                        && op.getSsCategorie() != null && op.getSsCategorie().getId() != null
                        && op.getSsCategorie().getId().equals(ligneOperation.getSsCategorie().getId())
                        && !Objects.equals(op.getId(), ligneOperation.getId()));
        return doublon
                ? Uni.createFrom().failure(new ConflictException("Une réserve existe déjà pour cette sous-catégorie sur ce mois"))
                : Uni.createFrom().item(budget);
    }

    /**
     * Création des opérations de virement interne.
     * <p>
     * Écritures <strong>séquentielles</strong> (ADR-007) : opération sur le compte source, puis opération sur le compte
     * de destination. Si l'écriture cible échoue, l'opération source est retirée (compensation) et l'erreur d'origine
     * est propagée. Un échec de la compensation est loggé en ERROR (identifiants source et destination) et n'écrase pas
     * l'erreur d'origine.
     * <p>
     * Gardes avant toute écriture : opération non virement ou état absent (400), source = destination (400), compte destination introuvable (404),
     * compte destination clos (406).
     *
     * @param idBudget            identifiant du budget source
     * @param ligneOperation      ligne de dépense à ajouter
     * @param idCompteDestination identifiant du compte de destination
     * @return budget mensuel source mis à jour
     */
    @Override
    public Uni<BudgetMensuel> createOperationsVirementInterne(String idBudget, final LigneOperation ligneOperation, String idCompteDestination, String auteur) {
        return virementInterne(idBudget, ligneOperation, idCompteDestination, auteur, false);
    }

    @Override
    public Uni<BudgetMensuel> createNouvelleOperationVirementInterne(String idBudget, final LigneOperation ligneOperation, String idCompteDestination, String auteur) {
        return virementInterne(idBudget, ligneOperation, idCompteDestination, auteur, true);
    }

    private Uni<BudgetMensuel> virementInterne(String idBudget, final LigneOperation ligneOperation, String idCompteDestination, String auteur, boolean creation) {

        try {
            if (idBudget == null) {
                throw new BudgetNotFoundException("Erreur dans l'id du budget : identifiant absent");
            }
            final String idCompteSource = BudgetDataUtils.getCompteFromBudgetId(idBudget);
            final Month moisFromBudgetId = BudgetDataUtils.getMoisFromBudgetId(idBudget);
            final int anneeFromBudgetId = BudgetDataUtils.getAnneeFromBudgetId(idBudget);

            if (ligneOperation.getSsCategorie() == null || !IdsCategoriesEnum.SS_CAT_VIREMENT_INTERNE.getId().equals(ligneOperation.getSsCategorie().getId())) {
                LOGGER.error("L'opération {} n'est pas un virement interne. L'opération est annulée", ligneOperation.getLibelle());
                return Uni.createFrom().failure(new BadParametersException("L'opération " + ligneOperation + " n'est pas un virement interne"));
            }
            // Garde : état absent -> 400 (addOperationVirementInterne fait un switch sur l'état : NPE/500 et compensation systématique)
            if (ligneOperation.getEtat() == null) {
                LOGGER.error("Virement interne refusé : état de l'opération {} absent", ligneOperation.getLibelle());
                return Uni.createFrom().failure(new BadParametersException("Virement interne impossible : l'état de l'opération est obligatoire"));
            }
            // Garde (Q4) : virement vers le même compte -> 400 (BadParametersException, comme les autres paramètres invalides)
            if (idCompteSource.equals(idCompteDestination)) {
                LOGGER.error("Virement interne refusé : le compte source et le compte de destination sont identiques ({})", idCompteSource);
                return Uni.createFrom().failure(new BadParametersException("Virement interne impossible : le compte source et le compte de destination sont identiques"));
            }
            LOGGER.info("Ajout d'un virement interne de {} vers le compte {} > {} ", idBudget, idCompteDestination, ligneOperation);

            // Libellé d'origine : chaque tentative repart de ce libellé (la tentative précédente l'a préfixé « [vers ...] »)
            final String libelleOrigine = ligneOperation.getLibelle();
            // Lecture du budget et du compte source (actif), et un seul appel de lecture du compte de destination
            return avecRelanceSurConflit(() -> {
                ligneOperation.setLibelle(libelleOrigine);
                return Uni.combine().all().unis(
                            getBudgetAndCompteActif(idBudget).map(Tuple2::getItem1),
                            getCompteDestination(idCompteDestination))
                    .asTuple()
                    .chain(tuple -> {
                        CompteBancaire compteDestination = tuple.getItem2();
                        if (compteDestination == null) {
                            LOGGER.error("Virement interne refusé : compte de destination {} introuvable", idCompteDestination);
                            return Uni.createFrom().failure(new DataNotFoundException("Compte de destination " + idCompteDestination + " introuvable"));
                        }
                        // Garde (Q4) : compte de destination clos -> 406
                        if (!Boolean.TRUE.equals(compteDestination.isActif())) {
                            LOGGER.error("Virement interne refusé : le compte de destination {} est clos", idCompteDestination);
                            return Uni.createFrom().failure(new CompteClosedException("Impossible de créer un virement vers le compte " + idCompteDestination + " : il est cloturé"));
                        }
                        return virementInterneSequentiel(tuple.getItem1(), compteDestination, idCompteSource, idBudget, moisFromBudgetId, anneeFromBudgetId, ligneOperation, auteur, creation);
                    })
                    .invoke(budgetSource -> BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.BUDGET, idBudget).put(BusinessTraceContextKeyEnum.COMPTE, idCompteSource));
            });

        } catch (BudgetNotFoundException e) {
            LOGGER.error("Erreur lors de la création des opérations de virements internes", e);
            return Uni.createFrom().failure(e);
        }
    }

    /**
     * Lecture du compte de destination. Le client REST traduit déjà un 404 distant en {@link DataNotFoundException}
     * (AP004 T2.4) ; seul le libellé est précisé ici (compte de destination). Toute autre erreur est propagée inchangée.
     */
    private Uni<CompteBancaire> getCompteDestination(String idCompteDestination) {
        return this.comptesService.getCompteById(idCompteDestination)
                .onFailure(DataNotFoundException.class)
                .transform(erreur -> {
                    LOGGER.error("Virement interne refusé : compte de destination {} introuvable (404 du service comptes)", idCompteDestination);
                    return new DataNotFoundException("Compte de destination " + idCompteDestination + " introuvable");
                });
    }

    /**
     * Écritures séquentielles du virement interne : source, puis cible, avec compensation de la source si la cible échoue.
     *
     * @return budget source sauvegardé
     */
    private Uni<BudgetMensuel> virementInterneSequentiel(BudgetMensuel budgetSource, CompteBancaire compteDestination, String idCompteSource,
                                                         String idBudget, Month mois, int annee, LigneOperation ligneOperation, String auteur, boolean creation) {
        final String libelleOperation = ligneOperation.getLibelle();
        // L'id est garanti avant toute écriture : la compensation ciblée ($pull / $set / $push) en dépend.
        // Création : id client conservé s'il est un UUID valide et libre dans le budget source, sinon généré (aucun écrasement possible).
        // Modification (appel direct du service) : id fourni conservé, généré s'il est absent.
        if (creation) {
            ligneOperation.setId(BudgetDataUtils.resoudreIdCreation(ligneOperation.getId(), idsOperations(budgetSource)));
        } else if (ligneOperation.getId() == null || ligneOperation.getId().isBlank()) {
            ligneOperation.setId(UUID.randomUUID().toString());
        }
        final String idOperation = ligneOperation.getId();
        // Ligne d'origine (modification d'une opération existante) et son rang, capturés avant l'écriture source : null / -1 en cas de création.
        // addOrReplaceOperation remplace ou supprime la ligne sans modifier l'objet d'origine.
        final List<LigneOperation> operationsSource = budgetSource.getListeOperations();
        final int rangOriginal = indexOperation(operationsSource, idOperation);
        final LigneOperation operationOriginale = rangOriginal >= 0 ? operationsSource.get(rangOriginal) : null;

        // 1. Écriture source
        return ecrireOperationVirementSource(budgetSource, compteDestination, idBudget, ligneOperation, libelleOperation, auteur)
                // 2. Écriture cible, puis compensation de la source en cas d'échec (l'erreur d'origine est propagée)
                .chain(budgetSourceSauvegarde -> ecrireOperationVirementCible(compteDestination, idCompteSource, mois, annee, ligneOperation, libelleOperation, auteur, creation)
                        .replaceWith(budgetSourceSauvegarde)
                        .onFailure().recoverWithUni(erreur -> {
                            LOGGER.error("Echec de l'écriture du virement sur le compte {} : compensation de l'opération {} du compte {}", compteDestination.getId(), idOperation, idCompteSource, erreur);
                            return compenserVirementSource(budgetSourceSauvegarde, idOperation, operationOriginale, rangOriginal, idCompteSource, compteDestination.getId())
                                    // Conflit sur la cible avec compensation échouée : l'écriture source reste enregistrée, relancer le virement la dupliquerait
                                    .chain(compensee -> Uni.createFrom().<BudgetMensuel>failure(
                                            !Objects.requireNonNull(compensee).booleanValue() && erreur instanceof ModificationConcurrenteException ? new ConflitNonRelancable() : erreur));
                        }));
    }

    /**
     * Ajout de l'opération de virement (dépense) dans le budget du compte source, recalcul et sauvegarde.
     */
    private Uni<BudgetMensuel> ecrireOperationVirementSource(BudgetMensuel budgetSource, CompteBancaire compteDestination, String idBudget,
                                                             LigneOperation ligneOperation, String libelleOperation, String auteur) {
        return Uni.createFrom().item(budgetSource)
                .invoke(budget -> {
                    BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.BUDGET, idBudget).put(BusinessTraceContextKeyEnum.COMPTE, compteDestination.getId());
                    ligneOperation.setLibelle("[vers " + compteDestination.getId() + "] " + libelleOperation);
                })
                .chain(budget -> {
                    try {
                        this.operationsAppProvider.addOrReplaceOperation(budget.getListeOperations(), ligneOperation, auteur, null);
                    } catch (DataNotFoundException e) {
                        // Erreur propagée (F2a)
                        return Uni.createFrom().<BudgetMensuel>failure(e);
                    }
                    recalculSoldes(budget);
                    return sauvegardeBudget(budget);
                });
    }

    /**
     * Ajout de l'opération de virement (rentrée) dans le budget du compte de destination, recalcul et sauvegarde.
     */
    private Uni<BudgetMensuel> ecrireOperationVirementCible(CompteBancaire compteDestination, String idCompteSource, Month mois, int annee,
                                                            LigneOperation ligneOperation, String libelleOperation, String auteur, boolean creation) {
        return chargerBudgetMensuelSurCompteActif(compteDestination, mois, annee, ModeChargement.ECRITURE)
                .chain(budgetCible -> {
                    // Création : l'id doit être libre côté cible (sinon l'opération existante serait écrasée) ; l'échec déclenche la compensation de la source
                    if (creation && contientIdOperation(budgetCible, ligneOperation.getId())) {
                        return Uni.createFrom().<BudgetMensuel>failure(new ConflictException("Virement interne impossible : l'id d'opération " + ligneOperation.getId() + " existe déjà sur le compte de destination"));
                    }
                    BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.BUDGET, budgetCible.getId()).put(BusinessTraceContextKeyEnum.COMPTE, idCompteSource);
                    String libelleOperationCible = "[depuis " + idCompteSource + "] " + libelleOperation;
                    int nombreOperationsAvant = budgetCible.getListeOperations().size();
                    this.operationsAppProvider.addOperationVirementInterne(budgetCible.getListeOperations(), ligneOperation, libelleOperationCible, auteur);
                    if (creation) {
                        budgetCible.getListeOperations().get(nombreOperationsAvant).setId(ligneOperation.getId());
                    }
                    return Uni.createFrom().item(budgetCible);
                })
                .invoke(this::recalculSoldes)
                .call(this::sauvegardeBudget);
    }

    private static List<String> idsOperations(BudgetMensuel budget) {
        return budget.getListeOperations().stream().map(LigneOperation::getId).toList();
    }

    private static boolean contientIdOperation(BudgetMensuel budget, String idOperation) {
        return idsOperations(budget).stream().anyMatch(id -> id != null && id.equalsIgnoreCase(idOperation));
    }

    /**
     * Rang d'une opération dans la liste, recherchée par identifiant.
     *
     * @return l'index de l'opération, ou {@code -1} si absente
     */
    private static int indexOperation(List<LigneOperation> operations, String idOperation) {
        return IntStream.range(0, operations.size())
                .filter(i -> idOperation.equals(operations.get(i).getId()))
                .findFirst().orElse(-1);
    }

    /**
     * Compensation ciblée de l'écriture source (ADR-007) : création -> l'opération est retirée ; modification -> la ligne
     * d'origine est restaurée (ré-insérée à son rang d'origine si la ligne a disparu de la liste, par exemple suppression concurrente).
     * Seule {@code listeOperations} est modifiée en base (pas de réécriture du budget entier),
     * avec les soldes et totaux recalculés sur le snapshot mémoire. Un échec de compensation est loggé en ERROR avec les
     * identifiants source et destination, et n'est pas propagé.
     *
     * @return {@code true} si la compensation a abouti, {@code false} si elle a échoué
     */
    private Uni<Boolean> compenserVirementSource(BudgetMensuel budgetSource, String idOperation, LigneOperation operationOriginale, int rangOriginal,
                                              String idCompteSource, String idCompteDestination) {
        return Uni.createFrom().item(budgetSource)
                .invoke(budget -> {
                    if (operationOriginale == null) {
                        this.operationsAppProvider.deleteOperation(budget.getListeOperations(), idOperation);
                    } else {
                        List<LigneOperation> operations = budget.getListeOperations();
                        final int indexExistant = indexOperation(operations, idOperation);
                        if (indexExistant >= 0) {
                            operations.set(indexExistant, operationOriginale);
                        } else {
                            // Ligne absente de la liste (suppression concurrente) : ré-insertion à son rang d'origine
                            // (l'ordre de la liste est visible de l'utilisateur) ; rang inconnu (négatif) ou hors liste : en fin de liste, comme en base
                            final int rang = rangOriginal >= 0 && rangOriginal <= operations.size() ? rangOriginal : operations.size();
                            operations.add(rang, operationOriginale);
                        }
                    }
                    recalculSoldes(budget);
                    budget.setDateMiseAJour(LocalDateTime.now(clock));
                })
                .chain(budget -> dataOperationsProvider.compenseOperation(budget, idOperation, operationOriginale, rangOriginal))
                .replaceWith(Boolean.TRUE)
                .onFailure().recoverWithUni(erreurCompensation -> {
                    LOGGER.error("ECHEC de la compensation du virement interne : l'opération {} reste modifiée/ajoutée dans le budget du compte source {} alors que le virement vers {} a échoué. Intervention manuelle nécessaire",
                            idOperation, idCompteSource, idCompteDestination, erreurCompensation);
                    return Uni.createFrom().item(Boolean.FALSE);
                });
    }

    /**
     * Ajout d'une opération dans le budget
     *
     * @param idBudget    identifiant de budget
     * @param idOperation ligne de dépense à ajouter
     * @return budget mensuel mis à jour
     */
    @Override
    public Uni<BudgetMensuel> deleteOperationInBudget(String idBudget, String idOperation) {

        BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.OPERATION, idOperation);
        return avecRelanceSurConflit(() -> getBudgetAndCompteActif(idBudget)
                // Si pas d'erreur, update de l'opération
                .onItem()
                .transform(Tuple2::getItem1)
                .invoke(budget -> this.operationsAppProvider.deleteOperation(budget.getListeOperations(), idOperation))
                // recalcul de tous les soldes du budget courant
                .onItem().ifNotNull()
                .invoke(this::recalculSoldes)
                // Sauvegarde du budget
                .call(this::sauvegardeBudget));
    }


    /**
     * @param idCompte id du compte
     * @param auteur   utilisateur authentifié
     * @return liste des libellés d'opérations
     */
    @Override
    public Multi<LibelleCategorieOperation> getLibellesOperations(String idCompte, String auteur) {
        return this.operationsAppProvider.getLibellesOperations(idCompte);
    }



    /**
     * Récupration de l'intervalle des budgets mensuels pour un compte
     * @param idCompte id du compte
     * @return intervalle des budgets mensuels pour un compte
     */
    @Override
    public Uni<Instant[]> getiIntervalleBudgets(String idCompte){
        return this.operationsAppProvider.getIntervalleBudgets(idCompte);
    }

}
