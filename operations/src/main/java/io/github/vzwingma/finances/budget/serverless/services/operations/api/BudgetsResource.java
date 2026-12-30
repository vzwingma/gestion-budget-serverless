package io.github.vzwingma.finances.budget.serverless.services.operations.api;

import io.github.vzwingma.finances.budget.serverless.services.operations.api.enums.OperationsAPIEnum;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.BudgetMensuel;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.budget.ProjectionBudgetSoldes;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LibelleCategorieOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LigneOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IBudgetAppProvider;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IControleProprietaireAppProvider;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IOperationsAppProvider;
import io.github.vzwingma.finances.budget.services.communs.api.AbstractAPIInterceptors;
import io.github.vzwingma.finances.budget.services.communs.data.trace.BusinessTraceContext;
import io.github.vzwingma.finances.budget.services.communs.data.trace.BusinessTraceContextKeyEnum;
import io.github.vzwingma.finances.budget.services.communs.utils.exceptions.BadParametersException;
import io.github.vzwingma.finances.budget.services.communs.utils.security.SecurityUtils;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponses;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.Month;
import java.util.function.Supplier;

/**
 * Controleur REST -
 * Adapteur du port {@link IOperationsAppProvider}
 *
 * @author vzwingma
 */
@Tag(name = "operations", description = "Operations en rapport avec les opérations")
@Path(OperationsAPIEnum.BUDGET_BASE)
public class BudgetsResource extends AbstractAPIInterceptors {

    private static final Logger LOG = LoggerFactory.getLogger(BudgetsResource.class);


    @Inject
    IBudgetAppProvider budgetService;

    @Inject
    IControleProprietaireAppProvider controleProprietaire;

