package io.github.vzwingma.finances.budget.services.communs.config;

import io.quarkus.jackson.JsonMapperBuilderCustomizer;
import jakarta.enterprise.context.ApplicationScoped;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Les noms symboliques constituent le contrat JSON, indépendamment des libellés d'affichage.
 */
@ApplicationScoped
public class ApiEnumJsonCustomizer implements JsonMapperBuilderCustomizer {

    @Override
    public void customize(JsonMapper.Builder builder) {
        builder.disable(EnumFeature.READ_ENUMS_USING_TO_STRING);
        builder.disable(EnumFeature.WRITE_ENUMS_USING_TO_STRING);
    }
}
