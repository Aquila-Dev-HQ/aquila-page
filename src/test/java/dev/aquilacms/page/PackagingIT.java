package dev.aquilacms.page;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import org.junit.jupiter.api.Test;

/**
 * The jar itself: it must carry our licence, describe the settings to IDEs and say which npm libraries are built into the
 * admin screens. There are none: the script runs on the admin app's own Vue (see {@link PageAdminBundleIT}), which the
 * CMS's jar names in its notices.
 */
class PackagingIT {

    @Test
    void jarCarriesOurLicence() throws Exception {
        assertThat(entry("META-INF/LICENSE")).contains("Apache License", "Version 2.0");
    }

    /** IDEs read this file to complete {@code aquila.page.*} in a site's application.yml. */
    @Test
    void jarDescribesOurSettingsToIdes() throws Exception {
        assertThat(entry("META-INF/spring-configuration-metadata.json")).contains("\"name\": \"aquila.page.enabled\"");
    }

    /**
     * The build writes this sentence only when Vite found no npm package in the built files. If this fails, one is inside:
     * its licence has been checked by then, and this test should name it instead.
     */
    @Test
    void noticesSayThatNoLibraryIsInside() throws Exception {
        assertThat(entry("META-INF/THIRD-PARTY-NOTICES.txt"))
                .contains("contain no third-party libraries")
                .doesNotContain("\n- ");
    }

    private static String entry(String name) throws IOException {
        try (JarFile jar = new JarFile(ownJar().toFile())) {
            ZipEntry entry = jar.getEntry(name);
            assertThat(entry).as(name + " in " + jar.getName()).isNotNull();
            try (InputStream in = jar.getInputStream(entry)) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
    }

    /** The one jar in target/ that is not the sources or the Javadoc of a release build. */
    private static Path ownJar() throws IOException {
        try (var files = Files.list(Path.of("target"))) {
            List<Path> jars = files
                    .filter(file -> file.getFileName().toString().matches("aquila-page-.*(?<!-sources|-javadoc)\\.jar"))
                    .toList();
            assertThat(jars).hasSize(1);
            return jars.getFirst();
        }
    }
}
