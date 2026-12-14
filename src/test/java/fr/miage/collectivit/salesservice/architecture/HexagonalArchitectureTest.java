package fr.miage.collectivit.salesservice.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Hexagonal Architecture Boundary Tests (SLE-322)")
class HexagonalArchitectureTest {

  private static final List<String> FORBIDDEN_DOMAIN_IMPORTS =
      List.of(
          "import org.springframework.",
          "import jakarta.persistence.",
          "import com.fasterxml.jackson.",
          "import fr.miage.collectivit.salesservice.infrastructure.",
          "import fr.miage.collectivit.salesservice.application.");

  private static final List<String> FORBIDDEN_APPLICATION_IMPORTS =
      List.of(
          "import org.springframework.",
          "import jakarta.persistence.",
          "import com.fasterxml.jackson.",
          "import fr.miage.collectivit.salesservice.infrastructure.",
          "import fr.miage.collectivit.salesservice.repository.",
          "import fr.miage.collectivit.salesservice.model.");

  private static final List<String> FORBIDDEN_WEB_ADAPTER_IMPORTS =
      List.of(
          "import fr.miage.collectivit.salesservice.application.service.",
          "import fr.miage.collectivit.salesservice.domain.port.out.",
          "import fr.miage.collectivit.salesservice.infrastructure.adapter.out.",
          "import fr.miage.collectivit.salesservice.infrastructure.client.",
          "import fr.miage.collectivit.salesservice.repository.");

  private static final List<String> FORBIDDEN_SCHEDULER_IMPORTS =
      List.of(
          "import fr.miage.collectivit.salesservice.application.service.",
          "import fr.miage.collectivit.salesservice.domain.port.out.",
          "import fr.miage.collectivit.salesservice.infrastructure.adapter.out.",
          "import fr.miage.collectivit.salesservice.infrastructure.client.");

  private static final List<String> FORBIDDEN_EVENT_LISTENER_IMPORTS =
      List.of(
          "import fr.miage.collectivit.salesservice.application.service.",
          "import fr.miage.collectivit.salesservice.domain.port.out.",
          "import fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.");

  private static final List<String> FORBIDDEN_OUTBOUND_ADAPTER_IMPORTS =
      List.of(
          "import fr.miage.collectivit.salesservice.application.service.",
          "import fr.miage.collectivit.salesservice.infrastructure.adapter.in.scheduler.");

  @Test
  @DisplayName("Domain layer must remain pure Java without Spring, JPA, or infrastructure")
  void domainLayerShouldNotDependOnFrameworksOrInfrastructure() throws IOException {
    assertNoForbiddenImports(
        Paths.get("src/main/java/fr/miage/collectivit/salesservice/domain"),
        FORBIDDEN_DOMAIN_IMPORTS);
  }

  @Test
  @DisplayName("Application layer must not depend on infrastructure, JPA, or legacy adapters")
  void applicationLayerShouldNotDependOnInfrastructureOrLegacyPackages() throws IOException {
    assertNoForbiddenImports(
        Paths.get("src/main/java/fr/miage/collectivit/salesservice/application"),
        FORBIDDEN_APPLICATION_IMPORTS);
  }

  @Test
  @DisplayName(
      "Web inbound adapters must not depend on application services, outbound ports, outbound adapters, or HTTP clients")
  void webAdaptersShouldOnlyDependOnInboundPorts() throws IOException {
    assertNoForbiddenImports(
        Paths.get("src/main/java/fr/miage/collectivit/salesservice/infrastructure/adapter/in/web"),
        FORBIDDEN_WEB_ADAPTER_IMPORTS);
  }

  @Test
  @DisplayName("Scheduler inbound adapters must only depend on inbound ports")
  void schedulerAdaptersShouldOnlyDependOnInboundPorts() throws IOException {
    assertNoForbiddenImports(
        Paths.get(
            "src/main/java/fr/miage/collectivit/salesservice/infrastructure/adapter/in/scheduler"),
        FORBIDDEN_SCHEDULER_IMPORTS);
  }

  @Test
  @DisplayName(
      "Event inbound adapters must not depend on application services, outbound ports, or persistence")
  void eventAdaptersShouldNotDependOnServicesOrPersistence() throws IOException {
    assertNoForbiddenImports(
        Paths.get(
            "src/main/java/fr/miage/collectivit/salesservice/infrastructure/adapter/in/event"),
        FORBIDDEN_EVENT_LISTENER_IMPORTS);
  }

  @Test
  @DisplayName("Outbound adapters must not depend on application services or schedulers")
  void outboundAdaptersShouldNotDependOnApplicationServicesOrSchedulers() throws IOException {
    assertNoForbiddenImports(
        Paths.get("src/main/java/fr/miage/collectivit/salesservice/infrastructure/adapter/out"),
        FORBIDDEN_OUTBOUND_ADAPTER_IMPORTS);
  }

  private void assertNoForbiddenImports(Path root, List<String> forbiddenImports)
      throws IOException {
    assertThat(root).exists().isDirectory();

    try (Stream<Path> paths = Files.walk(root)) {
      List<Path> javaFiles = paths.filter(p -> p.toString().endsWith(".java")).toList();
      assertThat(javaFiles).isNotEmpty();

      for (Path file : javaFiles) {
        String content = Files.readString(file);
        for (String forbidden : forbiddenImports) {
          assertThat(content)
              .as("File %s must not contain %s", file, forbidden)
              .doesNotContain(forbidden);
        }
      }
    }
  }
}
