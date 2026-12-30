package io.github.vzwingma.finances.budget.serverless.services.operations.utils;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.IdsCategoriesEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.BudgetMensuel;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.*;
import io.github.vzwingma.finances.budget.services.communs.utils.data.BudgetDateTimeUtils;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.BudgetNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utilitaire de data
 *
 * @author vzwingma
 */
public class BudgetDataUtils {

    protected static final Logger LOGGER = LoggerFactory.getLogger(BudgetDataUtils.class);


    private BudgetDataUtils() {
        // constructeur privé
    }


    /** Id d'un budget : {@code <idCompte>_<AAAA>_<MM>}. L'id du compte peut lui-même contenir des {@code _} : seul le suffixe est analysé, depuis la fin. */
    private static final Pattern PATTERN_ID_BUDGET = Pattern.compile("^(.+)_(\\d{4})_(\\d{1,2})$");

    private static Matcher analyserId(String budgetId, String partie) throws BudgetNotFoundException {
        Matcher matcher = PATTERN_ID_BUDGET.matcher(budgetId);
        if (!matcher.matches()) {
            throw new BudgetNotFoundException("Erreur dans l'id du budget " + budgetId + ". Données (" + partie + ") incohérentes");
        }
        return matcher;
    }

    /**
     * @param budgetId id budget
     * @return le mois à partir de l'id
     * @throws BudgetNotFoundException budget introuvable car erreur d'id
     */
    public static Month getMoisFromBudgetId(String budgetId) throws BudgetNotFoundException {
        if (budgetId != null) {
            Matcher matcher = analyserId(budgetId, "mois");
            try {
                return Month.of(Integer.parseInt(matcher.group(3)));
            } catch (DateTimeException _) {
                throw new BudgetNotFoundException("Erreur dans l'id du budget " + budgetId + ". Données (mois) incohérentes");
            }
        }
        return null;
    }

    /**
     * @param budgetId id budget
     * @return l'id du compte : l'id du budget privé de son suffixe {@code _AAAA_MM} (l'id du compte peut contenir des {@code _})
     * @throws BudgetNotFoundException budget introuvable car erreur d'id
     */
    public static String getCompteFromBudgetId(String budgetId) throws BudgetNotFoundException {
        if (budgetId != null) {
            return analyserId(budgetId, "compte").group(1);
        }
        return null;
    }

    /**
     * Extrait l'année de l'id budget
     *
     * @param budgetId id budget
     * @return la valeur de l'année à partir de l'id
     * @throws BudgetNotFoundException budget introuvable car erreur d'id
     */
    public static Integer getAnneeFromBudgetId(String budgetId) throws BudgetNotFoundException {
        if (budgetId != null) {
            return Integer.parseInt(analyserId(budgetId, "année").group(2));
        }
        return null;
    }


    /**
     * Raz calculs
     *
     * @param budget : budget à modifier
     */
    public static void razCalculs(BudgetMensuel budget) {
        budget.getTotauxParCategories().clear();
        budget.getTotauxParSSCategories().clear();
        budget.getTotauxParTypeCategories().clear();

        /*
         * #129 - Si le budget contient des actifs investis, on ne reporte pas le solde du mois précédent, et on remet à 0 les soldes à maintenant et à fin de mois courant
         * Le recalcul des soldes se fera à partir des opérations du mois (dont les actifs), et non à partir du solde du mois précédent
         * **/
        boolean hasActifsInvests = budget.getListeOperations() != null && budget.getListeOperations().stream()
                .anyMatch(op -> op.getCategorie() != null && IdsCategoriesEnum.CAT_ACTIFS_INVESTS.getId().equals(op.getCategorie().getId()));

        if (hasActifsInvests) {
            budget.getSoldes().setSoldeAtMaintenant(0D);
            budget.getSoldes().setSoldeAtFinMoisCourant(0D);
        }
        else {
            budget.getSoldes().setSoldeAtMaintenant(budget.getSoldes().getSoldeAtFinMoisPrecedent());
            budget.getSoldes().setSoldeAtFinMoisCourant(budget.getSoldes().getSoldeAtFinMoisPrecedent());
        }
    }


    /**
     * Ajout du solde à fin du mois courant
     *
     * @param soldes        soldes du budget à modifier
     * @param soldeAAjouter valeur à ajouter
     */
    public static void ajouteASoldeNow(BudgetMensuel.Soldes soldes, double soldeAAjouter) {
        soldes.setSoldeAtMaintenant(soldes.getSoldeAtMaintenant() + soldeAAjouter);
    }

    /**
     * Ajout du solde à fin du mois courant
     *
     * @param soldes        soldes du budget à modifier
     * @param soldeAAjouter valeur à ajouter
     */
    public static void ajouteASoldeFin(BudgetMensuel.Soldes soldes, double soldeAAjouter) {
        soldes.setSoldeAtFinMoisCourant(soldes.getSoldeAtFinMoisCourant() + soldeAAjouter);
    }


