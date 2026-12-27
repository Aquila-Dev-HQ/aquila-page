package dev.aquilacms.page.template;

import static org.assertj.core.api.Assertions.assertThat;

import dev.aquilacms.page.template.TemplateFiles.TemplateFile;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.mock.env.MockEnvironment;

/** Reading the slot tags of a template file, and finding the files in a directory and in a jar. */
class TemplateFilesTest {

    @Test
    void slotsAreReadInBothTagFormsInOrder() {
        assertThat(TemplateFiles.slotsIn("""
                <aquila:slot name="content"/>
                <aquila:slot name="sidebar"></aquila:slot>
                <aquila:slot name='footer' />
                """)).containsExactly("content", "sidebar", "footer");
    }

    @Test
    void otherAttributesAreIgnored() {
        assertThat(TemplateFiles.slotsIn("""
                <aquila:slot class="wide" data-name="not-this" title="a > b name='nor-this'" name = "content"
                    th:if="${page.title}"/>
                <AQUILA:SLOT
                    NAME="shouted"></AQUILA:SLOT>
                """)).containsExactly("content", "shouted");
    }

    @Test
    void tagInAnHtmlCommentIsIgnored() {
        assertThat(TemplateFiles.slotsIn("""
                <!-- <aquila:slot name="off"/> -->
                <aquila:slot name="on"/>
                <!--
                    <aquila:slot name="also-off"/>
                -->
                <!--/* <aquila:slot name="parser-comment"/> */-->
                """)).containsExactly("on");
    }

    @Test
    void aSlotIsListedOnceAndOnlySlotTagsCount() {
        assertThat(TemplateFiles.slotsIn("""
                <aquila:slot name="content"/>
                <aquila:slot name="content"/>
                <aquila:slot name=""/>
                <aquila:slot/>
                <aquila:slots name="other"/>
                <slot name="plain"/>
                """)).containsExactly("content");
    }

    @Test
    void tagInAThymeleafParserCommentIsIgnored() {
        assertThat(TemplateFiles.slotsIn("""
                <!--/*--> <aquila:slot name="between-markers"/> <!--*/-->
                <!--/*
                    <!-- an ordinary comment inside -->
                    <aquila:slot name="after-a-nested-comment"/>
                */-->
                <aquila:slot name="on"/>
                """)).containsExactly("on");
    }

    @Test
    void tagInAPrototypeOnlyCommentIsRead() {
        // Thymeleaf takes the markers away and draws what is between them.
        assertThat(TemplateFiles.slotsIn("""
                <!--/*/ <aquila:slot name="first"/> /*/-->
                <aquila:slot name="second"/>
                <!--/*/
                    <aquila:slot name="third"/>
                /*/-->
                <!--/* <!--/*/ <aquila:slot name="off"/> /*/--> */-->
                """)).containsExactly("first", "second", "third");
    }

    @Test
    void onlyNamesShapedLikeASlotKeyAreListed() {
        assertThat(TemplateFiles.slotsIn("""
                <aquila:slot name="${x}"/>
                <aquila:slot name="  "/>
                <aquila:slot name="Side Bar"/>
                <aquila:slot name=" column-2 "/>
                """)).containsExactly("column-2");
    }

    @Test
    void folderWithANonAsciiNameGivesTheSameViewNames(@TempDir Path dir) throws IOException {
        Path site = dir.resolve("Jos\u00e9 caf\u00e9");
        write(site.resolve("templates/pages/nested/inner.html"), "");

        List<TemplateFile> expected = List.of(new TemplateFile("pages/nested/inner", List.of()));
        assertThat(scan("classpath:/templates/", site.toUri().toURL())).isEqualTo(expected);
        assertThat(scan(site.toUri() + "templates/")).isEqualTo(expected);
        assertThat(scan("file:" + site + "/templates/")).isEqualTo(expected);
    }

    @Test
    void jarInAFolderWithANonAsciiNameGivesTheSameViewNames(@TempDir Path dir) throws IOException {
        Path jar = Files.createDirectories(dir.resolve("caf\u00e9")).resolve("site.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
            for (String folder : List.of("templates/", "templates/pages/", "templates/pages/nested/")) {
                entry(out, folder, "");
            }
            entry(out, "templates/pages/nested/inner.html", "");
        }

        assertThat(scan("classpath:/templates/", jar.toUri().toURL()))
                .containsExactly(new TemplateFile("pages/nested/inner", List.of()));
    }

