package io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation;

import io.github.vzwingma.finances.budget.services.communs.config.ApiEnumJsonCustomizer;
import io.github.vzwingma.finances.budget.services.communs.data.model.CategorieOperationTypeEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Mapper réel uniquement : aucun démarrage Quarkus, CDI ou Mongo. */
class LigneOperationEnumJsonTest {

    private static final String PAYLOAD = """
            {
              "id": "operation-regression",
              "libelle": "Achat",
              "valeur": -42.5,
              "etat": "REALISEE",
              "typeOperation": "-",
              "mensualite": {"periode": "PONCTUELLE"},
              "ssCategorie": {"id": "courses", "libelle": "Courses", "type": "ESSENTIEL"},
              "autresInfos": {
                "dateMaj": "2026-11-29T17:24:39.513Z",
                "dateOperation": "2026-11-29T17:24:39.513Z"
              },
              "statuts": []
            }
            """;

    // Reproduit les options historiques du mapper HTTP avant application du vrai customizer.
    private static JsonMapper.Builder legacyBuilder() {
        return JsonMapper.builder()
                .enable(EnumFeature.READ_ENUMS_USING_TO_STRING)
                .enable(EnumFeature.WRITE_ENUMS_USING_TO_STRING);
    }

    private static JsonMapper apiMapper() {
        JsonMapper.Builder builder = legacyBuilder();
        new ApiEnumJsonCustomizer().customize(builder);
        return builder.build();
    }

    @Test
    void payloadReel_accepteRealiseeSigneEtDatesIso_etReemetLesNoms() {
        JsonMapper mapper = apiMapper();

        LigneOperation operation = mapper.readValue(PAYLOAD, LigneOperation.class);

        assertAll(
                () -> assertEquals(OperationTypeEnum.DEPENSE, operation.getTypeOperation()),
                () -> assertEquals(OperationEtatEnum.REALISEE, operation.getEtat()),
                () -> assertEquals(OperationPeriodiciteEnum.PONCTUELLE, operation.getMensualite().getPeriode()),
                () -> assertEquals(CategorieOperationTypeEnum.ESSENTIEL, operation.getSsCategorie().getType()),
                () -> assertEquals(LocalDate.of(2026, 11, 29), operation.retrieveDateOperation()),
                () -> assertEquals(LocalDateTime.of(2026, 11, 29, 17, 24, 39, 513_000_000),
                        operation.getAutresInfos().getDateMaj()),
                () -> assertEquals(List.of(), operation.getStatuts())
        );

        JsonNode json = mapper.readTree(mapper.writeValueAsString(operation));
        assertAll(
                () -> assertEquals("DEPENSE", json.get("typeOperation").asString()),
                () -> assertEquals("REALISEE", json.get("etat").asString()),
                () -> assertEquals("PONCTUELLE", json.get("mensualite").get("periode").asString()),
                () -> assertEquals("ESSENTIEL", json.get("ssCategorie").get("type").asString()),
                () -> assertEquals("2026-11-29", json.get("autresInfos").get("dateOperation").asString()),
                () -> assertEquals(0, json.get("statuts").size())
        );
    }

    @Test
    void sansCustomizer_leMemePayloadEchoueSurRealisee() {
        JsonMapper mapper = legacyBuilder().build();

        InvalidFormatException erreur = assertThrows(InvalidFormatException.class,
                () -> mapper.readValue(PAYLOAD, LigneOperation.class),
                "Le témoin sans customizer doit reproduire la régression HTTP");

        assertEquals(OperationEtatEnum.class, erreur.getTargetType());
        assertEquals("REALISEE", erreur.getValue());
    }

    @Test
    void statutsNonVides_sontLusEtEcritsSousLeursNomsSymboliques() {
        JsonMapper mapper = apiMapper();
        String payload = PAYLOAD.replace("\"statuts\": []",
                "\"statuts\": [\"EN_RETARD\", \"DERNIERE_ECHEANCE\"]");

        LigneOperation operation = mapper.readValue(payload, LigneOperation.class);

        assertEquals(List.of(OperationStatutEnum.EN_RETARD, OperationStatutEnum.DERNIERE_ECHEANCE),
                operation.getStatuts());
        JsonNode statuts = mapper.readTree(mapper.writeValueAsString(operation)).get("statuts");
        assertEquals("EN_RETARD", statuts.get(0).asString());
        assertEquals("DERNIERE_ECHEANCE", statuts.get(1).asString());
    }

    @ParameterizedTest(name = "{0} est accepté puis sérialisé en {1}")
    @CsvSource({"CREDIT,CREDIT", "DEPENSE,DEPENSE", "+,CREDIT", "-,DEPENSE"})
    void typeNomOuSigne_estNormaliseParLeMapper(String entree, String nomAttendu) {
        JsonMapper mapper = apiMapper();
        LigneOperation operation = mapper.readValue(
                PAYLOAD.replace("\"typeOperation\": \"-\"", "\"typeOperation\": \"" + entree + "\""),
                LigneOperation.class);

        assertEquals(OperationTypeEnum.valueOf(nomAttendu), operation.getTypeOperation());
        assertEquals(nomAttendu,
                mapper.readTree(mapper.writeValueAsString(operation)).get("typeOperation").asString());
    }

    @ParameterizedTest(name = "rejette une valeur inconnue : {0}")
    @CsvSource({"typeOperation", "etat", "periode", "type", "statuts"})
    void enumInconnue_estRejeteeSansRepli(String champ) {
        JsonMapper mapper = apiMapper();
        String payload = "statuts".equals(champ)
                ? PAYLOAD.replace("\"statuts\": []", "\"statuts\": [\"INCONNU\"]")
                : PAYLOAD.replaceFirst(
                        "\"" + champ + "\": \"[^\"]*\"", "\"" + champ + "\": \"INCONNU\"");

        assertThrows(tools.jackson.core.JacksonException.class,
                () -> mapper.readValue(payload, LigneOperation.class),
                "Aucune valeur inconnue de " + champ + " ne doit devenir une enum par défaut");
    }
}
