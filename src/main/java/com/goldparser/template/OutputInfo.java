package com.goldparser.template;

import java.io.File;
import java.nio.file.Path;

/**
 * Facts about the file being generated, which templates may print (a header comment, an include guard, ...).
 *
 * @param file     file name, e.g. {@code Calc.java}
 * @param fileBase file name without extension, e.g. {@code Calc}
 * @param filePath absolute path of the file
 * @param path     absolute directory of the file, ending with the platform's separator
 */
public record OutputInfo(String file, String fileBase, String filePath, String path) {

    /** @return the facts about {@code outputFile} */
    public static OutputInfo of(Path outputFile) {
        Path absolute = outputFile.toAbsolutePath();
        String name = absolute.getFileName().toString();
        int dot = name.lastIndexOf('.');
        Path parent = absolute.getParent();
        return new OutputInfo(name, dot > 0 ? name.substring(0, dot) : name, absolute.toString(),
                parent == null ? "" : parent + File.separator);
    }
}
