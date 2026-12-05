package com.mmjang.ankihelper.ui.popup;


import android.content.DialogInterface;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.anki.AnkiDroidHelper;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.plan.OutputPlanPOJO;
import com.mmjang.ankihelper.util.ActivityUtil;
import com.mmjang.ankihelper.util.ColorThemeUtils;
import com.mmjang.ankihelper.util.DialogUtil;
import com.mmjang.ankihelper.util.Trace;
import com.mmjang.ankihelper.util.Utils;

import java.io.IOException;


/**
 * @ProjectName: ankihelper
 * @Package: com.mmjang.ankihelper.ui.popup
 * @ClassName: PopupSettingActivity
 * @Description: java类作用描述
 * @Author: 唐朝
 * @CreateDate: 2022/5/19 9:57 PM
 * @UpdateUser: 更新者
 * @UpdateDate: 2022/5/19 9:57 PM
 * @UpdateRemark: 更新说明
 * @Version: 1.0
 */
public class PopupSettingActivity extends AppCompatActivity {
    private AnkiDroidHelper mAnkiDroid;
    Settings settings;
    private List<OutputPlanPOJO> mPlanList;
    private SeekBar seekBarFontSize;
    private TextView textViewSeekBar;
    private TextView textViewClearCache;
    private TextView textViewChoosePlans;
    private TextView textViewChooseDecks;
    private SwitchCompat switchDeck;
    private SwitchCompat switchIgnoreDeck;
    private SwitchCompat switchAutomaticTranslation;
//    private SwitchCompat switchCopyMarked;

    private SwitchCompat switchCopyContextMenu;
    private SwitchCompat switchSelectAllContextMenu;
    private SwitchCompat switchRichToPlainContextMenu;
    private SwitchCompat switchShareTextContextMenu;
    private SwitchCompat switchSymbol;
    private SwitchCompat switchMergeBoldTags;
    private SwitchCompat switchAutoSearch;
    private RecyclerView toolbarButtonsRecycler;
    private ToolbarButtonAdapter toolbarButtonAdapter;

    int number = 0;
//    int alpha = 100;
    private String STR_SET_SIZE;//"BigBang字体大小: %dsp";
    private static final int REQUEST_OVERLAYS_WINDOW = 2;
    private static final int REQUEST_ACCESSIBILITY_SETTINGS = 3;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
//        if(Settings.getInstance(this).getPinkThemeQ()){
//            setTheme(R.style.AppThemePink);
//        }else{
//            setTheme(R.style.AppTheme);
//        }
        ColorThemeUtils.initColorTheme(PopupSettingActivity.this);
        super.onCreate(savedInstanceState);
        settings = Settings.getInstance(MyApplication.getContext());
        ActivityUtil.checkAndStartAnkiDroid(this);
        setContentView(R.layout.activity_popup_settings);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        textViewSeekBar = (TextView) findViewById(R.id.tv_bigbing_font_size);
        textViewClearCache = (TextView) findViewById(R.id.tv_clear_cache);
        textViewChoosePlans = (TextView) findViewById(R.id.tv_choose_planlist);
        textViewChooseDecks = (TextView) findViewById(R.id.tv_choose_decklist);
        seekBarFontSize = (SeekBar) findViewById(R.id.sb_bing_font_size);
        switchDeck = (SwitchCompat) findViewById(R.id.switch_select_deck);
        switchIgnoreDeck = (SwitchCompat) findViewById(R.id.switch_ignore_deck_scheme);
        switchAutomaticTranslation = (SwitchCompat) findViewById(R.id.switch_automatic_translation);
//        switchCopyMarked = (SwitchCompat) findViewById(R.id.switch_copy_marked);
        switchCopyContextMenu = (SwitchCompat) findViewById(R.id.switch_copy_context_menu);
        switchSelectAllContextMenu = (SwitchCompat) findViewById(R.id.switch_select_all_context_menu);
        switchRichToPlainContextMenu = (SwitchCompat) findViewById(R.id.switch_rich_to_plain_text_context_menu);
        switchShareTextContextMenu = (SwitchCompat) findViewById(R.id.switch_share_text_context_menu);
        switchSymbol = (SwitchCompat) findViewById(R.id.switch_select_symbol);
        switchMergeBoldTags = (SwitchCompat) findViewById(R.id.switch_merge_bold_tags);
        switchAutoSearch = (SwitchCompat) findViewById(R.id.switch_auto_search);
        toolbarButtonsRecycler = (RecyclerView) findViewById(R.id.toolbar_buttons_recycler);

        STR_SET_SIZE = this.getResources().getString(R.string.tv_font_size);


