package com.mmjang.ankihelper.ui.popup;

public class ToolbarButtonItem {
    private String id;
    private String label;
    private boolean hasSwitch;
    private boolean enabled;

    public ToolbarButtonItem(String id, String label, boolean hasSwitch, boolean enabled) {
        this.id = id;
        this.label = label;
        this.hasSwitch = hasSwitch;
        this.enabled = enabled;
    }

    public String getId() { return id; }
    public String getLabel() { return label; }
    public boolean hasSwitch() { return hasSwitch; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