    /**
     * Retour le budget d'un utilisateur
     *
     * @param idCompte id du compte
     * @param mois     mois du budget
     * @param annee    année du budget
     * @return budget
     */
    @Operation(description = "Recherche d'un budget mensuel pour un compte d'un utilisateur")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Opération réussie",
                    content = {@Content(mediaType = "application/json", schema = @Schema(implementation = BudgetMensuel.class))}),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables")
    })
    @GET
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Path(value = OperationsAPIEnum.BUDGET_QUERY)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<BudgetMensuel> getBudgetUtilisateur(
            @RestQuery("idCompte") String idCompte,
            @RestQuery("mois") Integer mois,
            @RestQuery("annee") Integer annee) {

        BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.COMPTE, idCompte).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());

        if (idCompte != null && mois != null && annee != null) {
            try {
                idCompte = idCompte.replaceAll(SecurityUtils.ESCAPE_INPUT_REGEX, "_");
                String idBudget = BudgetMensuel.getBudgetId(idCompte, Month.of(mois), annee);
                BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.BUDGET, idBudget);
                final String compte = idCompte;
                final Month moisBudget = Month.of(mois);
                // Non-propriétaire : seuls les virements reçus sont visibles (vérification d'un virement intercompte), sans écriture
                return controleProprietaire.estProprietaire(compte, super.getAuthenticatedUser())
                        .chain(proprietaire -> Boolean.TRUE.equals(proprietaire)
                                ? budgetService.getBudgetMensuel(compte, moisBudget, annee)
                                : budgetService.getVirementsRecus(compte, moisBudget, annee));
            } catch (NumberFormatException _) {
                return Uni.createFrom().failure(new BadParametersException("mois et année doivent être des paramètres entiers"));
            }
        }
        else {
            return Uni.createFrom().failure(new BadParametersException("IdCompte et Mois et année doivent être renseignés"));
        }
    }


    /**
     * Retourne le solde du budget d'un utilisateur
     *
     * @param idCompte id du compte
     * @param mois     mois du budget
     * @param annee    année du budget
     * @return budget
     */
    @Operation(description = "Recherche d'un solde d'un budget mensuel pour un compte d'un utilisateur")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Opération réussie",
                    content = {@Content(mediaType = "application/json", schema = @Schema(implementation = BudgetMensuel.class))}),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables")
    })
    @GET
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Path(value = OperationsAPIEnum.BUDGET_SOLDES)
    @Produces(MediaType.APPLICATION_JSON)
    public Multi<ProjectionBudgetSoldes> getBudgetSoldes(
            @RestQuery("idCompte") String idCompte,
            @RestQuery("mois") Integer mois,
            @RestQuery("annee") Integer annee) {

        if(idCompte == null) {
            return Multi.createFrom().failure(new BadParametersException("IdCompte doit être renseigné"));
        }

        idCompte = idCompte.replaceAll(SecurityUtils.ESCAPE_INPUT_REGEX, "_");
        BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.COMPTE, idCompte).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());

        if (mois != null && annee != null) {
            try {
                String idBudget = BudgetMensuel.getBudgetId(idCompte, Month.of(mois), annee);
                BusinessTraceContext.get().put(BusinessTraceContextKeyEnum.BUDGET, idBudget);
                return soldesSiProprietaire(idCompte, Month.of(mois), annee);
            } catch (NumberFormatException _) {
                return Multi.createFrom().failure(new BadParametersException("les paramètres mois et année doivent être des entiers"));
            }
        } else if (annee != null) {
            return soldesSiProprietaire(idCompte, null, annee);
        }
        else {
            return soldesSiProprietaire(idCompte, null, null);
        }
    }

    private Multi<ProjectionBudgetSoldes> soldesSiProprietaire(String idCompte, Month mois, Integer annee) {
        return controleProprietaire.verifierCompte(idCompte, super.getAuthenticatedUser())
                .onItem().transformToMulti(_ -> budgetService.getSoldesBudgetMensuel(idCompte, mois, annee));
    }

    /**
     * Exécute un cas d'usage sur un budget, seulement si l'utilisateur authentifié est propriétaire du compte (403 sinon)
     */
    private <T> Uni<T> siProprietaire(String idBudget, Supplier<Uni<? extends T>> casDUsage) {
        return controleProprietaire.verifierBudget(idBudget, super.getAuthenticatedUser()).chain(casDUsage);
    }


    /**
     * Retourne l'intervalles des budgets disponibles pour le compte
     *
     * @param idCompte id du compte
     * @return intervalle des budgets disponibles pour le compte
     */
    @Operation(description = "Recherche l'intervalle des budgets disponibles pour un compte d'un utilisateur")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Opération réussie",
                    content = {@Content(mediaType = "application/json", schema = @Schema(implementation = BudgetMensuel.class))}),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables")
    })
    @GET
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Path(value = OperationsAPIEnum.BUDGET_INTERVALLES)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<Instant[]> getiIntervalleBudgets(
            @RestQuery("idCompte") String idCompte) {

        if(idCompte == null) {
            return Uni.createFrom().failure(new BadParametersException("IdCompte doit être renseigné"));
        }

        idCompte = idCompte.replaceAll(SecurityUtils.ESCAPE_INPUT_REGEX, "_");
        BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.COMPTE, idCompte).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());
        final String compte = idCompte;
        return controleProprietaire.verifierCompte(compte, super.getAuthenticatedUser())
                .chain(() -> budgetService.getiIntervalleBudgets(compte));
    }

    /**
     * Mise à jour du budget
     *
     * @param idBudget id du budget
     * @return budget mis à jour
     */
    @Operation(description = "Chargement d'un budget")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Budget chargé",
                    content = {@Content(mediaType = "application/json", schema = @Schema(implementation = BudgetMensuel.class))}),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables")
    })
    @GET
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Path(value = OperationsAPIEnum.BUDGET_ID)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<BudgetMensuel> getBudgetsUtilisateur(@RestPath("idBudget") String idBudget) {

        BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.BUDGET, idBudget).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());

        if (idBudget != null) {
            return siProprietaire(idBudget, () -> budgetService.getBudgetMensuel(idBudget));
        } else {
            return Uni.createFrom().failure(new BadParametersException("L'id du budget doit être renseigné"));
        }
    }


    /**
     * Mise à jour du budget
     *
     * @param idBudget id du budget
     * @return budget mis à jour
     */
    @Operation(description = "Réinitialisation d'un budget")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Budget réinitialisé",
                    content = {@Content(mediaType = "application/json", schema = @Schema(implementation = BudgetMensuel.class))}),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables"),
            @APIResponse(responseCode = "405", description = "Compte clos. Impossible de réinitialiser le budget")
    })
    @DELETE
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Path(value = OperationsAPIEnum.BUDGET_ID)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<BudgetMensuel> reinitializeBudget(@RestPath("idBudget") String idBudget) {

        BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.BUDGET, idBudget).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());
        LOG.trace("Réinitialisation du budget");
        if (idBudget != null) {
            idBudget = idBudget.replaceAll(SecurityUtils.ESCAPE_INPUT_REGEX, "_");
            final String budget = idBudget;
            return siProprietaire(budget, () -> budgetService.reinitialiserBudgetMensuel(budget));
        } else {
            return Uni.createFrom().failure(new BadParametersException("L'id du budget doit être renseigné"));
        }
    }

    /**
     * Retourne le statut du budget
     *
     * @param idBudget id du compte
     * @return statut du budget
     */
    @Operation(description = "Retourne l'état d'un budget mensuel : {etat}; {etat} : indique si le budget est ouvert ou cloturé.")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Budget actif"),
            @APIResponse(responseCode = "423", description = "Budget inactif"),
            @APIResponse(responseCode = "400", description = "Paramètres incorrects"),
            @APIResponse(responseCode = "409", description = "Collision d'identifiant d'opération"),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables")
    })
    @GET
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Path(value = OperationsAPIEnum.BUDGET_ETAT)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<Boolean> isBudgetActif(
            @RestPath("idBudget") String idBudget,
            @RestQuery(value = "actif") Boolean actif) {

        if(idBudget == null){
            return Uni.createFrom().failure(new BadParametersException("Le paramètre {idBudget} est obligatoire"));
        }
        idBudget = idBudget.replaceAll(SecurityUtils.ESCAPE_INPUT_REGEX, "_");
        BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.BUDGET, idBudget).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());

        if (Boolean.TRUE.equals(actif)) {
            final String budget = idBudget;
            return siProprietaire(budget, () -> budgetService.isBudgetMensuelActif(budget));
        }
        return Uni.createFrom().failure(new BadParametersException("Les paramètres {idBudget}=" + idBudget + " et {actif}=" + actif + " ne sont pas valides"));
    }


    /**
     * Met à jour le statut du budget
     *
     * @param idBudget id du compte
     * @return statut du budget
     */
    @Operation(description = "Mise à jour de l'{état} d'un budget mensuel (ouvert/cloturé) ; {etat} : indique si le budget est ouvert ou cloturé.")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Opération réussie",
                    content = {@Content(mediaType = "application/json", schema = @Schema(implementation = BudgetMensuel.class))}),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables"),
            @APIResponse(responseCode = "500", description = "Opération en échec")
    })
    @POST
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Path(value = OperationsAPIEnum.BUDGET_ETAT)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<BudgetMensuel> setBudgetActif(
            @RestPath("idBudget") String idBudget,
            @RestQuery(value = "actif") Boolean actif) {
        idBudget = idBudget.replaceAll(SecurityUtils.ESCAPE_INPUT_REGEX, "_");
        BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.BUDGET, idBudget).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());
        final String budget = idBudget;
        return siProprietaire(budget, () -> budgetService.setBudgetActif(budget, actif));
    }


    /* ********************************************************
     *                      OPERATIONS
     *********************************************************/


    /**
     * Création d'une opération
     *
     * @param idBudget  id du budget
     * @param operation opération à mettre à jour
     * @return budget mis à jour
     */
    @Operation(description = "Création d'une opération")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Opération mise à jour",
                    content = {@Content(mediaType = "application/json", schema = @Schema(implementation = BudgetMensuel.class))}),
            @APIResponse(responseCode = "400", description = "Paramètres incorrects"),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables"),
            @APIResponse(responseCode = "423", description = "Compte clos")
    })
    @POST
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Path(value = OperationsAPIEnum.BUDGET_OPERATION)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<BudgetMensuel> createOperation(@RestPath("idBudget") String idBudget, LigneOperation operation) {

        BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.BUDGET, idBudget).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());
        LOG.trace("createOperation");
        if (operation != null && idBudget != null) {
            return siProprietaire(idBudget, () -> budgetService.createOperationInBudget(idBudget, operation, super.getAuthenticatedUser()));
        } else {
            return Uni.createFrom().failure(new BadParametersException("Les paramètres idBudget et operation sont obligatoires"));
        }
    }


    /**
     * Création d'une opération inter comptes
     *
     * @param idBudget id du budget
     * @param idCompte id du compte à mettre à jour
     * @return budget mis à jour
     */
    @Operation(description = "Création d'une opération Intercomptes")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Opération mise à jour",
                    content = {@Content(mediaType = "application/json", schema = @Schema(implementation = BudgetMensuel.class))}),
            @APIResponse(responseCode = "400", description = "Paramètres incorrects"),
            @APIResponse(responseCode = "409", description = "Collision d'identifiant d'opération"),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables"),
            @APIResponse(responseCode = "423", description = "Compte clos")
    })
    @POST
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Path(value = OperationsAPIEnum.BUDGET_OPERATION_INTERCOMPTE)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<BudgetMensuel> createOperationIntercomptes(
            @RestPath("idBudget") String idBudget,
            @RestPath("idCompte") String idCompte,
            LigneOperation operation) {

        BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.BUDGET, idBudget).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());
        if (operation != null && idBudget != null) {
            idBudget = idBudget.replaceAll(SecurityUtils.ESCAPE_INPUT_REGEX, "_");
            idCompte = idCompte.replaceAll(SecurityUtils.ESCAPE_INPUT_REGEX, "_");
            LOG.trace("Create Operation Virement interne [->{}]", idCompte);
            final String budget = idBudget;
            final String compteDestination = idCompte;
            return siProprietaire(budget, () -> budgetService.createNouvelleOperationVirementInterne(budget, operation, compteDestination, super.getAuthenticatedUser()));
        } else {
            return Uni.createFrom().failure(new BadParametersException("Les paramètres idBudget, idOperation et idCompte sont obligatoires"));
        }
    }


    /**
     * Mise à jour d'une opération
     *
     * @param idBudget  id du budget
     * @param operation opération à mettre à jour
     * @return budget mis à jour
     */
    @Operation(description = "Mise à jour d'une opération")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Opération mise à jour",
                    content = {@Content(mediaType = "application/json", schema = @Schema(implementation = BudgetMensuel.class))}),
            @APIResponse(responseCode = "400", description = "Paramètres incorrects"),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables"),
            @APIResponse(responseCode = "423", description = "Compte clos")
    })
    @POST
    @Path(value = OperationsAPIEnum.BUDGET_OPERATION_BY_ID)
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<BudgetMensuel> updateOperation(
            @RestPath("idBudget") String idBudget,
            @RestPath("idOperation") String idOperation,
            LigneOperation operation) {


        BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.BUDGET, idBudget).put(BusinessTraceContextKeyEnum.OPERATION, idOperation).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());
        LOG.trace("UpdateOperation");

        if (operation != null && idBudget != null) {
            operation.setId(idOperation);
            return siProprietaire(idBudget, () -> budgetService.addOrUpdateOperationInBudget(idBudget, operation, super.getAuthenticatedUser()));
        } else {
            return Uni.createFrom().failure(new BadParametersException("Les paramètres idBudget et idOperation sont obligatoires"));
        }
    }


    /**
     * Suppression d'une opération
     *
     * @param idBudget    id du budget
     * @param idOperation opération à mettre à jour
     * @return budget mis à jour
     */
    @Operation(description = "Suppression d'une opération")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Opération supprimée",
                    content = {@Content(mediaType = "application/json", schema = @Schema(implementation = BudgetMensuel.class))}),
            @APIResponse(responseCode = "204", description = "Opération supprimée"),
            @APIResponse(responseCode = "400", description = "Paramètres incorrects"),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables"),
            @APIResponse(responseCode = "405", description = "Compte clos")
    })
    @DELETE
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Path(value = OperationsAPIEnum.BUDGET_OPERATION_BY_ID)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<BudgetMensuel> deleteOperation(
            @RestPath("idBudget") String idBudget,
            @RestPath("idOperation") String idOperation) {
        BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.BUDGET, idBudget).put(BusinessTraceContextKeyEnum.OPERATION, idOperation).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());
        if (idOperation != null && idBudget != null) {
            LOG.trace("Delete Operation");
            return siProprietaire(idBudget, () -> budgetService.deleteOperationInBudget(idBudget, idOperation));
        } else {
            return Uni.createFrom().failure(new BadParametersException("Les paramètres idBudget et idOperation sont obligatoires"));
        }
    }


    /**
     * Liste des libellés des opérations
     *
     * @param idCompte id du compte
     * @return liste des libellés
     */
    @Operation(description = "Liste des libellés des opérations")
    @APIResponses(value = {
            @APIResponse(responseCode = "200", description = "Liste des opérations",
                    content = {@Content(mediaType = "application/json", schema = @Schema(implementation = BudgetMensuel.class))}),
            @APIResponse(responseCode = "400", description = "Paramètres incorrects"),
            @APIResponse(responseCode = "401", description = "Utilisateur non authentifié"),
            @APIResponse(responseCode = "403", description = "Opération non autorisée"),
            @APIResponse(responseCode = "404", description = "Données introuvables"),
            @APIResponse(responseCode = "423", description = "Compte clos")
    })
    @GET
    @Path(value = OperationsAPIEnum.OPERATIONS_LIBELLES)
    @RolesAllowed({OperationsAPIEnum.OPERATIONS_ROLE})
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Multi<LibelleCategorieOperation> libellesOperationsCompte(@RestPath("idCompte") String idCompte) {

        if (idCompte != null) {
            idCompte = idCompte.replaceAll(SecurityUtils.ESCAPE_INPUT_REGEX, "_");
            LOG.info("Libelles des opérations du Compte [{}]", idCompte);
            BusinessTraceContext.getclear().put(BusinessTraceContextKeyEnum.COMPTE, idCompte).put(BusinessTraceContextKeyEnum.USER, super.getAuthenticatedUser());
            final String compte = idCompte;
            final String utilisateur = super.getAuthenticatedUser();
            return controleProprietaire.verifierCompte(compte, utilisateur)
                    .onItem().transformToMulti(_ -> budgetService.getLibellesOperations(compte, utilisateur));
        } else {
            return Multi.createFrom().failure(new BadParametersException("Le paramètre idCompte est obligatoire"));
        }
    }

}
