package com.goldparser.cli;

import com.goldparser.cli.inspect.InspectCommand;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Holds the available commands in registration order. Adding a command never touches existing code:
 * <pre>{@code
 * CommandRegistry registry = CommandRegistry.withDefaults().register(new MyCommand());
 * }</pre>
 */
public final class CommandRegistry {
    private final Map<String, Command> commands = new LinkedHashMap<>();

    /** @return a registry containing the built-in commands */
    public static CommandRegistry withDefaults() {
        return new CommandRegistry()
                .register(new CompileCommand())
                .register(CompileCommand.gold())
                .register(new CompileAllCommand())
                .register(new DumpCommand())
                .register(new Cgt2GrmCommand())
                .register(new InspectCommand())
                .register(new LintCommand())
                .register(new FmtCommand())
                .register(new ParseCommand())
                .register(new LexCommand())
                .register(new LspCommand())
                .register(new SkeletonCommand())
                .register(new Pgt2PebbleCommand());
    }

    /**
     * @param command the command to add
     * @return this registry
     * @throws IllegalArgumentException if the name is already taken
     */
    public CommandRegistry register(Command command) {
        if (commands.putIfAbsent(command.name(), command) != null) {
            throw new IllegalArgumentException("Command already registered: " + command.name());
        }
        return this;
    }

    /** @return the command with that name, if registered */
    public Optional<Command> find(String name) {
        return Optional.ofNullable(commands.get(name));
    }

    /** @return all commands in registration order */
    public Collection<Command> all() {
        return commands.values();
    }
}
