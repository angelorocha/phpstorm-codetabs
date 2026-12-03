package dev.codetabs.ide;

import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.ToggleAction;
import dev.codetabs.core.Options;

public final class ToggleCodeTabsAction extends ToggleAction {
    public boolean isSelected(AnActionEvent event) { return Settings.load().enabled; }
    public void setSelected(AnActionEvent event, boolean state) {
        Options options = Settings.load(); options.enabled = state; Settings.save(options);
    }
}
