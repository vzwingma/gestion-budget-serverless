package io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation;

import lombok.Getter;
import lombok.Setter;
import org.eclipse.microprofile.openapi.annotations.media.Schema;


/**
 * * Classe représentant un libellé d'opération et sa catégorie associée.
 *
 */
@Getter @Setter
public class LibelleCategorieOperation {
    @Schema(description = "Libellé de l'opération", requiredMode = Schema.RequiredMode.REQUIRED)
    private String libelle;
    @Schema(description = "Identifiant de catégorie")
    private String categorieId;
    @Schema(description = "Identifiant de sous-catégorie")
    private String ssCategorieId;
    @Schema(description = "Nombre d'occurrences", requiredMode = Schema.RequiredMode.REQUIRED)
    private int nbOccurrences;
}
