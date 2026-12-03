package dev.codetabs.core;

public final class Symbol {
    public enum Kind { TYPE, CONSTRUCTOR, PUBLIC, PROTECTED, PRIVATE, STATIC, FUNCTION, SECTION }
    public final String name;
    public final Kind kind;
    public final int offset, endOffset, line;
    public final String signature;

    public Symbol(String name, Kind kind, int offset, int endOffset, int line, String signature) {
        this.name = name;
        this.kind = kind;
        this.offset = offset;
        this.endOffset = endOffset;
        this.line = line;
        this.signature = signature;
    }
}
