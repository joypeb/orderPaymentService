package com.joypeb.backend.schema;

import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentEventContractTest {
    // SPEC-001-AC12, SPEC-001-AC19
    @Test
    void eventIdMustBeUuid() throws IOException {
        var contracts = Path.of("../contracts");
        var schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(Files.readString(contracts.resolve("schema/payment-succeeded.v1.json")));
        var event = new JsonMapper().readTree(contracts.resolve("mocks/payment-succeeded.v1.json").toFile()).asObject();
        assertThat(schema.validate(event, ctx -> ctx.executionConfig(c -> c.formatAssertionsEnabled(true)))).isEmpty();
        event.put("eventId", "invalid");
        assertThat(schema.validate(event, ctx -> ctx.executionConfig(c -> c.formatAssertionsEnabled(true))))
                .singleElement().satisfies(error -> {
                    assertThat(error.getKeyword()).isEqualTo("format");
                    assertThat(error.getInstanceLocation().toString()).endsWith("eventId");
                });
    }
}
