package com.goldparser.template;

import com.goldparser.model.CompiledGrammar;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Objects;

/**
 * Everything an engine needs besides the template itself: the grammar and where the output will go. The target
 * is either an explicit file, or a directory plus base name to which the engine adds the file extension its
 * template asks for.
 *
 * @param grammar         the compiled grammar to generate code for
 * @param outputDirectory directory used when no explicit output file is given
 * @param baseName        file name without extension used when no explicit output file is given
 * @param outputFile      explicit output file, or {@code null}
 * @param clock           time source for "generated on" values (injectable for tests)
 */
public record GenerationRequest(CompiledGrammar grammar, Path outputDirectory, String baseName,
                                Path outputFile, Clock clock) {

    public GenerationRequest {
        Objects.requireNonNull(grammar, "grammar");
        Objects.requireNonNull(clock, "clock");
        if (outputFile == null) {
            Objects.requireNonNull(outputDirectory, "outputDirectory");
            Objects.requireNonNull(baseName, "baseName");
        }
    }

    /** @return a request writing {@code baseName.<template extension>} into {@code directory} */
    public static GenerationRequest forDirectory(CompiledGrammar grammar, Path directory, String baseName) {
        return new GenerationRequest(grammar, directory, baseName, null, Clock.systemDefaultZone());
    }

    /** @return a request writing to exactly {@code file} */
    public static GenerationRequest forFile(CompiledGrammar grammar, Path file) {
        return new GenerationRequest(grammar, null, null, file, Clock.systemDefaultZone());
    }

    /** @return a copy of this request using {@code newClock} */
    public GenerationRequest withClock(Clock newClock) {
        return new GenerationRequest(grammar, outputDirectory, baseName, outputFile, newClock);
    }

    /**
     * @param extension the extension required by the template, without a dot
     * @return the file the output will be written to
     */
    public Path resolveOutput(String extension) {
        return outputFile != null ? outputFile : outputDirectory.resolve(baseName + "." + extension);
    }
}
