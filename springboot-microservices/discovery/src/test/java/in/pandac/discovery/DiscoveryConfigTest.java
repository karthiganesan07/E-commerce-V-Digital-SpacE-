package in.pandac.discovery;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class DiscoveryConfigTest {

    @Test
    void discoveryApplicationYamlConfiguresStandaloneEurekaServer() throws Exception {
        Path appYaml = Path.of("src/main/resources/application.yml");
        assertThat(Files.exists(appYaml)).isTrue();

        String content = Files.readString(appYaml);
        assertThat(content)
                .contains("name: discovery-service")
                .contains("port: 8761")
                .contains("registerWithEureka: false")
                .contains("fetchRegistry: false")
                .contains("include: health,info")
                .contains("show-details: never")
                .doesNotContain("metrics,prometheus");
    }
}