        initAnkiApi();
        loadPlanList();
        //设置最大值(设置不了最小值)
        seekBarFontSize.setMax(36);
        //设置初始值
//        alpha  = settings.getFloatingButtonAlpha();
        number = settings.getPopupFontSize();
        boolean isDeckEnable = settings.getPopupSpinnerDeckEnable();
        switchDeck.setChecked(isDeckEnable);
        switchIgnoreDeck.setEnabled(isDeckEnable);
        switchIgnoreDeck.setChecked(settings.getPopupIgnoreDeckScheme());
        switchAutomaticTranslation.setChecked(settings.getPopupToolbarAutomaticTranslationEnable());
//        switchCopyMarked.setChecked(settings.get(Settings.COPY_MARKED_TEXT, false));
        switchCopyContextMenu.setChecked(settings.get(Settings.WEBVIEW_CONTEXT_MENU_COPY, true));
        switchSelectAllContextMenu.setChecked(settings.get(Settings.WEBVIEW_CONTEXT_MENU_SELECT_ALL, true));
        switchRichToPlainContextMenu.setChecked(settings.get(Settings.WEBVIEW_CONTEXT_MENU_RICH_TO_PLAIN, false));
        switchShareTextContextMenu.setChecked(settings.get(Settings.WEBVIEW_CONTEXT_MENU_SHARE_TEXT, true));
        switchSymbol.setChecked(settings.getPopupSwitchSymbolSelection());
        switchMergeBoldTags.setChecked(settings.get(Settings.POPUP_SWITCH_MERGE_BOLD_TAGS, false));
        switchAutoSearch.setChecked(settings.get(Settings.POPUP_SWITCH_AUTO_SEARCH, true));
        initToolbarButtonsRecycler();

        textViewSeekBar.setTextSize(number);
        seekBarFontSize.setProgress(number);
        textViewSeekBar.setText(String.format(STR_SET_SIZE, seekBarFontSize.getProgress()));

        //设置不可滑动
//      seekBarMin.setEnabled(false);
        seekBarFontSize.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            //改变数值
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                number = progress;
                settings.setPopupTextSize(number);
                textViewSeekBar.setTextSize(settings.getPopupFontSize());
                textViewSeekBar.setText(String.format(STR_SET_SIZE, number));

                //如果需要设置最小值，如下 (注：上面设置最大值现对应要减10：seekBar.setMax(70-10);)
//                progress += 10;
//                textView.setText(progress + "");
            }

            //开始拖动
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
//                Toast.makeText(getApplicationContext(),"从"+number+"开始滑动",Toast.LENGTH_SHORT).show();
            }

            //停止拖动
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
//                Toast.makeText(getApplicationContext(),"滑动到："+number,Toast.LENGTH_SHORT).show();
            }
        });

        switchDeck.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        settings.setPopupSpinnerDeckEnable(isChecked);
                        switchIgnoreDeck.setEnabled(isChecked);
                    }
                }
        );

        switchIgnoreDeck.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        settings.setPopupIgnoreDeckScheme(isChecked);
                    }
                }
        );


        switchAutomaticTranslation.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        settings.setPopupToolbarAutomaticTranslationEnable(isChecked);
                    }
                }
        );

