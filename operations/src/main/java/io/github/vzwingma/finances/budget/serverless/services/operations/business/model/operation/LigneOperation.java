package io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation;

import com.fasterxml.jackson.annotation.JsonIgnore;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ext.javatime.deser.LocalDateDeserializer;
import tools.jackson.databind.ext.javatime.deser.LocalDateTimeDeserializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateSerializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import io.github.vzwingma.finances.budget.services.communs.data.abstrait.AbstractAPIObjectModel;
import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperationTypeEnum;
import io.github.vzwingma.finances.budget.services.communs.data.model.SsCategorieOperations;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.Setter;
import org.bson.codecs.pojo.annotations.BsonIgnore;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Ligne de dépense dans un budget mensuel
 *
 * @author vzwingma
 */
@Getter
@Setter
@NoArgsConstructor
public class LigneOperation extends AbstractAPIObjectModel implements Comparable<LigneOperation> {

    /**
     *
     */
    @Serial
    private static final long serialVersionUID = -2932267709864103657L;
    // Id
    @Schema(description = "Identifiant de l'opération")
    private String id;

    // Libellé
    @Schema(description = "Libellé", requiredMode = Schema.RequiredMode.REQUIRED)
    private String libelle;

    // Catégorie
    @Schema(description = "Catégorie")
    private Categorie categorie;
    @Schema(description = "Sous catégorie")
    private SsCategorie ssCategorie;

    // Type de dépense
    @Schema(description = "Type de dépense", requiredMode = Schema.RequiredMode.REQUIRED)
    private OperationTypeEnum typeOperation;
    // Etat de la ligne
    @Schema(description = "Etat de l'opération", requiredMode = Schema.RequiredMode.REQUIRED)
    private OperationEtatEnum etat;
    // Valeur
    @Schema(description = "Valeur", requiredMode = Schema.RequiredMode.REQUIRED)
    private Double valeur;

    // Périodicité
    @Schema(description = "Opération périodique ?")
    private Mensualite mensualite;

    @Schema(description = "Autres infos")
    private AddInfos autresInfos;

    private List<OperationStatutEnum> statuts;

    // Réserve mensuelle (ADR-014) : absent = opération normale. L'état d'une réserve est figé à PREVUE.
    @Schema(description = "Réserve mensuelle (enveloppe) : absent pour une opération normale. Le restant et l'alerte sont calculés par l'API")
    private Reserve reserve;


    /**
     * Constructeur
     *
     * @param ssCategorie Catégorie
     * @param libelle     libellé
     * @param typeDepense type d'opération
     * @param absValeur   valeur montant en valeur absolue
     * @param etat        état
     * @param clock       horloge applicative (ADR-004) utilisée pour dater la création
     */
    public LigneOperation(SsCategorieOperations ssCategorie, String libelle, OperationTypeEnum typeDepense, Double absValeur, OperationEtatEnum etat) {
        Categorie c = null;
        SsCategorie ssc = null;
        if (ssCategorie != null && ssCategorie.getCategorieParente() != null) {
            c = new Categorie();
            c.setId(ssCategorie.getCategorieParente().getId());
            c.setLibelle(ssCategorie.getCategorieParente().getLibelle());
            setCategorie(c);
        }
        if (ssCategorie != null) {
            ssc = new SsCategorie();
            ssc.setId(ssCategorie.getId());
            ssc.setLibelle(ssCategorie.getLibelle());
            ssc.setType(ssCategorie.getType());
            setSsCategorie(ssc);
        }
        buildLigneOperation(c, ssc, libelle, typeDepense, absValeur, etat, null);
    }


    /**
     * Constructeur
     *
     * @param categorie   Catégorie
     * @param ssCategorie Sous Catégorie
     * @param libelle     libellé
     * @param typeDepense type d'opération
     * @param absValeur   valeur montant en valeur absolue
     * @param etat        état
     * @param clock       horloge applicative (ADR-004) utilisée pour dater la création
     */
    public LigneOperation(Categorie categorie, SsCategorie ssCategorie, String libelle, OperationTypeEnum typeDepense, Double absValeur, OperationEtatEnum etat, Mensualite mensualite) {
        buildLigneOperation(categorie, ssCategorie, libelle, typeDepense, absValeur, etat, mensualite);
    }

    /**
     * Constructeur
     *
     * @param categorie   Catégorie
     * @param ssCategorie Sous Catégorie
     * @param libelle     libellé
     * @param typeDepense type d'opération
     * @param absValeur   valeur montant en valeur absolue
     * @param etat        état
     * @param clock       horloge applicative (ADR-004) utilisée pour dater la création
     */
    private void buildLigneOperation(Categorie categorie, SsCategorie ssCategorie, String libelle, OperationTypeEnum typeDepense, Double absValeur, OperationEtatEnum etat, Mensualite mensualite) {
        this.id = UUID.randomUUID().toString();
        this.libelle = libelle;
        this.typeOperation = typeDepense;

        putValeurFromSaisie(absValeur);
        this.etat = etat;

        setCategorie(categorie);
        setSsCategorie(ssCategorie);

        this.mensualite = mensualite;

        AddInfos addInfos = new AddInfos();
        Clock clock = Clock.systemUTC();
        addInfos.setDateMaj(LocalDateTime.now(clock));
        addInfos.setDateOperation(LocalDate.now(clock));
        addInfos.setDateCreate(LocalDateTime.now(clock));
        // Autres infos
        this.autresInfos = addInfos;
    }

