package com.mmjang.ankihelper.ui.history;

import android.app.Activity;
import android.text.InputType;
import android.text.TextUtils;
import android.util.SparseArray;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.viewpager.widget.PagerAdapter;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.ai.AIServiceManager;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.history.HistoryActionConfig;
import com.mmjang.ankihelper.data.history.HistoryPOJO;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 历史卡片编辑页：每页一个可编辑表单，左右滑动切换，滑动/完成时自动保存。
 */
public class HistoryCardEditAdapter extends PagerAdapter {

    private final Activity mActivity;
    private final List<HistoryPOJO> mList;
    private final SparseArray<EditState> mStates = new SparseArray<>();

    private static class EditState {
        final HistoryPOJO history;
        final EditText definition;
        final EditText aiDefinition;
        final EditText translation;
        final EditText note;
        final EditText url;
        final Map<String, EditText> aiEditTexts = new HashMap<>();

        EditState(HistoryPOJO history, EditText definition, EditText aiDefinition,
                  EditText translation, EditText note, EditText url) {
            this.history = history;
            this.definition = definition;
            this.aiDefinition = aiDefinition;
            this.translation = translation;
            this.note = note;
            this.url = url;
        }
    }

    public HistoryCardEditAdapter(Activity activity, List<HistoryPOJO> list) {
        mActivity = activity;
        mList = list;
    }

    @Override
    public int getCount() {
        return mList == null ? 0 : mList.size();
    }

    @Override
    public boolean isViewFromObject(@NonNull View view, @NonNull Object object) {
        return view == object;
    }