//        switchCopyMarked.setOnCheckedChangeListener(
//                new CompoundButton.OnCheckedChangeListener() {
//                    @Override
//                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
//                        settings.put(Settings.COPY_MARKED_TEXT, isChecked);
//                    }
//                }
//        );

        switchCopyContextMenu.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        settings.put(Settings.WEBVIEW_CONTEXT_MENU_COPY, isChecked);
                    }
                }
        );

        switchSelectAllContextMenu.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        settings.put(Settings.WEBVIEW_CONTEXT_MENU_SELECT_ALL, isChecked);
                    }
                }
        );

        switchRichToPlainContextMenu.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        settings.put(Settings.WEBVIEW_CONTEXT_MENU_RICH_TO_PLAIN, isChecked);
                    }
                }
        );

        switchShareTextContextMenu.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        settings.put(Settings.WEBVIEW_CONTEXT_MENU_SHARE_TEXT, isChecked);
                    }
                }
        );

        switchSymbol.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        settings.setPopupSwitchSymbolSelection(isChecked);
                    }
                }
        );

        switchMergeBoldTags.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        settings.put(Settings.POPUP_SWITCH_MERGE_BOLD_TAGS, isChecked);
                    }
                }
        );

        switchAutoSearch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        settings.put(Settings.POPUP_SWITCH_AUTO_SEARCH, isChecked);
                    }
                }
        );

        textViewClearCache.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            Utils.cleanVideoCacheDir(PopupSettingActivity.this);
                            Toast.makeText(PopupSettingActivity.this, "清除完成", Toast.LENGTH_LONG).show();
                        } catch (IOException e) {
                            Trace.e(null, "Error cleaning cache", e);
                            Toast.makeText(PopupSettingActivity.this, "Error cleaning cache", Toast.LENGTH_LONG).show();
                        }

                    }
                }
        );

        textViewChoosePlans.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        DialogUtil.showSelectingPlansDialog(PopupSettingActivity.this, mPlanList);
                    }
                }
        );
        textViewChooseDecks.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        DialogUtil.showSelectingDecksDialog(PopupSettingActivity.this, mAnkiDroid);
                    }
                }
        );

    }

    @Override
    protected void onResume() {
        super.onResume();
        ActivityUtil.checkAndStartAnkiDroid(this);
    }

    private void initAnkiApi() {
        if (mAnkiDroid == null) {
            mAnkiDroid = new AnkiDroidHelper(this);
        }
        if (!AnkiDroidHelper.isApiAvailable(MyApplication.getContext())) {
            Toast.makeText(this, R.string.api_not_available_message, Toast.LENGTH_LONG).show();
        }

        if (mAnkiDroid.shouldRequestPermission()) {
            mAnkiDroid.requestPermission(this, 0);
        }
    }


    private void loadPlanList() {
        if (mPlanList == null)
            mPlanList = ExternalDatabase.getInstance().getAllPlan();

        //check if outputPlanList is empty
        if (mPlanList.size() == 0) {
            //Toast.makeText(this, , Toast.LENGTH_LONG).show();
            AlertDialog dialog = Utils.showMessage(this, getResources().getString(R.string.toast_no_available_plan));
            dialog.setButton(DialogInterface.BUTTON_POSITIVE, "message", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    PopupSettingActivity.this.finish();
                }
            });
        }
    }

    private void initToolbarButtonsRecycler() {
        List<String> order = settings.getToolbarButtonOrder();
        List<ToolbarButtonItem> items = new ArrayList<>();
        for (String id : order) {
            items.add(new ToolbarButtonItem(id, getButtonLabel(id), hasButtonSwitch(id), getButtonEnabled(id)));
        }

        toolbarButtonAdapter = new ToolbarButtonAdapter(items);
        toolbarButtonsRecycler.setLayoutManager(new LinearLayoutManager(this) {
            @Override
            public boolean canScrollVertically() {
                return false;
            }
            @Override
            public void onMeasure(RecyclerView.Recycler recycler, RecyclerView.State state, int widthSpec, int heightSpec) {
                super.onMeasure(recycler, state, widthSpec,
                        View.MeasureSpec.makeMeasureSpec(Integer.MAX_VALUE >> 2, View.MeasureSpec.AT_MOST));
            }
        });
        toolbarButtonsRecycler.setAdapter(toolbarButtonAdapter);
        toolbarButtonsRecycler.postDelayed(new Runnable() {
            @Override
            public void run() {
                toolbarButtonsRecycler.smoothScrollToPosition(toolbarButtonAdapter.getItemCount() - 1);
            }
        }, 100); // 延迟 100 毫秒

        ItemTouchHelper itemTouchHelper = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean onMove(RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder, RecyclerView.ViewHolder target) {
                int from = viewHolder.getAdapterPosition();
                int to = target.getAdapterPosition();
                toolbarButtonAdapter.onItemMove(from, to);
                return true;
            }

            @Override
            public void onSwiped(RecyclerView.ViewHolder viewHolder, int direction) {}

            @Override
            public boolean isLongPressDragEnabled() { return true; }

            @Override
            public void onSelectedChanged(RecyclerView.ViewHolder viewHolder, int actionState) {
                if (actionState == ItemTouchHelper.ACTION_STATE_IDLE) {
                    List<String> newOrder = new ArrayList<>();
                    for (ToolbarButtonItem item : toolbarButtonAdapter.getItems()) {
                        newOrder.add(item.getId());
                    }
                    settings.setToolbarButtonOrder(newOrder);
                }
                super.onSelectedChanged(viewHolder, actionState);
            }
        });
        itemTouchHelper.attachToRecyclerView(toolbarButtonsRecycler);
    }

    private String getButtonLabel(String id) {
        switch (id) {
            case "footer_scroll_top": return getString(R.string.toolbar_scroll_top);
            case "footer_scroll_bottom": return getString(R.string.switch_popup_add_scroll_bottom);
            case "footer_translate": return getString(R.string.toolbar_translate);
            case "footer_rotate_left": return getString(R.string.toolbar_rotate_left);
            case "footer_rotate_right": return getString(R.string.toolbar_rotate_right);
            case "footer_search": return getString(R.string.switch_popup_add_search);
            case "footer_note": return getString(R.string.switch_popup_add_note);
            case "footer_tag": return getString(R.string.switch_popup_add_tag);
            case "send_aianki": return getString(R.string.toolbar_ai_annotate);
            case "footer_copy": return getString(R.string.switch_popup_add_copy);
            case "footer_share": return getString(R.string.toolbar_share);
        }
        return id;
    }

    private boolean hasButtonSwitch(String id) {
        return id.equals("footer_scroll_bottom") ||
               id.equals("footer_search") ||
               id.equals("footer_note") ||
               id.equals("footer_tag") ||
               id.equals("footer_copy") ||
               id.equals("footer_rotate_left") ||
               id.equals("footer_rotate_right") ||
               id.equals("send_aianki") ||
               id.equals("footer_share");
    }

    private boolean getButtonEnabled(String id) {
        switch (id) {
            case "footer_scroll_bottom": return settings.get(Settings.POPUP_SWITCH_SCROLL_BOTTOM, false);
            case "footer_search": return settings.getPopupToolbarSearchEnable();
            case "footer_note": return settings.getPopupToolbarNoteEnable();
            case "footer_tag": return settings.getPopupToolbarTagEnable();
            case "footer_copy": return settings.get(Settings.POPUP_SWITCH_COPY, false);
            case "footer_rotate_left": return settings.getPopupToolbarRotateLeftEnable();
            case "footer_rotate_right": return settings.getPopupToolbarRotateRightEnable();
            case "send_aianki": return settings.getPopupToolbarAIAnnotateEnable();
            case "footer_share": return settings.getPopupToolbarShareEnable();
        }
        return true;
    }

    private void updateButtonSetting(String id, boolean enabled) {
        switch (id) {
            case "footer_scroll_bottom": settings.put(Settings.POPUP_SWITCH_SCROLL_BOTTOM, enabled); break;
            case "footer_search": settings.setPopupToolbarSearchEnable(enabled); break;
            case "footer_note": settings.setPopupToolbarNoteEnable(enabled); break;
            case "footer_tag": settings.setPopupToolbarTagEnable(enabled); break;
            case "footer_copy": settings.put(Settings.POPUP_SWITCH_COPY, enabled); break;
            case "footer_rotate_left": settings.setPopupToolbarRotateLeftEnable(enabled); break;
            case "footer_rotate_right": settings.setPopupToolbarRotateRightEnable(enabled); break;
            case "send_aianki": settings.setPopupToolbarAIAnnotateEnable(enabled); break;
            case "footer_share": settings.setPopupToolbarShareEnable(enabled); break;
        }
    }

    private class ToolbarButtonAdapter extends RecyclerView.Adapter<ToolbarButtonAdapter.ViewHolder> {
        private List<ToolbarButtonItem> items;

        ToolbarButtonAdapter(List<ToolbarButtonItem> items) {
            this.items = items;
        }

        List<ToolbarButtonItem> getItems() { return items; }

        void onItemMove(int fromPosition, int toPosition) {
            Collections.swap(items, fromPosition, toPosition);
            notifyItemMoved(fromPosition, toPosition);
        }

        @Override
        public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.toolbar_settings_item, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(ViewHolder holder, int position) {
            ToolbarButtonItem item = items.get(position);
            holder.label.setText(item.getLabel());
            if (item.hasSwitch()) {
                holder.buttonSwitch.setVisibility(View.VISIBLE);
                holder.buttonSwitch.setOnCheckedChangeListener(null);
                holder.buttonSwitch.setChecked(item.isEnabled());
                holder.buttonSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    item.setEnabled(isChecked);
                    updateButtonSetting(item.getId(), isChecked);
                });
            } else {
                holder.buttonSwitch.setVisibility(View.GONE);
                holder.buttonSwitch.setOnCheckedChangeListener(null);
            }
        }

        @Override
        public int getItemCount() { return items.size(); }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView label;
            SwitchCompat buttonSwitch;

            ViewHolder(View v) {
                super(v);
                label = v.findViewById(R.id.button_label);
                buttonSwitch = v.findViewById(R.id.button_switch);
            }
        }
    }

    private void setStatusBarColor() {
        int statusBarColor = 0;
        if (Build.VERSION.SDK_INT >= 21) {
            statusBarColor = getWindow().getStatusBarColor();
        }
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(statusBarColor);
        }
    }
}