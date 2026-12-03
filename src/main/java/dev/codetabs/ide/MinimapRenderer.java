package dev.codetabs.ide;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.highlighter.HighlighterIterator;
import com.intellij.openapi.editor.markup.TextAttributes;
import java.awt.*;
import java.awt.image.BufferedImage;
import dev.codetabs.core.MinimapLayout;

/** Caches a bounded, syntax-colored overview in logical document coordinates. */
final class MinimapRenderer {
    private static final int MAX_CHARS = 400000, MAX_ROWS = 2400;
    private MinimapRenderer() { }
    static BufferedImage render(EditorEx editor, int width, int height, Color background, Color foreground) {
        width = Math.max(1, width); height = Math.max(1, height);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(background); g.fillRect(0,0,width,height);
            Document doc = editor.getDocument();
            int lines = doc.getLineCount(), length = doc.getTextLength();
            if (length == 0) return image;
            CharSequence text = doc.getCharsSequence();
            int sample = Math.max(1, (lines + Math.min(height, MAX_ROWS) * 2 - 1) / (Math.min(height, MAX_ROWS) * 2));
            int budget = MAX_CHARS;
            for (int line=0; line<lines && budget>0; line+=sample) {
                int start=doc.getLineStartOffset(line), end=Math.min(doc.getLineEndOffset(line),start+Math.min(180,budget));
                if (start >= end) continue;
                int y=MinimapLayout.rowStart(line,lines,height), column=0;
                int rowHeight = Math.max(1, Math.min(2,MinimapLayout.rowEnd(line,lines,height)-y-1));
                HighlighterIterator it=editor.getHighlighter().createIterator(start);
                for (int offset=start; offset<end && column<width-5; offset++,budget--) {
                    while (!it.atEnd() && it.getEnd()<=offset) it.advance();
                    char ch=text.charAt(offset);
                    if (ch=='\t') { column+=4; continue; }
                    if (!Character.isWhitespace(ch)) {
                        Color color=foreground;
                        if (!it.atEnd()) { TextAttributes a=it.getTextAttributes(); if (a!=null && a.getForegroundColor()!=null) color=a.getForegroundColor(); }
                        g.setColor(color); g.fillRect(column+3,y,1,rowHeight);
                    }
                    column++;
                }
            }
        } finally { g.dispose(); }
        return image;
    }
}