    /**
     * @param valeurD : Valeur depuis la saisie (en décimal)
     */
    @JsonIgnore
    @BsonIgnore
    // Pour ne pas avoir de pb avec Panache, les méthodes "techniques" n'utilisent pas les mots clés "get" et "set"
    public void putValeurFromSaisie(Double valeurD) {
        if (valeurD != null) {
            this.valeur = Math.abs(valeurD) * (OperationTypeEnum.DEPENSE.equals(this.getTypeOperation()) ? -1 : 1);
        }
    }


    /**
     * @return dateOpération
     */
    @JsonIgnore
    @BsonIgnore
    // Pour ne pas avoir de pb avec Panache, les méthodes "techniques" n'utilisent pas les mots clés "get" et "set"
    public LocalDate retrieveDateOperation() {
        return getAutresInfos() != null ? getAutresInfos().getDateOperation() : null;
    }

    /* (non-Javadoc)
     * @see java.lang.Object#toString()
     */
    @Override
    public String toString() {
        return String.format("LigneOperations [id=%s, categorie=%s, sous-categorie=%s, libelle=%s, typeDepense=%s, etat=%s, valeur=%s, %s]"
                , id, categorie, ssCategorie, libelle, typeOperation, etat, valeur, mensualite != null ? mensualite.toString() : "mensualite=false");
    }

    @Override
    public int compareTo(@NonNull LigneOperation o) {
        LocalDateTime dateC = this.getAutresInfos() != null && this.getAutresInfos().getDateCreate() != null ?
                this.getAutresInfos().getDateCreate() : LocalDateTime.MIN;
        LocalDateTime dateCo = o.getAutresInfos() != null && o.getAutresInfos().getDateCreate() != null ?
                o.getAutresInfos().getDateCreate() : LocalDateTime.MIN;
        return dateC.compareTo(dateCo);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        LigneOperation that = (LigneOperation) o;
        return id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @Schema(description = "Catégorie", name = "LigneOperationCategorie")
    public static class Categorie implements Serializable {

        @Serial
        private static final long serialVersionUID = -3703948740885489277L;

        @Schema(description = "Id de la catégorie")
        private String id;
        // Libelle
        @Schema(description = "Libellé")
        private String libelle;

        @Override
        public String toString() {
            return libelle;
        }
    }



    @Getter
    @Setter
    @NoArgsConstructor
    @Schema(description = "Sous Catégorie", name = "LigneOperationSsCategorie")
    public static class SsCategorie extends Categorie {

        @Schema(description = "Type de catégorie")
        private CategorieOperationTypeEnum type;
    }


    @Getter
    @Setter
    @NoArgsConstructor
    @Schema(description = "Données additionnelles", name = "LigneOperationInfos")
    public static class AddInfos implements Serializable {
        @Serial
        private static final long serialVersionUID = -3109473021774203805L;
        // Date Creation
        @JsonDeserialize(using = LocalDateTimeDeserializer.class)
        @JsonSerialize(using = LocalDateTimeSerializer.class)
        @Schema(description = "Date de création")
        private LocalDateTime dateCreate;
        // Date validation de l'operation
        @JsonDeserialize(using = LocalDateDeserializer.class)
        @JsonSerialize(using = LocalDateSerializer.class)
        @Schema(description = "Date de validation")
        private LocalDate dateOperation;
        // Date mise à jour
        @JsonDeserialize(using = LocalDateTimeDeserializer.class)
        @JsonSerialize(using = LocalDateTimeSerializer.class)
        @Schema(description = "Date de mise à jour")
        private LocalDateTime dateMaj;
        // Auteur MAJ
        @Schema(description = "Auteur")
        private String auteur;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @Schema(description = "Mensualite", name = "LigneOperationMensualite")
    public static class Mensualite implements Serializable {

        @Serial
        private static final long serialVersionUID = -3703948740885489277L;

        @Schema(description = "Mensualité pour les opérations périodiques. de 1 (mensuelle) à 12 (annuelle)")
        private OperationPeriodiciteEnum periode = OperationPeriodiciteEnum.PONCTUELLE;

        @Schema(description = "Rang de la période")
        private int rangPeriode = -1;
        @Schema(description = "nb mois avant la prochaine échéance")
        private int prochaineEcheance = -1;
        @Schema(description = "Date de fin de la périodicité")
        @JsonDeserialize(using = LocalDateDeserializer.class)
        @JsonSerialize(using = LocalDateSerializer.class)
        private LocalDate dateFin;

        public void setPeriode(OperationPeriodiciteEnum periode) {
            this.periode = periode;
            setRangPeriode(this.periode != null ? this.periode.ordinal() : -1);
        }

        @Override
        public String toString() {
            return "Mensualite = { période = " + rangPeriode + "/" + periode + " , prochaine échéance dans " + prochaineEcheance + " mois, fin des échéances = " + dateFin + "}";
        }
    }

    /**
     * Réserve mensuelle (ADR-014) : le montant prévu est la valeur de la ligne ; ces champs sont calculés à chaque recalcul des soldes.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @Schema(description = "Réserve mensuelle", name = "LigneOperationReserve")
    public static class Reserve implements Serializable {

        @Serial
        private static final long serialVersionUID = 4120552719306510233L;

        @Schema(description = "Montant restant de la réserve (calculé par l'API, jamais négatif)")
        private Double restant;

        @Schema(description = "Niveau d'alerte (calculé par l'API)")
        private ReserveAlerteEnum alerte = ReserveAlerteEnum.AUCUNE;
    }
}
