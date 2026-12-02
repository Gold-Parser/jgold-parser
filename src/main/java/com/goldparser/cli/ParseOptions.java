package com.goldparser.cli;

import java.nio.file.Path;
import java.util.Optional;

/**
 * What the command line says about how to parse.
 *
 * @param language  the language file given with {@code --lang}; otherwise it is found by {@code locator}
 * @param locator   where to look for the language of a source file
 * @param extension only check files with this extension (folders only), lower case, without the dot
 * @param json      show errors as JSON on standard output instead of text on standard error
 * @param debug     show debug information on standard error
 * @param print     print the parse tree on standard output instead of saving it
 */
record ParseOptions(Optional<Path> language, LanguageLocator locator, Optional<String> extension, boolean json,
                    boolean debug, boolean print) {

    /** @return the options in {@code parsed} */
    static ParseOptions from(Arguments parsed) {
        return new ParseOptions(
                parsed.value("-l", "--lang").map(Path::of),
                LanguageLocator.forOption(parsed.value("--lang-dir")),
                parsed.value("--ext").map(e -> e.startsWith(".") ? e.substring(1) : e)
                        .map(e -> e.toLowerCase(java.util.Locale.ROOT)),
                parsed.flag("--json-diagnostics"),
                parsed.flag("--debug"),
                parsed.flag("-p", "--print"));
    }
}
