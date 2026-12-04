package dev.codetabs.core;

/** A provider recognizes only structures supplied by the IDE's syntax tree. */
public interface SemanticProvider {
    Symbol read(SyntaxNode node, SemanticSource source);
}
