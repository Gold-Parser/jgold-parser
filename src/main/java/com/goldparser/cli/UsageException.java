package com.goldparser.cli;

/** Thrown for invalid command-line usage; the runner prints it with a hint and exits with {@link ExitCodes#USAGE}. */
public class UsageException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** @param message what is wrong with the command line */
    public UsageException(String message) {
        super(message);
    }
}
