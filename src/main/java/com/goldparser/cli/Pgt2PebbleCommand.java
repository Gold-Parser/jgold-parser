package com.goldparser.cli;

import com.goldparser.template.TemplateFiles;
import com.goldparser.template.pgt.PgtToPebbleConverter;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** {@code pgt2pebble}: converts a GOLD program template into a Pebble template. */
public final class Pgt2PebbleCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("-o", "--output");

    private final PgtToPebbleConverter converter = new PgtToPebbleConverter();

    @Override
    public String name() {
        return "pgt2pebble";
    }

    @Override
    public String description() {
        return "Convert a GOLD program template (.pgt) to a Pebble template";
    }

    @Override
    public String help() {
        return """
                Usage: %s pgt2pebble <template.pgt> [options]

                Converts a GOLD program template into an equivalent Pebble template, which can then be
                used with '%s skeleton' or edited freely. Anything that cannot be converted exactly
                (for example '.Padded' variables) is reported as a warning.

                Options:
                  -o, --output <file>    Output file (default: next to the template, named
                                         <template>.<generated extension>.peb, e.g. Constants.java.peb;
                                         the part before '.peb' decides the extension of the generated code)
                  -h, --help             Show this help

                Exit codes: 0 success, 1 conversion failed, 2 invalid usage.
                """.formatted(CommandLineRunner.PROGRAM, CommandLineRunner.PROGRAM);
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, Set.of());
        Path input = Path.of(parsed.singlePositional("template file"));
        if (!Files.isRegularFile(input)) {
            throw new IOException("Template file not found: " + input);
        }

        PgtToPebbleConverter.Result result =
                converter.convert(TemplateFiles.readText(input), input.getFileName().toString());
        Path output = parsed.value("-o", "--output").map(Path::of)
                .orElseGet(() -> defaultOutput(input, result.outputExtension()));

        result.warnings().forEach(w -> err.println("warning: " + w));
        Files.writeString(output, result.template(), StandardCharsets.UTF_8);
        out.println("Wrote " + output);
        return ExitCodes.OK;
    }

    private static Path defaultOutput(Path input, String generatedExtension) {
        String name = input.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        return input.toAbsolutePath().getParent().resolve(base + "." + generatedExtension + ".peb");
    }
}
