package com.goldparser.io;

import com.goldparser.model.CompiledGrammar;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Registry of {@link SerializationStrategy} instances, keyed by file extension. */
public final class SerializationRegistry {
    private final Map<String, SerializationStrategy> byExtension = new LinkedHashMap<>();

    /** @return a registry with the built-in CGT, EGT and JSON strategies */
    public static SerializationRegistry withDefaults() {
        return new SerializationRegistry().register(new CgtSerializationStrategy())
                .register(new EgtSerializationStrategy())
                .register(new JsonSerializationStrategy());
    }

    /** Registers (or replaces) a strategy. @return this registry */
    public SerializationRegistry register(SerializationStrategy strategy) {
        byExtension.put(strategy.fileExtension().toLowerCase(Locale.ROOT), strategy);
        return this;
    }

    /** @return the registered file extensions in registration order, without dots */
    public java.util.Set<String> supportedExtensions() {
        return java.util.Collections.unmodifiableSet(byExtension.keySet());
    }

    /** @return the strategy for an extension such as {@code "cgt"} */
    public Optional<SerializationStrategy> forExtension(String extension) {
        return Optional.ofNullable(byExtension.get(extension.toLowerCase(Locale.ROOT)));
    }

    private SerializationStrategy forPath(Path path) {
        String n = path.getFileName().toString();
        int dot = n.lastIndexOf('.');
        String ext = dot < 0 ? "" : n.substring(dot + 1);
        return forExtension(ext).orElseThrow(() -> new IllegalArgumentException("No format registered for ." + ext));
    }

    /**
     * Saves using the strategy matching the file extension.
     *
     * @param grammar the grammar
     * @param file    destination
     * @throws IOException on I/O failure
     */
    public void save(CompiledGrammar grammar, Path file) throws IOException {
        try (OutputStream out = Files.newOutputStream(file)) {
            forPath(file).write(grammar, out);
        }
    }

    /**
     * Loads using the strategy matching the file extension.
     *
     * @param file source
     * @return the grammar
     * @throws IOException on I/O failure
     */
    public CompiledGrammar load(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return forPath(file).read(in);
        }
    }
}
