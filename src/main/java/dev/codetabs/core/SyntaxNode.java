package dev.codetabs.core;

/** Read-only syntax structure used by semantic providers. Coordinates belong to the host document. */
public interface SyntaxNode {
    String language();
    boolean is(String type);
    String name();
    String string(String accessor);
    boolean flag(String accessor);
    SyntaxNode element(String accessor);
    SyntaxNode parent();
    SyntaxNode firstChild();
    SyntaxNode nextSibling();
    int start();
    int end();
    int anchor();
    boolean same(SyntaxNode other);
}