    /**
     * Clone d'une ligne opération (horloge système UTC)
     *
     * @param ligneOperation : ligneOpérations à cloner
     * @return Ligne dépense clonée
     */
    public static LigneOperation cloneOperationToMoisSuivant(LigneOperation ligneOperation) {
        return cloneOperationToMoisSuivant(ligneOperation, Clock.systemUTC());
    }

    /**
     * Clone d'une ligne opération
     *
     * @param ligneOperation : ligneOpérations à cloner
     * @param clock          horloge applicative (ADR-004) utilisée pour dater le clone
     * @return Ligne dépense clonée
     */
    public static LigneOperation cloneOperationToMoisSuivant(LigneOperation ligneOperation, Clock clock) {
        LigneOperation ligneOperationClonee = new LigneOperation();
        ligneOperationClonee.setId(UUID.randomUUID().toString());
        ligneOperationClonee.setLibelle(ligneOperation.getLibelle());
        if (ligneOperation.getCategorie() != null) {
            LigneOperation.Categorie cat = new LigneOperation.Categorie();
            cat.setId(ligneOperation.getCategorie().getId());
            cat.setLibelle(ligneOperation.getCategorie().getLibelle());
            ligneOperationClonee.setCategorie(cat);
        }
        if (ligneOperation.getSsCategorie() != null) {
            LigneOperation.SsCategorie ssCatClonee = new LigneOperation.SsCategorie();
            ssCatClonee.setId(ligneOperation.getSsCategorie().getId());
            ssCatClonee.setLibelle(ligneOperation.getSsCategorie().getLibelle());
            ssCatClonee.setType(ligneOperation.getSsCategorie().getType());
            ligneOperationClonee.setSsCategorie(ssCatClonee);
        }
        ligneOperationClonee.setAutresInfos(new LigneOperation.AddInfos());
        ligneOperationClonee.getAutresInfos().setDateMaj(LocalDateTime.now(clock));
        // #73
        LocalDate nextDate = null;
        if(ligneOperation.getAutresInfos() != null && ligneOperation.getAutresInfos().getDateOperation() != null){
            nextDate = ligneOperation.getAutresInfos().getDateOperation().plusMonths(1);
        }
        ligneOperationClonee.getAutresInfos().setDateOperation(nextDate);
        ligneOperationClonee.setEtat(OperationEtatEnum.PREVUE);
        ligneOperationClonee.setTypeOperation(ligneOperation.getTypeOperation());
        ligneOperationClonee.putValeurFromSaisie(Math.abs(ligneOperation.getValeur()));
        // Réserve (ADR-014) : reconduite à l'identique (montant repris), restant et alerte recalculés ; état figé à PREVUE
        if (ligneOperation.getReserve() != null) {
            ligneOperationClonee.setReserve(new LigneOperation.Reserve());
            ligneOperationClonee.setEtat(OperationEtatEnum.PREVUE);
        }
        // On ne copie pas les statuts (car nouvelle opération) et on recalcule les status
        return ligneOperationClonee;
    }


    /**
     * Clone d'une ligne opération (horloge système UTC)
     *
     * @return Ligne dépense clonée
     */
    public static List<LigneOperation> cloneOperationPeriodiqueToMoisSuivant(final LigneOperation ligneOperation, Month moisCible, int anneeCible) {
        return cloneOperationPeriodiqueToMoisSuivant(ligneOperation, moisCible, anneeCible, Clock.systemUTC());
    }

