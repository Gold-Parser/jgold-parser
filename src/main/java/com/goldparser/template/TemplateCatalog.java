package com.goldparser.template;

import com.goldparser.template.pebble.PebbleTemplateInfo;
import com.goldparser.template.pgt.PgtTemplateInfo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** The templates found in a directory, described by their headers. */
public final class TemplateCatalog {
    private static final Comparator<TemplateSummary> BY_LANGUAGE = Comparator
            .comparing((TemplateSummary t) -> t.language().toLowerCase(Locale.ROOT))
            .thenComparing(t -> t.name().toLowerCase(Locale.ROOT))
            .thenComparing(t -> t.fileName().toLowerCase(Locale.ROOT));

    private final List<TemplateSummary> templates;
    private final List<String> problems;

    private TemplateCatalog(List<TemplateSummary> templates, List<String> problems) {
        this.templates = templates;
        this.problems = problems;
    }

    /**
     * Reads every {@code .pgt}, {@code .peb} and {@code .pebble} file directly inside a directory.
     *
     * @param directory the templates directory
     * @return the catalog, sorted by language, then name, then file name; templates that cannot be read are left
     *         out and named in {@link #problems()}
     * @throws IOException if the directory cannot be read
     */
    public static TemplateCatalog scan(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            throw new IOException("Templates directory not found: " + directory);
        }
        List<Path> files;
        try (Stream<Path> entries = Files.list(directory)) {
            files = entries.filter(Files::isRegularFile).filter(TemplateCatalog::isTemplate).sorted().toList();
        }
        List<TemplateSummary> found = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (Path file : files) {
            try {
                String text = TemplateFiles.readText(file);
                TemplateInfo info = extension(file).equals("pgt") ? PgtTemplateInfo.read(text) : PebbleTemplateInfo.read(text);
                found.add(TemplateSummary.of(file, info));
            } catch (IOException | RuntimeException e) {
                problems.add(file.getFileName() + ": " + e.getMessage());
            }
        }
        found.sort(BY_LANGUAGE);
        return new TemplateCatalog(List.copyOf(found), List.copyOf(problems));
    }

    /** @return the templates that satisfy {@code filter}, in catalog order */
    public List<TemplateSummary> select(TemplateFilter filter) {
        return templates.stream().filter(filter::matches).toList();
    }

    /** @return one message per template file that could not be read */
    public List<String> problems() {
        return problems;
    }

    private static boolean isTemplate(Path file) {
        String ext = extension(file);
        return ext.equals("pgt") || ext.equals("peb") || ext.equals("pebble");
    }

    private static String extension(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.substring(name.lastIndexOf('.') + 1);
    }
}
