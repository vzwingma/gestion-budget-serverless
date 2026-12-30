package io.github.vzwingma.finances.budget.serverless.services.operations.business;

import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LibelleCategorieOperation;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IOperationsRepository;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.ports.IParametragesDistantPort;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.LibellesReference;
import io.github.vzwingma.finances.budget.serverless.services.operations.test.data.LibellesReference.OperationBrute;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation.LibelleBrutOperations;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Parité (C3) des libellés d'opérations : ancien algorithme (un document par opération, comptage en Java) contre le
 * nouvel algorithme (regroupement {@code $group} côté MongoDB, somme des compteurs en Java).
 * <p>
 * L'ancien algorithme est copié à l'identique de la version antérieure à {@code c86abc6} ; le regroupement MongoDB est
 * simulé par un regroupement Java sur la valeur brute (libellé, catégorie, sous-catégorie). Le jeu de données ne
 * comporte volontairement <em>aucune égalité de compteur</em> entre deux (catégorie, sous-catégorie) d'un même libellé
 * (cas non déterministe par construction, avant comme après). Le regroupement réel de MongoDB est vérifié par
 * {@code OperationDatabaseAdaptorMongoTest} (Dev Services, CI).
 *
 * @author QALvin
 */
class OperationsServiceLibellesTest {

    private OperationsService operationsService;
    private IOperationsRepository repository;
    
    @BeforeEach
    void setup() {
        repository = mock(IOperationsRepository.class);
        IParametragesDistantPort parametrages = mock(IParametragesDistantPort.class);
        operationsService = new OperationsService();
        operationsService.setClock(Clock.fixed(Instant.parse("2026-12-30T10:00:00Z"), ZoneOffset.UTC));
        operationsService.setDataOperationsProvider(repository);
        operationsService.setParametragesService(parametrages);
        when(parametrages.getCategories()).thenReturn(Uni.createFrom().item(LibellesReference.categories()));
    }

    /** Simule le {@code $group} MongoDB : {@code {_id: {libelle, categorieId, ssCategorieId}, n}} (un champ absent est omis de {@code _id}) */
    private static List<LibelleBrutOperations> regroupementMongo(List<OperationBrute> operations) {
        Map<OperationBrute, Integer> groupes = new LinkedHashMap<>();
        operations.forEach(op -> groupes.merge(op, 1, Integer::sum));
        return groupes.entrySet().stream()
                .map(entree -> new LibelleBrutOperations(entree.getKey().libelle(), entree.getKey().categorieId(), entree.getKey().ssCategorieId(), entree.getValue(), 0, null))
                .toList();
    }

    private List<LibelleCategorieOperation> nouvelAlgorithme(List<LibelleBrutOperations> groupes) {
        when(repository.getLibellesOperations("C1", YearMonth.of(2026, 1))).thenReturn(Multi.createFrom().iterable(groupes));
        return operationsService.getLibellesOperations("C1").collect().asList().await().indefinitely();
    }

    @Test
    void testParite_ancienEtNouvelAlgorithme_memeResultat() {
        List<OperationBrute> operations = LibellesReference.jeuDeDonnees();

        List<LibelleCategorieOperation> ancien = LibellesReference.ancienAlgorithme(operations, LibellesReference.categories());
        List<LibelleCategorieOperation> nouveau = nouvelAlgorithme(regroupementMongo(operations));

        assertFalse(ancien.isEmpty(), "Le jeu de données doit produire des libellés");
        assertEquals(LibellesReference.resume(ancien), LibellesReference.resume(nouveau), "Parité C3 : mêmes libellés, catégories et compteurs");
    }

    @Test
    void testParite_valeursAttendues_sommeDesCompteursApresNormalisation() {
        List<LibelleCategorieOperation> nouveau = nouvelAlgorithme(regroupementMongo(LibellesReference.jeuDeDonnees()));

        // Courses : 3 ("[Intercompte]" retiré) + 2 ("- mars" retiré) = 5 sur s1, devant 2 sur s2
        // Abonnement : c2/s3 = 3 + 2 ("[Auto]" retiré) = 5, devant c1/s2 = 2
        // Cinéma : 2 + 1 = 3 ; Essence : 4 (s3 actif, les 6 de s4 inactif sont ignorés)
        // Boulangerie (1 occurrence) et Pharmacie (sans sous-catégorie) absents
        assertEquals(List.of("Abonnement|c2|s3|5", "Cinéma|c2|s3|3", "Courses|c1|s1|5", "Essence|c2|s3|4"), LibellesReference.resume(nouveau));
    }

    @Test
    void testParite_aucunDocument_resultatVide() {
        assertTrue(LibellesReference.ancienAlgorithme(List.of(), LibellesReference.categories()).isEmpty());
        assertTrue(nouvelAlgorithme(List.of()).isEmpty());
    }

    @Test
    void testNouvelAlgorithme_documentSansCompteur_comptePourZero_etFiltre() {
        // Groupe sans « n » (contrat dégradé, converti en 0 par l'adaptateur) : compteur 0, donc filtré (> 1 requis)
        LibelleBrutOperations sansCompteur = new LibelleBrutOperations("Test", "c1", "s1", 0, 0, null);
        assertTrue(nouvelAlgorithme(List.of(sansCompteur)).isEmpty());
    }

