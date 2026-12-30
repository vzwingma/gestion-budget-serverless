package io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation;

/**
 * Groupe de libellés bruts d'opérations d'un compte, tel que regroupé par la base (AP004 T4.2-P, port pur) :
 * valeur brute du libellé et de la (sous-)catégorie, avec le nombre d'opérations du groupe.
 * Un champ absent de l'opération est {@code null}.
 *
 * @param libelle       libellé brut de l'opération (avec tags et commentaire éventuels)
 * @param categorieId   identifiant de la catégorie
 * @param ssCategorieId identifiant de la sous-catégorie
 * @param n             nombre d'opérations du groupe
 * @param nRecents      nombre d'opérations du groupe dans la période récente demandée (0 à {@code n})
 * @param dernierBudget identifiant ({@code <compte>_<AAAA>_<MM>}) du budget le plus récent contenant une opération du groupe
 */
public record LibelleBrutOperations(String libelle, String categorieId, String ssCategorieId, int n, int nRecents, String dernierBudget) {
}
