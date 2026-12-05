package com.mmjang.ankihelper.data.ai;

import java.util.ArrayList;
import java.util.List;

public class AIServerConfig {
    private String id;
    private String name;
    private String baseUrl;
    private String apiKey;
    private String model;
    private List<String> models;

    public AIServerConfig() {
        this.id = String.valueOf(System.currentTimeMillis());
        this.name = "";
        this.baseUrl = "https://api.deepseek.com";
        this.apiKey = "";
        this.model = "";
    }

    public AIServerConfig(String id, String name, String baseUrl, String apiKey, String model) {
        this.id = id;
        this.name = name;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public List<String> getModels() {
        if (models == null) {
            models = new ArrayList<>();
        }
        return models;
    }

    public void setModels(List<String> models) {
        this.models = models;
    }

    public String getDisplayName() {
        return name != null && !name.isEmpty() ? name : baseUrl;
    }
}
