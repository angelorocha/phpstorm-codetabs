package dev.codetabs.core;

/** Bounded extraction of source headers from validated syntax ranges. */
public abstract class SemanticSource {
    public static final int MAX_HEADER = 2048;
    private final CharSequence text;

    protected SemanticSource(CharSequence text) { this.text = text; }
    protected abstract int line(int offset);

    public boolean valid(SyntaxNode node) {
        return node != null && node.start() >= 0 && node.end() > node.start() && node.end() <= text.length();
    }
    public String slice(int start, int end) {
        if (start < 0 || end < start || end > text.length()) return "";
        int limit = Math.min(end, start + MAX_HEADER);
        String result = text.subSequence(start, limit).toString();
        return limit < end ? result + "\u2026" : result;
    }
    public String text(SyntaxNode node) { return valid(node) ? slice(node.start(), node.end()) : ""; }
    public static String clean(String value) { return value == null ? "" : value.replaceAll("\\s+", " ").trim(); }

    public Symbol symbol(SyntaxNode node, int anchor, String name, Symbol.Kind kind, String preview, boolean detailedOnly) {
        if (!valid(node) || anchor < node.start() || anchor >= node.end() || name == null || name.trim().length() == 0) return null;
        return new Symbol(name, kind, anchor, node.start(), node.end(), line(anchor), preview, detailedOnly);
    }

    /** Find a direct, structural child without walking a subtree or allocating its text. */
    public static SyntaxNode child(SyntaxNode node, String... types) {
        int count = 0;
        for (SyntaxNode child = node.firstChild(); child != null && count++ < 256; child = child.nextSibling()) {
            for (String type : types) if (child.is(type)) return child;
        }
        return null;
    }
}
