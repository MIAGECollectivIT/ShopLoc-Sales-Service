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
          "import jakarta.persistence.",
          "import com.fasterxml.jackson.",
          "import org.springframework.data.",
          "import fr.miage.collectivit.salesservice.infrastructure.",
          "import fr.miage.collectivit.salesservice.repository.",
          "import fr.miage.collectivit.salesservice.client.",
          "import fr.miage.collectivit.salesservice.model.",
          "import fr.miage.collectivit.salesservice.event.");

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
