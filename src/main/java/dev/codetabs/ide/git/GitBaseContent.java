package dev.codetabs.ide.git;

import dev.codetabs.core.GitChangeSnapshot;

/** Exact comparison against already decoded native cached revision content. No diff or I/O. */
public final class GitBaseContent {
    private GitBaseContent() { }

    public static boolean matches(CharSequence cached, CharSequence tracker) {
        if (cached == null || tracker == null || cached.length() > 2 * GitChangeSnapshot.MAX_TEXT_LENGTH
                || tracker.length() > GitChangeSnapshot.MAX_TEXT_LENGTH) return false;
        int j = 0;
        for (int i = 0; i < cached.length(); i++) {
            char c = cached.charAt(i);
            if (c == '\r') {
                if (i + 1 < cached.length() && cached.charAt(i + 1) == '\n') i++;
                c = '\n';
            }
            if (c == '\u0000' || c == '\ufffd' || j >= tracker.length() || tracker.charAt(j++) != c) return false;
        }
        return j == tracker.length();
    }
}