    /**
     * Clone d'une ligne opération
     *
     * @param clock horloge applicative (ADR-004) utilisée pour dater le clone et calculer la date budget cible
     * @return Ligne dépense clonée
     */
    public static List<LigneOperation> cloneOperationPeriodiqueToMoisSuivant(final LigneOperation ligneOperation, Month moisCible, int anneeCible, Clock clock) {
        List<LigneOperation> lignesOperationClonees = new ArrayList<>();

        LigneOperation ligneOperationClonee = cloneOperationToMoisSuivant(ligneOperation, clock);

        /*
         *  Recalcul des mensualités et des récurrences
         */
        if (ligneOperation.getMensualite() != null && ligneOperation.getMensualite().getPeriode() != null) {

            LigneOperation.Mensualite mensualiteClonee = new LigneOperation.Mensualite();
            mensualiteClonee.setPeriode(ligneOperation.getMensualite().getPeriode());
            mensualiteClonee.setDateFin(ligneOperation.getMensualite().getDateFin());

            int prochaineMensualite = ligneOperation.getMensualite().getProchaineEcheance() - 1;

            // Si une opération était à échéance, mais a été reportée - on la réinjecte, en retard (jamais une réserve : le non-consommé est abandonné)
            if (ligneOperation.getReserve() == null && ligneOperation.getMensualite().getProchaineEcheance() == ligneOperation.getMensualite().getPeriode().getNbMois()
                    && OperationEtatEnum.REPORTEE.equals(ligneOperation.getEtat())) {
                cloneOperationAEcheanceReportee(lignesOperationClonees, ligneOperation, clock);
            }

            defnirEtatEtEcheance(ligneOperationClonee, mensualiteClonee, prochaineMensualite);

            LocalDate dateBudgetCible = LocalDate.now(clock).withMonth(moisCible.getValue()).withYear(anneeCible);
            if(!gererDateFinMensualite(ligneOperationClonee, ligneOperation.getMensualite().getDateFin(), dateBudgetCible)){
                // La date de fin de mensualité est dépassée - ne pas cloner
                return lignesOperationClonees;
            }
            ligneOperationClonee.setMensualite(mensualiteClonee);
        }

        lignesOperationClonees.add(ligneOperationClonee);
        return lignesOperationClonees;
    }

    /**
     * Définir l'état et l'échéance de la mensualité clonée
     *
     * @param ligneOperationClonee opération clonée
     * @param mensualiteClonee mensualité clonée
     * @param prochaineMensualite prochaine échéance
     */
    private static void defnirEtatEtEcheance(LigneOperation ligneOperationClonee, LigneOperation.Mensualite mensualiteClonee, int prochaineMensualite) {
        // Si la mensualité arrive à échéance, elle est prévue, et la prochaine échéance est réinitalisée
        if (prochaineMensualite == 0) {
            ligneOperationClonee.setEtat(OperationEtatEnum.PREVUE);
            mensualiteClonee.setProchaineEcheance(mensualiteClonee.getPeriode().getNbMois());
        }
        // Si l'échéance est dans le passé, on laisse la mensualité de base et prévue - tagguée en retard
        else if (prochaineMensualite < 0) {
            ligneOperationClonee.setEtat(OperationEtatEnum.PREVUE);
            mensualiteClonee.setProchaineEcheance(prochaineMensualite);
        }
        // Si l'échéance est dans le futur, on laisse la mensualité de base et reportée
        else {
            ligneOperationClonee.setEtat(OperationEtatEnum.PLANIFIEE);
            mensualiteClonee.setProchaineEcheance(prochaineMensualite);
        }
    }

    /**
     * Gérer la date de fin de mensualité
     *
     * @param ligneOperationClonee opération clonée
     * @param dateFinMensualite date de fin de mensualité
     * @param dateBudgetCible date budget cible
     * @return true si on doit continuer le clonage, false sinon
     */
    private static boolean gererDateFinMensualite(LigneOperation ligneOperationClonee, LocalDate dateFinMensualite, LocalDate dateBudgetCible) {
        if(dateFinMensualite == null){
            return true;
        }

        if(dateFinMensualite.getMonthValue() == dateBudgetCible.getMonthValue() && dateFinMensualite.getYear() == dateBudgetCible.getYear()){
            // La date de fin de mensualité est atteinte - dernière échéance
            if (ligneOperationClonee.getStatuts() == null){
                ligneOperationClonee.setStatuts(new ArrayList<>());
            }
            ligneOperationClonee.getStatuts().add(OperationStatutEnum.DERNIERE_ECHEANCE);
            return true;
        }

        return !dateFinMensualite.isBefore(dateBudgetCible);
    }

    /**
     * Opération périodique à échéance qui est reportée en retard
     *
     * @param lignesOperationClonees liste des opérations
     * @param ligneOperation         opération à traiter
     * @param clock                  horloge applicative (ADR-004) utilisée pour dater le clone
     */
    private static void cloneOperationAEcheanceReportee(List<LigneOperation> lignesOperationClonees, LigneOperation ligneOperation, Clock clock) {
        if (LOGGER.isWarnEnabled() && ligneOperation.getMensualite() != null && ligneOperation.getMensualite().getPeriode() != null) {
            LOGGER.warn("L'opération périodique {} est reportée : en retard", ligneOperation.getMensualite().getPeriode().name());
        }
        LigneOperation ligneOperationEcheanceReportee = cloneOperationToMoisSuivant(ligneOperation, clock);
        if (ligneOperationEcheanceReportee.getStatuts() == null){
            ligneOperationEcheanceReportee.setStatuts(new ArrayList<>());
        }
        if(ligneOperationEcheanceReportee.getStatuts().isEmpty()
        || !ligneOperationEcheanceReportee.getStatuts().contains(OperationStatutEnum.EN_RETARD)){
            ligneOperationEcheanceReportee.getStatuts().add(OperationStatutEnum.EN_RETARD);
        }
        LigneOperation.Mensualite echeanceReportee = new LigneOperation.Mensualite();
        echeanceReportee.setPeriode(OperationPeriodiciteEnum.PONCTUELLE);
        echeanceReportee.setProchaineEcheance(-1);
        echeanceReportee.setDateFin(null);
        ligneOperationEcheanceReportee.setMensualite(echeanceReportee);
        lignesOperationClonees.add(ligneOperationEcheanceReportee);
    }

