package com.goldparser.template;

/** Thrown when a template is malformed or cannot be applied to a grammar. Engine-independent. */
public class TemplateException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** @param message what is wrong, including the template location when known */
    public TemplateException(String message) {
        super(message);
    }
}
