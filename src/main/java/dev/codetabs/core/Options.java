package dev.codetabs.core;

public final class Options {
    public boolean enabled = true;
    public boolean minimap = true;
    public boolean bookmarks = true;
    public boolean expanded = true;
    public boolean privateMethods = true;
    public boolean types = true;
    public boolean preview = true;
    public boolean detailed = true;
    public boolean gitChanges = true;
    public int width = 84;

    public Options copy() {
        Options o = new Options();
        o.enabled = enabled; o.minimap = minimap; o.bookmarks = bookmarks; o.expanded = expanded;
        o.privateMethods = privateMethods; o.types = types; o.preview = preview; o.detailed = detailed; o.width = width; o.gitChanges = gitChanges;
        return o;
    }

    public boolean includes(Symbol s) {
        return (privateMethods || s.kind != Symbol.Kind.PRIVATE)
            && (types || s.kind != Symbol.Kind.TYPE) && (detailed || !s.detailedOnly);
    }

    public boolean same(Options o) {
        return gitChanges == o.gitChanges && sameExceptGitChanges(o);
    }

    /** Git-only preference changes do not require semantic or syntax refresh. */
    public boolean sameExceptGitChanges(Options o) {
        return enabled == o.enabled && minimap == o.minimap && bookmarks == o.bookmarks && expanded == o.expanded
            && privateMethods == o.privateMethods && types == o.types && preview == o.preview && detailed == o.detailed && width == o.width;
    }
}