    @Test
    void testNouvelAlgorithme_documentSansId_ignore() {
        // Ni libellé ni catégorie : filtré sans NPE
        LibelleBrutOperations sansId = new LibelleBrutOperations(null, null, null, 5, 0, null);
        assertTrue(nouvelAlgorithme(List.of(sansId)).isEmpty());
    }

    @Test
    void testNouvelAlgorithme_tiretInterneConserve_commentaireRetire() {
        List<LibelleBrutOperations> groupes = List.of(
                new LibelleBrutOperations("Coca-Cola", "c1", "s1", 2, 0, null),
                new LibelleBrutOperations("Coca-Cola - promo", "c1", "s1", 1, 0, null),
                new LibelleBrutOperations("[Auto] Coca-Cola -", "c1", "s1", 1, 0, null));
        assertEquals(List.of("Coca-Cola|c1|s1|4"), LibellesReference.resume(nouvelAlgorithme(groupes)));
    }

    // Horloge fixée au 30/12/2026 : catégorie sur 2026_01 à 2026_12, libellés utiles depuis 2025_01

    @Test
    void testCategorie_laPlusFrequenteDes12DerniersMoisGagne() {
        // Ancienne catégorie : 89 usages, aucun récent ; nouvelle : 28 dont 12 récents
        List<LibelleBrutOperations> groupes = List.of(
                new LibelleBrutOperations("Coiffeur", "c1", "s1", 89, 0, "C1_2025_05"),
                new LibelleBrutOperations("Coiffeur", "c1", "s2", 28, 12, "C1_2026_12"));
        assertEquals(List.of("Coiffeur|c1|s2|28"), LibellesReference.resume(nouvelAlgorithme(groupes)));
    }

    @Test
    void testCategorie_unSeulUsageRecentSuffit_leLibelleResteSuggere() {
        List<LibelleBrutOperations> groupes = List.of(
                new LibelleBrutOperations("Brunch", "c1", "s1", 11, 0, "C1_2025_01"),
                new LibelleBrutOperations("Brunch", "c2", "s3", 1, 1, "C1_2026_11"));
        assertEquals(List.of("Brunch|c2|s3|1"), LibellesReference.resume(nouvelAlgorithme(groupes)));
    }

    @Test
    void testCategorie_sansUsageRecent_laPlusFrequenteDeLHistoriqueGagne() {
        List<LibelleBrutOperations> groupes = List.of(
                new LibelleBrutOperations("Assurance", "c1", "s2", 2, 0, "C1_2025_12"),
                new LibelleBrutOperations("Assurance", "c1", "s1", 5, 0, "C1_2025_06"));
        assertEquals(List.of("Assurance|c1|s1|5"), LibellesReference.resume(nouvelAlgorithme(groupes)));
    }

    @Test
    void testCategorie_egalite_laPlusRecenteGagne() {
        LibelleBrutOperations ancienne = new LibelleBrutOperations("Assurance", "c1", "s1", 9, 3, "C1_2026_05");
        LibelleBrutOperations recente = new LibelleBrutOperations("Assurance", "c2", "s3", 3, 3, "C1_2026_08");
        // Quel que soit l'ordre des groupes renvoyés par MongoDB
        assertEquals(List.of("Assurance|c2|s3|3"), LibellesReference.resume(nouvelAlgorithme(List.of(ancienne, recente))));
        assertEquals(List.of("Assurance|c2|s3|3"), LibellesReference.resume(nouvelAlgorithme(List.of(recente, ancienne))));
    }

    @Test
    void testLibelleSansUsageDepuis24Mois_nEstPlusSuggere() {
        List<LibelleBrutOperations> groupes = List.of(
                new LibelleBrutOperations("Ancien", "c1", "s1", 50, 0, "C1_2024_12"),
                new LibelleBrutOperations("Limite", "c1", "s1", 2, 0, "C1_2025_01"));
        assertEquals(List.of("Limite|c1|s1|2"), LibellesReference.resume(nouvelAlgorithme(groupes)));
    }

    @Test
    void testVariantesDeCasse_unSeulLibelle_formeEtCategorieLesPlusFrequentes() {
        // s2 : 4 en cumul (3 + 1), devant s1 : 3 ; forme « Courses » : 6, devant « COURSES » : 1
        List<LibelleBrutOperations> groupes = List.of(
                new LibelleBrutOperations("Courses", "c1", "s1", 3, 3, "C1_2026_01"),
                new LibelleBrutOperations("Courses - mars", "c1", "s2", 3, 3, "C1_2026_03"),
                new LibelleBrutOperations("COURSES", "c1", "s2", 1, 1, "C1_2026_02"));
        assertEquals(List.of("Courses|c1|s2|4"), LibellesReference.resume(nouvelAlgorithme(groupes)));
    }

    @Test
    void testLibelleVideApresNormalisation_ignore() {
        assertTrue(nouvelAlgorithme(List.of(new LibelleBrutOperations("[Auto]", "c1", "s1", 3, 3, "C1_2026_01"))).isEmpty());
    }
}
