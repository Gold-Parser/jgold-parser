package com.goldparser.cli;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** Blocks until a watched file changes, or something in a watched folder (subfolders included) does. */
final class ChangeWatcher {
    private static final long SETTLE_MILLIS = 150;

    private final Map<WatchKey, Path> directories = new HashMap<>();
    private final Set<Path> files = new HashSet<>();
    private final Set<Path> folders = new HashSet<>();

    /**
     * Waits for the next change. Editors save in several steps, so it returns shortly after the last event.
     *
     * @param paths files and folders to watch
     * @throws IOException          if watching is not possible
     * @throws InterruptedException if the thread is interrupted while waiting
     */
    void awaitChange(Collection<Path> paths) throws IOException, InterruptedException {
        try (WatchService service = FileSystems.getDefault().newWatchService()) {
            directories.clear();
            files.clear();
            folders.clear();
            for (Path path : paths) {
                Path absolute = path.toAbsolutePath().normalize();
                if (Files.isDirectory(absolute)) {
                    folders.add(absolute);
                    registerTree(service, absolute);
                } else {
                    files.add(absolute);
                    register(service, absolute.getParent());
                }
            }
            while (!changed(service, service.take())) {
                // keep waiting for an event that concerns a watched path
            }
            Thread.sleep(SETTLE_MILLIS);
            for (WatchKey key = service.poll(); key != null; key = service.poll()) {
                key.reset();
            }
        }
    }

    private boolean changed(WatchService service, WatchKey key) throws IOException {
        Path directory = directories.get(key);
        boolean relevant = false;
        for (WatchEvent<?> event : key.pollEvents()) {
            if (!(event.context() instanceof Path name)) {
                continue;
            }
            Path changed = directory.resolve(name);
            if (event.kind() == StandardWatchEventKinds.ENTRY_CREATE && Files.isDirectory(changed)
                    && isInWatchedFolder(changed)) {
                registerTree(service, changed);
            }
            relevant |= files.contains(changed) || isInWatchedFolder(changed);
        }
        key.reset();
        return relevant;
    }

    private boolean isInWatchedFolder(Path path) {
        return folders.stream().anyMatch(path::startsWith);
    }

    private void registerTree(WatchService service, Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path directory : (Iterable<Path>) walk.filter(Files::isDirectory)::iterator) {
                register(service, directory);
            }
        }
    }

    private void register(WatchService service, Path directory) throws IOException {
        WatchKey key = directory.register(service, StandardWatchEventKinds.ENTRY_CREATE,
                StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE);
        directories.put(key, directory);
    }
}