    @NonNull
    @Override
    public Object instantiateItem(@NonNull ViewGroup container, int position) {
        HistoryPOJO history = mList.get(position);
        View view = LayoutInflater.from(mActivity).inflate(R.layout.item_history_card_edit, container, false);

        TextView wordSentence = view.findViewById(R.id.edit_word_sentence);
        wordSentence.setText(history.getWord() + "  —  " + history.getSentence());

        EditText definition = view.findViewById(R.id.edit_definition);
        EditText aiDefinition = view.findViewById(R.id.edit_ai_definition);
        EditText translation = view.findViewById(R.id.edit_translation);
        EditText note = view.findViewById(R.id.edit_note);
        EditText url = view.findViewById(R.id.edit_url);
        definition.setText(history.getDefinition());
        aiDefinition.setText(history.getAiDefinition());
        translation.setText(history.getTranslation());
        note.setText(history.getNote());
        url.setText(history.getUrl());

        // 按卡片所属预览项组过滤编辑项：组内包含的区块才显示对应编辑框
        String groupId = history.getPreviewGroupId();
        Settings settings = Settings.getInstance(mActivity);
        List<String> order = settings.getPreviewItemOrder(groupId);
        List<HistoryActionConfig> configs = settings.getHistoryActionConfigs(groupId);
        // AI释义跟随「释义」区块、翻译跟随「例句」区块
        applyEditVisibility(view, R.id.label_definition, R.id.edit_definition,
                containsKey(order, Settings.PREVIEW_BLOCK_DEFINITION));
        applyEditVisibility(view, R.id.label_ai_definition, R.id.edit_ai_definition,
                containsKey(order, Settings.PREVIEW_BLOCK_DEFINITION));
        applyEditVisibility(view, R.id.label_translation, R.id.edit_translation,
                containsKey(order, Settings.PREVIEW_BLOCK_SENTENCE));
        applyEditVisibility(view, R.id.label_note, R.id.edit_note,
                containsKey(order, Settings.PREVIEW_BLOCK_NOTE));
        applyEditVisibility(view, R.id.label_url, R.id.edit_url,
                containsKey(order, Settings.PREVIEW_BLOCK_URL));

        EditState state = new EditState(history, definition, aiDefinition, translation, note, url);

        // AI 按钮内容：每个按钮一个「标题栏（标题 + AI 按钮）+ 输入框」，预填和卡片显示一致
        Map<String, String> aiActions = parseAiActions(history.getAiActionsJson());
        LinearLayout aiContainer = view.findViewById(R.id.ai_edit_container);
        if (configs != null) {
            for (HistoryActionConfig config : configs) {
                // 仅渲染该组预览项顺序中包含的按钮
                if (!containsKey(order, Settings.previewConfigKey(config.getId()))) {
                    continue;
                }
                // 与预览卡片共用解析逻辑：先读已持久化内容，无则按 autoFetch 自动查本地音素词典
                String content = PhonemeActionResolver.resolveEffectiveContent(
                        mActivity, aiActions, config, history);

                // 区块容器
                LinearLayout section = new LinearLayout(mActivity);
                section.setOrientation(LinearLayout.VERTICAL);

                // 标题栏：标题 + AI 按钮（重新生成）
                LinearLayout titleBar = new LinearLayout(mActivity);
                titleBar.setOrientation(LinearLayout.HORIZONTAL);
                titleBar.setGravity(Gravity.CENTER_VERTICAL);
                titleBar.setPadding(0, dp(8), 0, 0);

                TextView title = new TextView(mActivity);
                title.setText(config.getDisplayName());
                title.setTextColor(0xFF727272);
                title.setTextSize(13);
                titleBar.addView(title, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView aiButton = new TextView(mActivity);
                aiButton.setText(config.getDisplayName());
                aiButton.setTextColor(0xFF727272);
                aiButton.setTextSize(12);
                aiButton.setBackgroundResource(R.drawable.history_card_btn_subtle);
                aiButton.setPadding(dp(10), dp(3), dp(10), dp(3));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.leftMargin = dp(8);
                aiButton.setLayoutParams(blp);
                titleBar.addView(aiButton);
                section.addView(titleBar);

                EditText et = new EditText(mActivity);
                et.setText(content == null ? "" : content);
                et.setGravity(Gravity.START | Gravity.TOP);
                et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                et.setMinLines(2);
                et.setTextSize(15);
                section.addView(et);
                state.aiEditTexts.put(config.getId(), et);

                aiButton.setOnClickListener(v ->
                        regenerate(history, config, et, aiButton));

                aiContainer.addView(section);
            }
        }

        mStates.put(position, state);
        container.addView(view);
        return view;
    }

    @Override
    public void destroyItem(@NonNull ViewGroup container, int position, @NonNull Object object) {
        mStates.remove(position);
        container.removeView((View) object);
    }

    @Override
    public int getItemPosition(@NonNull Object object) {
        return POSITION_NONE;
    }

    HistoryPOJO getItem(int position) {
        return mList.get(position);
    }

    /** 删除指定位置的卡片（用于编辑页删除功能）。 */
    void removeAt(int position) {
        if (mList != null && position >= 0 && position < mList.size()) {
            mList.remove(position);
            mStates.clear();
        }
    }

    /** 保存指定位置这一页的编辑内容。 */
    void savePage(int position) {
        EditState state = mStates.get(position);
        if (state == null) {
            return;
        }
        HistoryPOJO history = state.history;
        String definition = state.definition.getText().toString().trim();
        String aiDefinition = state.aiDefinition.getText().toString().trim();
        String translation = state.translation.getText().toString().trim();
        String note = state.note.getText().toString().trim();
        String url = state.url.getText().toString().trim();

        // 组装 AI 按钮内容：更新该卡片所属组内按钮，保留配置外遗留内容
        String groupId = history.getPreviewGroupId();
        List<HistoryActionConfig> configs = Settings.getInstance(mActivity)
                .getHistoryActionConfigs(groupId);
        List<String> order = Settings.getInstance(mActivity).getPreviewItemOrder(groupId);
        Map<String, String> oldActions = parseAiActions(history.getAiActionsJson());
        Map<String, String> newActions = new HashMap<>();
        // 共享按钮的内容只存共享缓存：先清理本卡片 ai_actions 中共享按钮的旧内容
        for (HistoryActionConfig config : configs) {
            if (!containsKey(order, Settings.previewConfigKey(config.getId()))) {
                continue; // 未在该组显示/编辑的按钮，不动其遗留内容
            }
            if (!TextUtils.isEmpty(config.getShareKey())) {
                oldActions.remove(config.getId());
            }
        }
        for (HistoryActionConfig config : configs) {
            if (!containsKey(order, Settings.previewConfigKey(config.getId()))) {
                continue; // 未在该组显示/编辑的按钮，不触发共享缓存删除
            }
            EditText et = state.aiEditTexts.get(config.getId());
            String v = et != null ? et.getText().toString().trim() : "";
            if (!v.isEmpty()) {
                if (!TextUtils.isEmpty(config.getShareKey())) {
                    // 共享按钮：只写共享缓存，不在本卡片重复保存
                    String shareKeyValue = "word".equals(config.getShareKey())
                            ? history.getWord() : history.getSentence();
                    ExternalDatabase.getInstance().saveAiSharedContent(config.getId(), shareKeyValue, v);
                } else {
                    newActions.put(config.getId(), v);
                }
            } else if (!TextUtils.isEmpty(config.getShareKey())) {
                // 用户清空内容（手动删除）：同步删除共享缓存，避免共享内容删不掉
                String shareKeyValue = "word".equals(config.getShareKey())
                        ? history.getWord() : history.getSentence();
                ExternalDatabase.getInstance().deleteAiSharedContent(config.getId(), shareKeyValue);
            }
        }
        for (Map.Entry<String, String> e : oldActions.entrySet()) {
            boolean configured = false;
            for (HistoryActionConfig c : configs) {
                if (c.getId().equals(e.getKey())) {
                    configured = true;
                    break;
                }
            }
            if (!configured) {
                newActions.put(e.getKey(), e.getValue());
            }
        }
        String aiJson = new Gson().toJson(newActions);

        boolean ok = ExternalDatabase.getInstance().updateHistoryEditable(
                history.getTimeStamp(), definition, aiDefinition, translation, note, url,
                history.getTag(), aiJson);
        if (ok) {
            history.setDefinition(definition);
            history.setAiDefinition(aiDefinition);
            history.setTranslation(translation);
            history.setNote(note);
            history.setUrl(url);
            history.setAiActionsJson(aiJson);
        }
    }

    /** 按预览项顺序是否包含某 key，决定成对的编辑项（label + 输入框）是否显示。 */
    private static void applyEditVisibility(View root, int labelId, int editId, boolean visible) {
        int vis = visible ? View.VISIBLE : View.GONE;
        View label = root.findViewById(labelId);
        if (label != null) {
            label.setVisibility(vis);
        }
        View edit = root.findViewById(editId);
        if (edit != null) {
            edit.setVisibility(vis);
        }
    }

    private static boolean containsKey(List<String> order, String key) {
        return order != null && order.contains(key);
    }

    private static Map<String, String> parseAiActions(String json) {
        if (json == null || json.isEmpty()) {
            return new HashMap<>();
        }
        try {
            Map<String, String> map = new Gson().fromJson(json,
                    new TypeToken<Map<String, String>>(){}.getType());
            return map != null ? map : new HashMap<String, String>();
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    /** 重新生成某个 AI 按钮内容，结果直接填入输入框，切页/完成时随表单保存。 */
    private void regenerate(HistoryPOJO history, HistoryActionConfig config,
                            EditText et, TextView btn) {
        if (config == null) {
            return;
        }
        // 复用预览卡片逻辑：启用了本地音素词典时先重新查本地音标，命中直接填入
        if (config.isPhonemeDictEnabled()) {
            String local = PhonemeActionResolver.localPhonemeContent(mActivity, history, config);
            if (local != null) {
                PhonemeActionResolver.persistLocalPhonemeContent(history, config, local);
                et.setText(local);
                return;
            }
        }
        // 提示词为空：不调用 AI
        if (TextUtils.isEmpty(config.getPrompt())) {
            Toast.makeText(mActivity, R.string.str_prompt_empty_no_ai, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!AIServiceManager.getInstance().isReady()) {
            Toast.makeText(mActivity, R.string.str_ai_not_configured, Toast.LENGTH_SHORT).show();
            return;
        }
        btn.setEnabled(false);
        btn.setText(R.string.str_ai_querying);
        new Thread(() -> {
            String result = AIServiceManager.getInstance().generateWithPrompt(
                    history.getWord(), history.getSentence(), config.getPrompt());
            mActivity.runOnUiThread(() -> {
                btn.setEnabled(true);
                btn.setText(config.getDisplayName());
                if (result != null && !result.isEmpty()) {
                    et.setText(result);
                } else {
                    Toast.makeText(mActivity, R.string.str_ai_query_failed, Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    private int dp(int value) {
        return Math.round(mActivity.getResources().getDisplayMetrics().density * value);
    }
}
