package io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget;

import com.fasterxml.jackson.annotation.JsonIgnore;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ext.javatime.deser.LocalDateTimeDeserializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.services.communs.data.abstrait.AbstractAPIObjectModel;
import io.github.vzwingma.finances.budget.services.communs.utils.data.BudgetDateTimeUtils;
import io.quarkus.mongodb.panache.common.MongoEntity;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.Month;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Budget du mois
 *
 * @author vzwingma
 */
@MongoEntity(collection = "budgets")
@Getter
@Setter
@NoArgsConstructor
public class BudgetMensuel extends AbstractAPIObjectModel {

    @Serial
    private static final long serialVersionUID = 4393433203514049021L;

    @Schema(description = "Identifiant")
    public String id;


    /**
     * Mois du budget (au sens CALENDAR)
     */
    @Schema(description = "Mois du budget", requiredMode = Schema.RequiredMode.REQUIRED)
    private Month mois;
    /**
     * année du budget
     */
    @Schema(description = "Année du budget", requiredMode = Schema.RequiredMode.REQUIRED)
    private int annee;
    /**
     * Budget actif
     */
    @Schema(description = "Etat d'activité", requiredMode = Schema.RequiredMode.REQUIRED)
    private boolean actif = false;

    //@Transient
    private transient boolean newBudget = false;

    /**
     * Version du document pour le verrou optimiste (AP004 T4.2-V, ADR-011). Persistée dans MongoDB (champ {@code version}),
     * absente du JSON de l'API ({@code @JsonIgnore}) : le contrat et le schéma OpenAPI sont inchangés. 0 pour un document
     * nouveau ou historique (champ absent).
     */
    @JsonIgnore
    private long version = 0L;
    /**
     * Date de mise à jour
     */
    @Schema(description = "Date de mise à jour")
    @JsonDeserialize(using = LocalDateTimeDeserializer.class)
    @JsonSerialize(using = LocalDateTimeSerializer.class)
    private LocalDateTime dateMiseAJour;
    /**
     * Compte bancaire
     */
    @Schema(description = "Id du compte bancaire", requiredMode = Schema.RequiredMode.REQUIRED)
    private String idCompteBancaire;

    /**
     * Liste des opérations
     */
    @Schema(description = "Liste des opérations", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<LigneOperation> listeOperations = new ArrayList<>();
    /**
     * Résultats Totaux
     */
    @Schema(description = "Soldes", requiredMode = Schema.RequiredMode.REQUIRED)
    private Soldes soldes = new Soldes();
    @Schema(description = "Totaux par catégorie")
    private Map<String, TotauxCategorie> totauxParCategories = new HashMap<>();
    @Schema(description = "Totaux par sous catégories")
    private Map<String, TotauxCategorie> totauxParSSCategories = new HashMap<>();
    @Schema(description = "Totaux par type de catégories")
    private Map<String, TotauxCategorie> totauxParTypeCategories = new HashMap<>();

    /**
     * @return the id
     */
    public String getId() {
        if (id == null) {
            setId();
        }
        return id;
    }

    /**
     * Set id à partir des informations fonctionnelles
     */
    public void setId() {
        this.id = getBudgetId(this.idCompteBancaire, this.mois, this.annee);
    }

    /**
     * @param idCompte id compte bancaire
     * @param mois     mois
     * @param annee    année
     * @return id de budget
     */
    public static String getBudgetId(String idCompte, Month mois, int annee) {
        Objects.requireNonNull(mois, "Le mois ne peut pas être null pour construire l'id du budget");
        return String.format("%s_%s_%s", idCompte, annee, String.format("%02d", mois.getValue()));
    }


    /* (non-Javadoc)
     * @see java.lang.Object#toString()
     */
    @Override
    public String toString() {
        return String.format("BudgetMensuel [id=%s, mois=%s, annee=%s, actif=%s, dateMiseAJour=%s, idCompteBancaire=%s, soldes=%s], %s opérations", id, mois, annee, actif, dateMiseAJour != null ? BudgetDateTimeUtils.getLibelleDate(dateMiseAJour) : "null", idCompteBancaire, soldes, listeOperations != null ? listeOperations.size() : 0);
    }

    /**
     * Totaux
     */
    @Getter
    @NoArgsConstructor
    @Schema(description = "Soldes", name = "BudgetSoldes")
    public static class Soldes implements Serializable {

        @Serial
        private static final long serialVersionUID = 649769139203031253L;
        @Schema(description = "Solde à la fin du mois précédent")
        private Double soldeAtFinMoisPrecedent = 0D;
        @Schema(description = "Solde à date")
        private Double soldeAtMaintenant = 0D;
        @Schema(description = "Solde à la fin du mois courant")
        private Double soldeAtFinMoisCourant = 0D;


        public void setSoldeAtFinMoisPrecedent(Double soldeAtFinMoisPrecedent) {
            BigDecimal bd = BigDecimal.valueOf(soldeAtFinMoisPrecedent).setScale(2, RoundingMode.HALF_UP);
            this.soldeAtFinMoisPrecedent = bd.doubleValue();
        }

        public void setSoldeAtMaintenant(Double soldeAtMaintenant) {
            BigDecimal bd = BigDecimal.valueOf(soldeAtMaintenant).setScale(2, RoundingMode.HALF_UP);
            this.soldeAtMaintenant = bd.doubleValue();
        }

        public void setSoldeAtFinMoisCourant(Double soldeAtFinMoisCourant) {
            BigDecimal bd = BigDecimal.valueOf(soldeAtFinMoisCourant).setScale(2, RoundingMode.HALF_UP);
            this.soldeAtFinMoisCourant = bd.doubleValue();
        }

        @Override
        public String toString() {
            return String.format("Soldes [soldeAtFinMoisPrecedent=%s, soldeAtMaintenant=%s, soldeAtFinMoisCourant=%s]", soldeAtFinMoisPrecedent, soldeAtMaintenant, soldeAtFinMoisCourant);
        }
    }
}
