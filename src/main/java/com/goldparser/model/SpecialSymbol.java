package com.goldparser.model;

/**
 * Engine-defined symbols: end of input and the lexical error marker.
 *
 * @param index position in the symbol table
 * @param name  "EOF" or "Error" by convention
 * @param kind  END_OF_FILE or ERROR
 */
public record SpecialSymbol(int index, String name, SymbolKind kind) implements Symbol {
    public SpecialSymbol {
        if (kind != SymbolKind.END_OF_FILE && kind != SymbolKind.ERROR) {
            throw new IllegalArgumentException("Not a special kind: " + kind);
        }
    }
}
