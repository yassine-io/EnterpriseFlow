package com.enterpriseflow;

import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:enterprise_flow;MODE=PostgreSQL",
        "spring.datasource.username=${random.uuid}",
        "spring.datasource.password=${random.uuid}"
})
class EnterpriseFlowApplicationTests {

    @Test
    void contextLoads(@Autowired EntityManagerFactory entityManagerFactory, @Autowired Flyway flyway) {
        assertThat(entityManagerFactory.isOpen()).isTrue();
        assertThat(flyway.info().pending()).isEmpty();
    }

    @Test
    void healthReportsUpWithoutDetails(@LocalServerPort int port) {
        var response = RestClient.create()
                .get()
                .uri("http://localhost:{port}/actuator/health", port)
                .retrieve()
                .toEntity(JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var health = response.getBody();
        assertThat(health).isNotNull();
        assertThat(health.path("status").asString()).isEqualTo("UP");
        assertThat(health.has("details")).isFalse();
        assertThat(health.has("components")).isFalse();
    }
}
