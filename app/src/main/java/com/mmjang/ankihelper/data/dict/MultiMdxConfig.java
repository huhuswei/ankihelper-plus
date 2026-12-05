package com.mmjang.ankihelper.data.dict;

import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.data.Settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MultiMdxConfig implements Comparable<MultiMdxConfig> {
    private String name;
    private int langIndex;
    private int order;
    private boolean checked;
    private String customFields;
    private List<Integer> memberDictIds;
    private String dictIntro;

    private static final String CONFIG_SEP = "|||";
    private static final String ID_SEP = ",";
    private static final String CONFIG_FLAG = "multimdx";
    private static final String SETTINGS_KEY = "multimdx_configs";

    public MultiMdxConfig() {
        this("MultiMdx词典", "", DictLanguageType.getLanguageNameList().length - 1);
    }

    public MultiMdxConfig(String name, String dictIntro, int langIndex) {
        this(name, langIndex, 0, true, "关键字@+释义", new ArrayList<Integer>(), dictIntro);
    }

    public MultiMdxConfig(String name, int langIndex, int order, boolean checked, String customFields, List<Integer> memberDictIds) {
        this(name, langIndex, order, checked, customFields, memberDictIds, "");
    }

    public MultiMdxConfig(String name, int langIndex, int order, boolean checked, String customFields, List<Integer> memberDictIds, String dictIntro) {
        this.name = name;
        this.langIndex = langIndex;
        this.order = order;
        this.checked = checked;
        this.customFields = customFields;
        this.memberDictIds = memberDictIds != null ? memberDictIds : new ArrayList<Integer>();
        this.dictIntro = dictIntro != null ? dictIntro : "";
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public int getLangIndex() { return langIndex; }
    public void setLangIndex(int langIndex) { this.langIndex = langIndex; }

    public int getOrder() { return order; }
    public void setOrder(int order) { this.order = order; }

    public boolean isChecked() { return checked; }
    public void setChecked(boolean checked) { this.checked = checked; }

    public String getCustomFields() { return customFields; }
    public void setCustomFields(String customFields) { this.customFields = customFields; }

    public List<Integer> getMemberDictIds() { return memberDictIds; }
    public void setMemberDictIds(List<Integer> memberDictIds) { this.memberDictIds = memberDictIds; }

    public String getDictIntro() { return dictIntro; }
    public void setDictIntro(String dictIntro) { this.dictIntro = dictIntro != null ? dictIntro : ""; }

    public void save() {
        List<MultiMdxConfig> all = readAllFromSettings();
        boolean found = false;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).getName().equals(this.name)) {
                all.set(i, this);
                found = true;
                break;
            }
        }
        if (!found) {
            all.add(this);
        }
        saveAllToSettings(all);
    }

    public static void delete(String name) {
        List<MultiMdxConfig> all = readAllFromSettings();
        all.removeIf(c -> c.getName().equals(name));
        saveAllToSettings(all);
    }

    public static List<MultiMdxConfig> readAllFromSettings() {
        List<MultiMdxConfig> configs = new ArrayList<>();
        Settings settings = Settings.getInstance(MyApplication.getContext());
        String raw = settings.getMultiMdxConfigs();
        if (raw == null || raw.trim().isEmpty()) return configs;
        String[] lines = raw.split("\n");
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty()) continue;
            String[] items = line.split("\\|\\|\\|");
            if (items.length < 6 || !items[0].equals(CONFIG_FLAG)) continue;
            try {
                String name = items[1].trim();
                int langIndex = Integer.parseInt(items[2].trim());
                int order = Integer.parseInt(items[3].trim());
                boolean checked = Boolean.parseBoolean(items[4].trim());
                String customFields = items[5].trim();
                List<Integer> ids = new ArrayList<>();
                if (items.length >= 7 && !items[6].trim().isEmpty()) {
                    String[] idStrs = items[6].trim().split(ID_SEP);
                    for (String idStr : idStrs) {
                        ids.add(Integer.parseInt(idStr.trim()));
                    }
                }
                String dictIntro = items.length >= 8 ? items[7].trim() : "";
                configs.add(new MultiMdxConfig(name, langIndex, order, checked, customFields, ids, dictIntro));
            } catch (Exception ignored) {}
        }
        Collections.sort(configs);
        return configs;
    }

    public static void saveAllToSettings(List<MultiMdxConfig> configs) {
        Settings settings = Settings.getInstance(MyApplication.getContext());
        StringBuilder sb = new StringBuilder();
        for (MultiMdxConfig cfg : configs) {
            sb.append(CONFIG_FLAG).append(CONFIG_SEP);
            sb.append(cfg.name).append(CONFIG_SEP);
            sb.append(cfg.langIndex).append(CONFIG_SEP);
            sb.append(configs.indexOf(cfg)).append(CONFIG_SEP);
            sb.append(cfg.checked).append(CONFIG_SEP);
            sb.append(cfg.customFields).append(CONFIG_SEP);
            for (int i = 0; i < cfg.memberDictIds.size(); i++) {
                if (i > 0) sb.append(ID_SEP);
                sb.append(cfg.memberDictIds.get(i));
            }
            sb.append(CONFIG_SEP).append(cfg.dictIntro);
            sb.append("\n");
        }
        settings.setMultiMdxConfigs(sb.toString());
    }

    @Override
    public int compareTo(MultiMdxConfig o) {
        return this.order - o.order;
    }
}
