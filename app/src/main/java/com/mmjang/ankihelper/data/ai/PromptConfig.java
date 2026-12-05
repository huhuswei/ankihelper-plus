package com.mmjang.ankihelper.data.ai;

public class PromptConfig {
    private String id;
    private String name;
    private String content;

    public PromptConfig() {
        this.id = String.valueOf(System.currentTimeMillis());
        this.name = "";
        this.content = "";
    }

    public PromptConfig(String id, String name, String content) {
        this.id = id;
        this.name = name;
        this.content = content;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getDisplayName() {
        return name != null && !name.isEmpty() ? name : "Prompt";
    }
}
