package com.goldparser.template;

import com.goldparser.template.pgt.PgtTemplateEngine;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/** Finds the {@link TemplateEngine} responsible for a template file, by file extension. */
public final class TemplateEngineRegistry {
    private final Map<String, TemplateEngine> byExtension = new LinkedHashMap<>();

    /** @return a registry containing the built-in engines (currently GOLD program templates, {@code .pgt}) */
    public static TemplateEngineRegistry withDefaults() {
        return new TemplateEngineRegistry().register(new PgtTemplateEngine());
    }

    /**
     * @param engine the engine to add
     * @return this registry
     * @throws IllegalArgumentException if one of its extensions is already handled by another engine
     */
    public TemplateEngineRegistry register(TemplateEngine engine) {
        for (String ext : engine.templateExtensions()) {
            String key = ext.toLowerCase(Locale.ROOT);
            TemplateEngine existing = byExtension.get(key);
            if (existing != null) {
                throw new IllegalArgumentException("Extension ." + key + " is already handled by engine '"
                        + existing.name() + "'");
            }
        }
        engine.templateExtensions().forEach(ext -> byExtension.put(ext.toLowerCase(Locale.ROOT), engine));
        return this;
    }

    /**
     * @param templateFile a template file
     * @return the engine for its extension, if any
     */
    public Optional<TemplateEngine> forTemplate(Path templateFile) {
        String name = templateFile.getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot < 0) {
            return Optional.empty();
        }
        return Optional.ofNullable(byExtension.get(name.substring(dot + 1).toLowerCase(Locale.ROOT)));
    }

    /** @return all handled extensions, sorted */
    public Set<String> supportedExtensions() {
        return new TreeSet<>(byExtension.keySet());
    }
}
