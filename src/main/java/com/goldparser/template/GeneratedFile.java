package com.goldparser.template;

import java.nio.file.Path;

/**
 * The result of a template run. Producing it does not touch the file system; the caller decides whether and
 * how to write it.
 *
 * @param path    where the content is meant to be written
 * @param content the generated text
 */
public record GeneratedFile(Path path, String content) {
}