    @Test
    void relativeFilePrefixGivesTheSameViewNames() throws IOException {
        // Under target/, because the folder has to be named relative to where the tests run.
        Path site = Files.createTempDirectory(Files.createDirectories(Path.of("target")), "views");
        write(site.resolve("templates/pages/nested/inner.html"), "<aquila:slot name=\"content\"/>");
        assertThat(site).isRelative();

        for (String prefix : List.of("file:" + site + "/templates/", "file:./" + site + "/templates/")) {
            assertThat(scan(prefix)).as(prefix)
                    .containsExactly(new TemplateFile("pages/nested/inner", List.of("content")));
        }
    }

    @Test
    void filesAreFoundInsideAJar(@TempDir Path dir) throws IOException {
        Path jar = dir.resolve("site.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
            // Maven writes an entry for each directory too, which is how a directory is found in a jar.
            for (String folder : List.of("templates/", "templates/pages/", "templates/pages/nested/",
                    "templates/blocks/")) {
                entry(out, folder, "");
            }
            entry(out, "templates/pages/content.html", "<aquila:slot name=\"content\"/>");
            entry(out, "templates/pages/nested/inner.html", "<p>none</p>");
            entry(out, "templates/pages/notes.txt", "not a template");
            entry(out, "templates/blocks/hero.html", "<p>a block</p>");
        }

        assertThat(scan("classpath:/templates/", jar.toUri().toURL())).containsExactly(
                new TemplateFile("pages/content", List.of("content")),
                new TemplateFile("pages/nested/inner", List.of()));
    }

    @Test
    void filesOfSeveralClasspathEntriesAreListedOnceAndTheFirstWins(@TempDir Path dir) throws IOException {
        // A space, because a URL writes it as %20.
        Path first = dir.resolve("the site");
        Path second = dir.resolve("a module");
        write(first.resolve("templates/pages/shared page.html"), "<aquila:slot name=\"sites\"/>");
        write(second.resolve("templates/pages/shared page.html"), "<aquila:slot name=\"modules\"/>");
        write(second.resolve("templates/pages/extra.html"), "");

        assertThat(scan("classpath:/templates/", first.toUri().toURL(), second.toUri().toURL())).containsExactly(
                new TemplateFile("pages/extra", List.of()),
                new TemplateFile("pages/shared page", List.of("sites")));
    }

    @Test
    void thymeleafPrefixAndSuffixAreFollowed(@TempDir Path dir) throws IOException {
        write(dir.resolve("views/pages/a.htm"), "");
        write(dir.resolve("views/pages/b.html"), "");
        write(dir.resolve("templates/pages/c.htm"), "");

        var environment = new MockEnvironment()
                .withProperty("spring.thymeleaf.prefix", "classpath:/views/")
                .withProperty("spring.thymeleaf.suffix", ".htm");
        try (var loader = new URLClassLoader(new URL[] {dir.toUri().toURL()}, null)) {
            TemplateFiles files = new TemplateFiles(environment, new DefaultResourceLoader(loader));

            assertThat(files.all()).extracting(TemplateFile::view).containsExactly("pages/a");
            assertThat(files.find("pages/a")).isPresent();
            assertThat(files.find("pages/c")).isEmpty();
            assertThat(files.find(null)).isEmpty();
            assertThat(files.exists("pages/a")).isTrue();
            assertThat(files.exists("pages/b")).isFalse();
            assertThat(files.exists("pages/c")).isFalse();
        }
    }

    @Test
    void onlyAFileInThePagesFolderExistsAsATemplate(@TempDir Path dir) throws IOException {
        write(dir.resolve("templates/pages/nested/inner.html"), "");
        write(dir.resolve("templates/blocks/hero.html"), "");
        try (var loader = new URLClassLoader(new URL[] {dir.toUri().toURL()}, null)) {
            TemplateFiles files = new TemplateFiles(new MockEnvironment(), new DefaultResourceLoader(loader));

            assertThat(files.exists("pages/nested/inner")).isTrue();
            assertThat(files.exists("pages/gone")).isFalse();
            assertThat(files.exists("blocks/hero")).isFalse();
            assertThat(files.exists("pages/../blocks/hero")).isFalse();
            assertThat(files.exists(null)).isFalse();
        }
    }

    private static List<TemplateFile> scan(String prefix, URL... classpath) throws IOException {
        // No parent loader, so that nothing of this module's own classpath is seen.
        try (var loader = new URLClassLoader(classpath, null)) {
            var environment = new MockEnvironment().withProperty("spring.thymeleaf.prefix", prefix);
            return new TemplateFiles(environment, new DefaultResourceLoader(loader)).all();
        }
    }

    private static void entry(JarOutputStream out, String name, String text) throws IOException {
        out.putNextEntry(new JarEntry(name));
        out.write(text.getBytes(StandardCharsets.UTF_8));
        out.closeEntry();
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }
}
