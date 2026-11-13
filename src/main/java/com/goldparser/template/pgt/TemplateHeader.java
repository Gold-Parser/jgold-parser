package com.goldparser.template.pgt;

/**
 * Descriptive header fields of a template. Only {@code fileExtension} influences generation.
 *
 * @param name          {@code ##TEMPLATE-NAME}
 * @param language      {@code ##LANGUAGE}
 * @param engineName    {@code ##ENGINE-NAME}
 * @param systemVersion {@code ##SYSTEM-VERSION}
 * @param author        {@code ##AUTHOR}
 * @param fileExtension {@code ##FILE-EXTENSION}, without a dot
 * @param notes         the {@code ##NOTES} block
 */
record TemplateHeader(String name, String language, String engineName, String systemVersion, String author,
                      String fileExtension, String notes) {
}
