package com.goldparser.cli;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;

/** Runs a pass, waits for a change of the files it depends on, and runs it again, until the process is stopped. */
final class WatchLoop {

    /** One run of a command. */
    @FunctionalInterface
    interface Pass {
        /** @return how the run ended and what to watch before the next one */
        Result run() throws IOException;
    }

    /**
     * @param code    the run's exit code
     * @param watched the files and folders whose change should start the next run
     */
    record Result(int code, Collection<Path> watched) { }

    private final ChangeWatcher watcher = new ChangeWatcher();

    /**
     * @param pass     what to run
     * @param announce called after each run, before waiting
     * @return the exit code of the last run, once the thread is interrupted
     */
    int run(Pass pass, Runnable announce) throws IOException {
        int code = ExitCodes.OK;
        try {
            while (true) {
                Result result = pass.run();
                code = result.code();
                announce.run();
                watcher.awaitChange(result.watched());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return code;
        }
    }
}
