package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.speech.tts.Voice;
import android.text.TextUtils;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.dict.DictLanguageType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * 语音选择对话框：单选列表 + 国旗 + 按名称排序 + 预勾选当前语音 + 播放速度调节。
 * 点击列表项只切换勾选并试听（由回调负责朗读），不自动关闭对话框，方便对比多个语音；
 * 通过「取消」按钮手动关闭。
 * 历史卡片、单词测试、游戏测试共用此对话框。
 */
public class VoicePickerDialog {

    public static void show(Context context, List<Voice> voices, Voice currentVoice,
                            Consumer<Voice> onSelected) {
        if (context == null || voices == null || voices.isEmpty()) {
            return;
        }
        List<Voice> candidates = new ArrayList<>(voices);
        Collections.sort(candidates, (a, b) -> a.getName().compareTo(b.getName()));
        final String[] names = new String[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            Voice v = candidates.get(i);
            String country = v.getLocale() != null ? v.getLocale().getCountry() : "";
            // 按国家/地区加 emoji 旗帜（与发音列表一致），空国家用地球符号兜底
            String flag = TextUtils.isEmpty(country)
                    ? "\uD83C\uDF10" : DictLanguageType.getFlagByCountryISO2(country);
            names[i] = flag + "  " + v.getName();
        }

        // 自定义布局：语音列表 + 播放速度调节（padding 与原历史卡片保持一致）
        LinearLayout customLayout = new LinearLayout(context);
        customLayout.setOrientation(LinearLayout.VERTICAL);
        customLayout.setPadding(40, 20, 40, 60);

        ListView listView = new ListView(context);
        final ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                android.R.layout.simple_list_item_single_choice, names);
        listView.setAdapter(adapter);
        listView.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        // 确保列表项整行可点击，子控件不抢占焦点，避免点击只勾选不触发 item 点击
        listView.setItemsCanFocus(false);
        // 预勾选当前语言正在使用的语音
        int checkedIndex = -1;
        if (currentVoice != null && currentVoice.getName() != null) {
            for (int i = 0; i < candidates.size(); i++) {
                if (currentVoice.getName().equals(candidates.get(i).getName())) {
                    checkedIndex = i;
                    break;
                }
            }
        }
        if (checkedIndex >= 0) {
            listView.setItemChecked(checkedIndex, true);
        }
        // 限制列表高度，确保速度控件始终可见（与原历史卡片一致）
        int itemHeight = (int) (context.getResources().getDisplayMetrics().density * 48);
        int maxListHeight = itemHeight * 5;
        int totalHeight = itemHeight * candidates.size();
        listView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(totalHeight, maxListHeight)));

        // 播放速度调节（全局共享，0.3x ~ 2.0x）
        Settings settings = Settings.getInstance(context);
        TextView speedLabel = new TextView(context);
        speedLabel.setPadding(0, 20, 0, 10);
        speedLabel.setTextSize(16);
        SeekBar speedSeekBar = new SeekBar(context);
        speedSeekBar.setMax(170);
        float currentSpeed = settings.get(Settings.PRONOUNCE_SPEED, 1.0f);
        speedLabel.setText(context.getString(R.string.str_play_speed, currentSpeed));
        speedSeekBar.setProgress(Math.round((currentSpeed - 0.3f) * 100));
        speedSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float speed = 0.3f + (progress / 100.0f);
                settings.put(Settings.PRONOUNCE_SPEED, speed);
                speedLabel.setText(context.getString(R.string.str_play_speed, speed));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        customLayout.addView(listView);
        customLayout.addView(speedLabel);
        customLayout.addView(speedSeekBar);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.str_select_voice)
                .setView(customLayout)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        // 勾选时只切换选择并试听，不自动关闭对话框，方便用户对比多个语音
        listView.setOnItemClickListener((parent, view, position, id) -> {
            Voice chosen = candidates.get(position);
            if (onSelected != null) {
                onSelected.accept(chosen);
            }
        });
        dialog.show();
    }
}
