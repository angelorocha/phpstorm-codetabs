package dev.codetabs.core;

public final class Symbol {
    public enum Kind { TYPE, CONSTRUCTOR, PUBLIC, PROTECTED, PRIVATE, STATIC, FUNCTION, SECTION, SELECTOR, MIXIN, PLACEHOLDER, DIRECTIVE, ANIMATION, STYLE_FUNCTION }
    public final String name;
    public final Kind kind;
    public final int offset, startOffset, endOffset, line;
    public final boolean detailedOnly;
    public final boolean legacy;
    public final String signature;

    public Symbol(String name, Kind kind, int offset, int endOffset, int line, String signature) {
        this(name, kind, offset, offset, endOffset, line, signature, false, true);
    }

    public Symbol(String name, Kind kind, int offset, int startOffset, int endOffset, int line,
                  String signature, boolean detailedOnly) {
        this(name, kind, offset, startOffset, endOffset, line, signature, detailedOnly, false);
    }

    private Symbol(String name, Kind kind, int offset, int startOffset, int endOffset, int line,
                   String signature, boolean detailedOnly, boolean legacy) {
        this.name = name;
        this.kind = kind;
        this.offset = offset;
        this.startOffset = startOffset;
        this.detailedOnly = detailedOnly;
        this.legacy = legacy;
        this.endOffset = endOffset;
        this.line = line;
        this.signature = signature;
    }
}
