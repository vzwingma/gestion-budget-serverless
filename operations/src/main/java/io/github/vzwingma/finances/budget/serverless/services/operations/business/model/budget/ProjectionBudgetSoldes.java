package io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget;

import io.quarkus.mongodb.panache.common.ProjectionFor;
import lombok.Getter;
import lombok.Setter;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.LocalDateTime;
import java.time.Month;
import java.util.HashMap;
import java.util.Map;

@ProjectionFor(BudgetMensuel.class)
@Getter
@Setter
public class ProjectionBudgetSoldes {

    /**
     * Mois du budget (au sens CALENDAR)
     */
    @Schema(description = "Mois du budget", required = true)
    private Month mois;
    /**
     * année du budget
     */
    @Schema(description = "Année du budget", required = true)
    private int annee;
    /**
     * Budget actif
     */
    @Schema(description = "Budget actif (ouvert)", required = true)
    private boolean actif = false;

    /**
     * Date de mise à jour
     */
    @Schema(description = "Date de dernière mise à jour")
    private LocalDateTime dateMiseAJour;
    /**
     * Compte bancaire
     */
    @Schema(description = "Identifiant du compte bancaire", required = true)
    private String idCompteBancaire;
    /**
     * Résultats Totaux
     */
    @Schema(description = "Soldes du budget", required = true)
    private BudgetMensuel.Soldes soldes = new BudgetMensuel.Soldes();
    /**
     * Totaux par catégories
     */
    @Schema(description = "Totaux par catégorie (clé = id de catégorie)", required = true)
    private Map<String, TotauxCategorie> totauxParCategories = new HashMap<>();
}