    /**
     * @param listeOperations liste des opérations
     * @return date max d'une liste de dépenses
     */
    public static LocalDate getMaxDateListeOperations(List<LigneOperation> listeOperations) {

        LocalDate localDateDerniereOperation = BudgetDateTimeUtils.localDateNow();

        if (listeOperations != null && !listeOperations.isEmpty()) {
            // Comparaison de date

            Comparator<LigneOperation> comparator = Comparator.comparing(LigneOperation::retrieveDateOperation, (date1, date2) -> {
                if (date1 == null) {
                    return 1;
                } else if (date2 == null) {
                    return -1;
                } else if (date1.equals(date2)) {
                    return 0;
                } else {
                    return date1.isBefore(date2) ? -1 : 1;
                }
            });
            Optional<LigneOperation> maxDate = listeOperations.stream().max(comparator);
            if (maxDate.get().retrieveDateOperation() != null) {
                localDateDerniereOperation = maxDate.get().retrieveDateOperation();
            }
        }
        return localDateDerniereOperation;
    }


    /**
     * @param valeurS valeur en String
     * @return la valeur d'un String en double
     */
    public static Double getValueFromString(String valeurS) {

        if (valeurS != null) {
            valeurS = valeurS.replace(",", ".");
            try {
                return Double.valueOf(valeurS);
            } catch (Exception _) {
                // Erreur de parsing
            }
        }
        return null;
    }


    /**
     * @param valeurS valeur en String
     * @return la valeur du String sans le tag [xxx]
     */
    public static String deleteTagFromString(String valeurS) {

        if (valeurS != null) {
            return valeurS.replaceAll("\\[.*]", "").trim();
        }
        return null;
    }


    /**
     * Liste des sous catégories des frais remboursables
     */
    private static final IdsCategoriesEnum[] sousCatsFraisRemboursables = {
            IdsCategoriesEnum.SS_CAT_FRAIS_REMBOURSABLE_PRO_NDF,
            IdsCategoriesEnum.SS_CAT_FRAIS_REMBOURSABLE_SANTE_DENTISTE,
            IdsCategoriesEnum.SS_CAT_FRAIS_REMBOURSABLE_SANTE_MEDECIN,
            IdsCategoriesEnum.SS_CAT_FRAIS_REMBOURSABLE_SANTE_OPTICIEN,
            IdsCategoriesEnum.SS_CAT_FRAIS_REMBOURSABLE_SANTE_PHARMACIE,
    };

    /**
     *
     * @param sousCategorieOperation sous catégorie de l'opération
     * @return si la sous catégorie est un frais remboursable ({@code false} si la sous catégorie ou son id est null)
     */
    public static boolean isSsCategorieRemboursable(LigneOperation.Categorie sousCategorieOperation){
        if (sousCategorieOperation == null || sousCategorieOperation.getId() == null) {
            return false;
        }
        return Arrays.stream(sousCatsFraisRemboursables)
                .anyMatch(id -> id.getId().equals(sousCategorieOperation.getId()));
    }

    private static final Pattern UUID_PATTERN = Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    /**
     * Identifiant d'une opération à créer : l'id fourni par le client est conservé s'il est un UUID valide
     * absent de {@code idsExistants}. Sinon (absent, mal formé, en collision), un nouvel UUID est généré.
     * Un id forgé ne peut ainsi jamais écraser une opération existante.
     *
     * @param idClient     id fourni par le client (peut être null)
     * @param idsExistants ids des opérations déjà présentes
     * @return id à utiliser pour la création (en minuscules)
     */
    public static String resoudreIdCreation(String idClient, Collection<String> idsExistants) {
        if (idClient != null && UUID_PATTERN.matcher(idClient).matches()) {
            String idNormalise = idClient.toLowerCase(Locale.ROOT);
            if (!idExiste(idsExistants, idNormalise)) {
                return idNormalise;
            }
        }
        String idGenere;
        do {
            idGenere = UUID.randomUUID().toString();
        } while (idExiste(idsExistants, idGenere));
        return idGenere;
    }

    private static boolean idExiste(Collection<String> idsExistants, String idRecherche) {
        return idsExistants.stream().anyMatch(id -> id != null && id.equalsIgnoreCase(idRecherche));
    }
}
