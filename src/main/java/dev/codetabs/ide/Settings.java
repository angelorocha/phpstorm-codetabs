package dev.codetabs.ide;

import com.intellij.ide.util.PropertiesComponent;
import dev.codetabs.core.Options;

final class Settings {
    private static final String PREFIX = "codetabs.";
    private Settings() { }
    static Options load() {
        PropertiesComponent p = PropertiesComponent.getInstance();
        Options o = new Options();
        o.enabled = flag(p, "enabled", true);
        o.minimap = flag(p, "minimap", true);
        o.bookmarks = flag(p, "bookmarks", true);
        o.gitChanges = flag(p, "gitChanges", true);
        o.expanded = flag(p, "expanded", true);
        o.privateMethods = flag(p, "privateMethods", true);
        o.types = flag(p, "types", true);
        o.preview = flag(p, "preview", true);
        o.detailed = !"essential".equals(p.getValue(PREFIX + "density"));
        try { o.width = Math.max(48, Math.min(180, Integer.parseInt(p.getValue(PREFIX + "width")))); }
        catch (NumberFormatException ignored) { }
        return o;
    }
    private static boolean flag(PropertiesComponent p, String key, boolean fallback) {
        String value = p.getValue(PREFIX + key);
        return value == null ? fallback : Boolean.parseBoolean(value);
    }
    static void save(Options o) {
        PropertiesComponent p = PropertiesComponent.getInstance();
        p.setValue(PREFIX + "enabled", Boolean.toString(o.enabled));
        p.setValue(PREFIX + "minimap", Boolean.toString(o.minimap));
        p.setValue(PREFIX + "bookmarks", Boolean.toString(o.bookmarks));
        p.setValue(PREFIX + "gitChanges", Boolean.toString(o.gitChanges));
        p.setValue(PREFIX + "expanded", Boolean.toString(o.expanded));
        p.setValue(PREFIX + "privateMethods", Boolean.toString(o.privateMethods));
        p.setValue(PREFIX + "types", Boolean.toString(o.types));
        p.setValue(PREFIX + "preview", Boolean.toString(o.preview));
        p.setValue(PREFIX + "density", o.detailed ? "detailed" : "essential");
        p.setValue(PREFIX + "width", Integer.toString(o.width));
        CodeTabsComponent.refreshAll();
    }
}
