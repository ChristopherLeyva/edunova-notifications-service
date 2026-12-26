package pe.edu.vallegrande.vgmsnotifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.NotificationsApplication;

class InstitutionalNamespaceTest {
    private static final String BASE = "pe.edu.vallegrande.vgmsnotifications";

    @Test
    void mavenCoordinatesAndApplicationRootMatchTheInstitutionalIdentity() throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        var document = factory.newDocumentBuilder().parse(Path.of("pom.xml").toFile());
        var xpath = XPathFactory.newInstance().newXPath();
        String root = "/*[local-name()='project']/*[local-name()='";
        assertThat(xpath.evaluate(root + "groupId']/text()", document)).isEqualTo("pe.edu.vallegrande");
        assertThat(xpath.evaluate(root + "artifactId']/text()", document)).isEqualTo("vg-ms-notifications");
        assertThat(xpath.evaluate(root + "name']/text()", document)).isEqualTo("vg-ms-notifications");
        assertThat(NotificationsApplication.class.getPackageName()).isEqualTo(BASE);
        assertThat(BASE.split("\\."))
                .as("STD-005/STD-006: institution, product and context")
                .containsExactly("pe", "edu", "vallegrande", "vgmsnotifications");
    }

    @Test
    void everyProductionAndTestPackageMatchesItsCanonicalSourceDirectory() throws Exception {
        var declaration = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;");
        for (String directory : List.of("src/main/java", "src/test/java")) {
            Path sourceRoot = Path.of(directory);
            int checked = 0;
            try (var files = Files.walk(sourceRoot)) {
                for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                    var match = declaration.matcher(Files.readString(file));
                    assertThat(match.find()).as("Package declaration: %s", file).isTrue();
                    String declared = match.group(1);
                    assertThat(declared.equals(BASE) || declared.startsWith(BASE + "."))
                            .as("Institutional namespace: %s", file).isTrue();
                    assertThat(sourceRoot.relativize(file.getParent()))
                            .as("Package and path must agree: %s", file).isEqualTo(Path.of(declared.replace('.', '/')));
                    checked++;
                }
            }
            assertThat(checked).as("Source set cannot be empty: %s", directory).isPositive();
        }
    }
}
