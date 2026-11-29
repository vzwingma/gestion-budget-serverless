package io.github.vzwingma.finances.budget.serverless.services.operations.business.model.operation;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.EnumFeature;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
class ApiEnumJsonCustomizerQuarkusTest {

    @Inject
    ObjectMapper mapper;

    @Test
    void mapperCdiConserveLesNomsEtAccepteLesSignes() {
        assertFalse(mapper.isEnabled(EnumFeature.READ_ENUMS_USING_TO_STRING));
        assertFalse(mapper.isEnabled(EnumFeature.WRITE_ENUMS_USING_TO_STRING));
        assertEquals(OperationEtatEnum.REALISEE, mapper.readValue("\"REALISEE\"", OperationEtatEnum.class));
        assertEquals("\"REALISEE\"", mapper.writeValueAsString(OperationEtatEnum.REALISEE));
        assertEquals(OperationTypeEnum.DEPENSE, mapper.readValue("\"-\"", OperationTypeEnum.class));
        assertEquals("\"DEPENSE\"", mapper.writeValueAsString(OperationTypeEnum.DEPENSE));
        assertThrows(tools.jackson.core.JacksonException.class,
                () -> mapper.readValue("\"INCONNU\"", OperationEtatEnum.class));
    }
}
