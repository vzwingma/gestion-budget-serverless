package io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.admin;

import lombok.Getter;
import lombok.Setter;
import org.eclipse.microprofile.openapi.annotations.media.Schema;


/**
 * Classe permettant de stocker un libellé avant et après modification
  * exemple :
 * [
 *     { "avant": "*** Alignement ***", "apres": "Alignement" },
 *     { "avant": "13 eme mois", "apres": "13ème mois" },
 * ]
 */
@Getter @Setter
public class LibelleAvantApres {
    @Schema(description = "Libellé avant consolidation", requiredMode = Schema.RequiredMode.REQUIRED)
    private String avant;
    @Schema(description = "Libellé après consolidation", requiredMode = Schema.RequiredMode.REQUIRED)
    private String apres;

}
