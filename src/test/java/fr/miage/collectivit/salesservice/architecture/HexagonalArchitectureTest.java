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

  @Test
  @DisplayName("Domain layer must remain pure Java without Spring, JPA, or infrastructure")
  void domainLayerShouldNotDependOnFrameworksOrInfrastructure() throws IOException {
    Path domainRoot = Paths.get("src/main/java/fr/miage/collectivit/salesservice/domain");
    assertThat(domainRoot).exists().isDirectory();

    try (Stream<Path> paths = Files.walk(domainRoot)) {
      List<Path> javaFiles = paths.filter(p -> p.toString().endsWith(".java")).toList();
      assertThat(javaFiles).isNotEmpty();

      for (Path file : javaFiles) {
        String content = Files.readString(file);
        for (String forbidden : FORBIDDEN_DOMAIN_IMPORTS) {
          assertThat(content)
              .as("File %s must not contain %s", file, forbidden)
              .doesNotContain(forbidden);
        }
      }
    }
  }
}
