package com.goldparser.generator;

/**
 * Precedence of a terminal.
 *
 * @param level         higher binds tighter
 * @param associativity how equal-precedence operators group
 */
public record Precedence(int level, Associativity associativity) {
}
