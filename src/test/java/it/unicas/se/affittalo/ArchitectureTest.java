package it.unicas.se.affittalo;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Checks the layers automatically (user story #84, criterion 7): it reads the
 * import lines of the source files and fails, naming file and line, when a
 * package uses one it must not.
 *
 * <ul>
 *   <li>{@code gui} talks to the services only: no Spring, no JPA, no
 *       repositories, and from {@code config} only {@code PersistenceBootstrap};</li>
 *   <li>{@code model} does not know services, repositories or the GUI;</li>
 *   <li>{@code repository} and {@code service} do not know the GUI;</li>
 *   <li>{@code error} depends on nothing.</li>
 * </ul>
 */
@DisplayName("The layers of the application")
class ArchitectureTest {

    private static final Path SOURCES = Path.of("src/main/java/it/unicas/se/affittalo");
    private static final String BASE = "it.unicas.se.affittalo.";

    @Test
    @DisplayName("the GUI uses neither Spring, JPA nor the repositories")
    void guiDoesNotKnowThePersistence() throws IOException {
        assertNoImport("gui", "org.springframework", "jakarta.persistence", "org.hibernate", BASE + "repository");
        List<String> violations = new ArrayList<>();
        for (String[] line : importsOf("gui")) {
            if (line[1].startsWith("import " + BASE + "config.")
                    && !line[1].equals("import " + BASE + "config.PersistenceBootstrap;")) {
                violations.add(line[0] + " -> " + line[1]);
            }
        }
        assertTrue(violations.isEmpty(), "The GUI uses the configuration:\n" + String.join("\n", violations));
    }

    @Test
    @DisplayName("the model knows neither services, repositories nor the GUI")
    void modelIsTheBottomLayer() throws IOException {
        assertNoImport("model", BASE + "service", BASE + "repository", BASE + "gui", BASE + "config",
                "org.springframework", "javafx.");
    }

    @Test
    @DisplayName("repositories and services do not know the GUI")
    void lowerLayersDoNotKnowTheGui() throws IOException {
        assertNoImport("repository", BASE + "service", BASE + "gui", "javafx.");
        assertNoImport("service", BASE + "gui", "javafx.");
    }

    @Test
    @DisplayName("the exceptions depend on no framework and no other package")
    void errorsArePlainJava() throws IOException {
        assertNoImport("error", "org.springframework", "jakarta.persistence", "javafx.",
                BASE + "model", BASE + "service", BASE + "repository", BASE + "gui", BASE + "config");
    }

    private static void assertNoImport(String pkg, String... forbidden) throws IOException {
        List<String> violations = new ArrayList<>();
        for (String[] line : importsOf(pkg)) {
            for (String prefix : forbidden) {
                if (line[1].startsWith("import " + prefix) || line[1].startsWith("import static " + prefix)) {
                    violations.add(line[0] + " -> " + line[1]);
                }
            }
        }
        assertTrue(violations.isEmpty(), "Forbidden imports in package " + pkg + ":\n" + String.join("\n", violations));
    }

    /** Every import line of a package, as {"File.java:line", "import ...;"}. */
    private static List<String[]> importsOf(String pkg) throws IOException {
        Path folder = SOURCES.resolve(pkg);
        List<String[]> lines = new ArrayList<>();
        if (!Files.isDirectory(folder)) {
            return lines; // package not created yet
        }
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.toList()) {
                if (!file.toString().endsWith(".java")) {
                    continue;
                }
                List<String> text = Files.readAllLines(file);
                for (int i = 0; i < text.size(); i++) {
                    String line = text.get(i).trim();
                    if (line.startsWith("import ")) {
                        lines.add(new String[] {file.getFileName() + ":" + (i + 1), line});
                    }
                }
            }
        }
        return lines;
    }
}
