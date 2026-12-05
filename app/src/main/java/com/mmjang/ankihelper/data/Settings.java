package com.mmjang.ankihelper.data;

/**
 * Created by liao on 2017/4/13.
 */

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.os.Environment;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.data.ai.AIServerConfig;
import com.mmjang.ankihelper.data.ai.PromptConfig;
import com.mmjang.ankihelper.data.history.HistoryActionConfig;
import com.mmjang.ankihelper.data.history.HistoryPreviewBlockConfig;
import com.mmjang.ankihelper.data.history.HistoryPreviewGroup;
import com.mmjang.ankihelper.data.dict.DictLanguageType;
import com.mmjang.ankihelper.ui.floating.assist.ScreenUtil;
import com.mmjang.ankihelper.util.Constant;
import com.mmjang.ankihelper.util.Trace;
import com.mmjang.ankihelper.util.ViewUtil;

import java.io.File;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 单例，getInstance()得到实例
 */
public class Settings {

    public static final String TOAST_POSITION_INDEX = "toast_position_index";
    private static Settings settings = null;

    private final static String PREFER_NAME = "settings";    //应用设置名称
    private final static String MODEL_ID = "model_id";       //应用设置项 模版id
    private final static String DECK_ID = "deck_id";         //应用设置项 牌组id
    private final static String DEFAULT_MODEL_ID = "default_model_id"; //默认模版id，如果此选项存在，则已写入配套模版
    private final static String FIELDS_MAP = "fields_map";   //字段映射
    private final static String MONITE_CLIPBOARD_Q = "show_clipboard_notification_q";   //是否监听剪切板
    private final static String AUTO_CANCEL_POPUP_Q = "auto_cancel_popup";              //点加号后是否退出
    private final static String DEFAULT_PLAN = "default_plan";
    private final static String LAST_SELECTED_PLAN = "last_selected_plan";
    private final static String DEFAULT_TAG = "default_tag";
    private final static String SET_AS_DEFAULT_TAG = "set_as_default_tag";
    private final static String LAST_PRONOUNCE_LANGUAGE = "last_pronounce_language";
    private final static String LEFT_HAND_MODE_Q = "left_hand_mode_q";
    private final static String EXCLUDE_FROM_RECENTS = "exclude_from_recents";
    private final static String PINK_THEME_Q = "pink_theme_q";
    private final static String OLD_DATA_MIGRATED = "old_data_migrated";
    private final static String SHOW_CONTENT_ALREADY_READ = "show_content_already_read";
    private final static String FIRST_TIME_RUNNING_READER = "first_time_running_reader";

    public final static String USER_YOUDAO_APP_ID = "user_youdao_app_id";
    public final static String USER_YOUDAO_APP_KEY = "user_youdao_app_key";

    private final static String USER_DEEPLX_APP_URL = "user_deeplx_app_url";
    private final static String USER_DEEPL_APP_SECRET_KEY = "user_deepl_app_secret_key";
    private final static String USER_CAIYUN_APP_SECRET_KEY = "user_caiyun_app_secret_key";

    private final static String USER_MICROSOFT_APP_ID = "user_microsoft_translate_app_id";

    private final static String USER_BAIDUFANYI_APP_ID = "user_baidu_fanyi_app_id";
    private final static String USER_BAIDUFANYI_APP_KEY = "user_baidu_fanyi_app_key";

    private final static String LOCATORS_STRING = "locators_string";

    private final static String MULTIMDX_CONFIGS = "multimdx_configs";

    private  final static String OCR_TESSERACT_TRAINEDDATA_CHECKBOX_MAP = "ocr_tess_checker_lang_traineddata";
    private final static  String OCR_MLKIT_CHECKED_INDEX = "ocr_mlkit_checked_index";
    public final static String OCR_AUTOMATIC_RECOGNITION = "ocr_automatic_recognition";
    public final static String OCR_MATHPIX_ID = "ocr_mathpix_id";
    public final static String OCR_MATHPIX_KEY = "ocr_mathpix_key";
    public final static  String OCR_MATHPIX_CHECKED_INDEX = "ocr_mathpix_checked_index";

    public final static String FORMAT_TEXT_ENABLE = "format_text_enable";
    private final static String TRANSLATOR_CHECKED_INDEX = "translator_checked_index";

    private final static String ORC_SELECTED_LANG = "orc_selected_lang";

    private final static String FLOAT_BALL_ENABLE = "float_ball_enable";

    public final static String COPY_MARKED_TEXT = "copy_marked_text";

    public final static String WEBVIEW_CONTEXT_MENU_COPY = "popup_webview_context_menu_copy";
    public final static String WEBVIEW_CONTEXT_MENU_SELECT_ALL = "popup_webview_context_menu_select_all";
    public final static String WEBVIEW_CONTEXT_MENU_RICH_TO_PLAIN = "popup_webview_context_menu_add_plain";
    public final static String WEBVIEW_CONTEXT_MENU_SHARE_TEXT = "popup_webview_context_menu_share_text";
    public final static String POPUP_SWITCH_AUTO_SEARCH = "popup_switch_auto_search";
    public final static String POPUP_SWITCH_SCROLL_BOTTOM = "popup_switch_scroll_bottom";

    public final static String POPUP_SWITCH_COPY = "popup_switch_copy";

    private final static String TOOLBAR_BUTTON_ORDER = "toolbar_button_order";

    public final static String CAPTURE_RESULT_EDIT_MODE = "capture_result_mode";

    public final static String NOTE_MODE = "note_mode";
    public final static String DARK_MODE_INDEX = "dark_modea_index";

    public final static String THEME_COLOR_INDEX = "theme_color_index";
    public final static String THEME_CUSTOM_PRIMARY_COLOR = "theme_custom_primary_color";

    private final static String CLEAR_SEARCHED_ENABLE =  "clear_searched_enable";

    private final static String POPUP_TOOLBAR_AUTOMATIC_TRANSLATION_ENABLE = "pop_toolbar_automatic_translation_enable";

    private final static String POPUP_TOOLBAR_SEARCH_ENABLE = "popup_toolbar_search_enable";

    private final static String POPUP_TOOLBAR_NOTE_ENABLE = "popup_toolbar_note_enable";

    private final static String POPUP_TOOLBAR_TAG_ENABLE = "popup_toolbar_tag_enable";

    private final static String POPUP_TOOLBAR_ROTATE_LEFT_ENABLE = "popup_toolbar_rotate_left_enable";

    private final static String POPUP_TOOLBAR_ROTATE_RIGHT_ENABLE = "popup_toolbar_rotate_right_enable";

    private final static String POPUP_TOOLBAR_SHARE_ENABLE = "popup_toolbar_share_enable";

    /** 旧键名保留，兼容用户已有的工具栏显示状态。 */
    private final static String POPUP_TOOLBAR_AIANNOTATE_ENABLE = "popup_toolbar_aianki_enable";

    /** 弹窗底部「AI 标注」开关的当前状态。 */
    private final static String POPUP_AI_ANNOTATION_ENABLE = "popup_ai_annotation_enable";

    public static final String FLOATING_BUTTON_POSITION = "floating_button_position";

    public static final String FLOATING_SNIP_SEARCH_SWITCH = "floating_snip_search_switch";
    public static final String FLOATING_SIDELINE_SIZE = "floating_sideline_size";
    public static final String FLOATING_BUTTON_PIN_POSITION_ENABLE = "floating_button_pin_position_enable";
    public static final String FlOATING_BUTTON_AUTO_SIDE = "floating_button_auto_side";
    public static final String FLOATING_HALF_HIDE_ENABLE = "floating_half_hide_enable";
    public static final String FLOATING_HALF_HIDE_PERCENT = "floating_half_hide_percent";
    public static final String FLOATING_EDGE_REBOUND_ENABLE = "floating_edge_rebound_enable";
    private  final static String POPUP_TEXT_SIZE= "popup_text_size";
    private final static String FLOATING_BUTTON_ALPHA = "floating_button_alpha";
    private final static String FLOATING_BUTTON_SIZE = "floating_button_size";
    public final static String FLOATING_HOVERING_MILLISECOND = "floating_hovering_millisecond";
    private  final static String POPUP_SWITCH_SYMBOL_SELECTION = "popup_switch_symbol_selection";
    public final static String POPUP_SWITCH_MERGE_BOLD_TAGS = "popup_switch_merge_bold_tags";
    private final static String POPUP_SPINNER_DECK_ENABLE = "popup_spinner_deck_enable";

    private final static String POPUP_IGNORE_DECK_SCHEME = "popup_ignore_deck_scheme";

    private final static String LAST_MODEL_ID = "last_model_id";       //应用设置项 模版id

    private final static String FILE_PICKER_HISTORY_PATH = "file_picker_history_path";
    private final static String LAST_MDICT_IMPORT_DIR = "last_mdict_import_dir";

    public final static String ACTION_CLICK = "action_click";
    public final static String ACTION_LONGCLICK = "action_longclick";
    public final static String SCREENSHOT_NAME = "screenshot_name";
    private static final String DECK_SELECTED = "deck_selected";
    private static final String PLAN_SELECTED = "plan_selected";

    private static final String MODELS_MAP = "models_map";

    private static final String ANKIDROID_MEDIA_DIRECTORY = "ankidroid_media_directory";

    public static final String ORIENTATION_PORTRAIT = "orientation_portrait";

    public static final String POPUP_DISPLAY_STATE = "popup_display_state";

    public static final String PREF_SELECTED_APP_PACKAGE_NAME = "pref_selected_app_package_name";
    public static final String ACTION_TRANSLATE_CONTEXT_SENTENCE = "action_translate_context_sentence";
    public static final String ACCESSIBILITY_PACKE_NAMES = "accessibility_package_name";
    public static final String  PRONOUNCE_SPEED = "pronounce_speed";
    private SharedPreferences sp;
    private SharedPreferences.Editor editor;


    private Settings(Context context) {
        sp = context.getSharedPreferences(PREFER_NAME, Context.MODE_PRIVATE);
        editor = sp.edit();
    }

    /**
     * 获得单例
     *
     * @return
     */
    public static Settings getInstance(Context context) {
        if (settings == null) {
            settings = new Settings(context);
        }
        return settings;
    }

    public SharedPreferences getSharedPreferences() {
        return sp;
    }
    /*************/

    Long getModelId() {
        return sp.getLong(MODEL_ID, 0);
    }

    void setModelId(Long modelId) {
        editor.putLong(MODEL_ID, modelId);
        editor.commit();
    }

    /**************/

    Long getDeckId() {
        return sp.getLong(DECK_ID, 0);
    }

    void setDeckId(Long deckId) {
        editor.putLong(DECK_ID, deckId);
        editor.commit();
    }

    /**************/

    Long getDefaultModelId() {
        return sp.getLong(DEFAULT_MODEL_ID, 0);
    }

    void setDefaultModelId(Long defaultModelId) {
        editor.putLong(DEFAULT_MODEL_ID, defaultModelId);
        editor.commit();
    }

    /**************/

    String getFieldsMap() {
        return sp.getString(FIELDS_MAP, "");
    }

    void setFieldsMap(String filedsMap) {
        editor.putString(FIELDS_MAP, filedsMap);
        editor.commit();
    }

    /**************/

    public boolean getMoniteClipboardQ() {
        return sp.getBoolean(MONITE_CLIPBOARD_Q, false);
    }

    public void setMoniteClipboardQ(boolean moniteClipboardQ) {
        editor.putBoolean(MONITE_CLIPBOARD_Q, moniteClipboardQ);
        editor.commit();
    }

    /**************/

    public boolean getAutoCancelPopupQ() {
        return sp.getBoolean(AUTO_CANCEL_POPUP_Q, false);
    }

    public void setAutoCancelPopupQ(boolean autoCancelPopupQ) {
        editor.putBoolean(AUTO_CANCEL_POPUP_Q, autoCancelPopupQ);
        editor.commit();
    }

    /**************/
    public String getDefaultPlan() {
        return sp.getString(DEFAULT_PLAN, "");
    }

    public void setDefaultPlan(String defaultPlan) {
        editor.putString(DEFAULT_PLAN, defaultPlan);
        editor.commit();
    }

    /******************/

    public String getLastSelectedPlan() {
        return sp.getString(LAST_SELECTED_PLAN, "");
    }

    public void setLastSelectedPlan(String lastSelectedPlan) {
        editor.putString(LAST_SELECTED_PLAN, lastSelectedPlan);
        editor.commit();
    }

    /*****************/
    public String getDefaulTag() {
        return sp.getString(DEFAULT_TAG, "");
    }

    public void setDefaultTag(String defaultTag) {
        editor.putString(DEFAULT_TAG, defaultTag);
        editor.commit();
    }

    /****************/
    public boolean getSetAsDefaultTag() {
        return sp.getBoolean(SET_AS_DEFAULT_TAG, false);
    }

    public void setSetAsDefaultTag(boolean setAsDefaultTag) {
        editor.putBoolean(SET_AS_DEFAULT_TAG, setAsDefaultTag);
        editor.commit();
    }

    public boolean getLeftHandModeQ() {
        return sp.getBoolean(LEFT_HAND_MODE_Q, false);
    }

    public void setLeftHandModeQ(boolean leftHandModeQ) {
        editor.putBoolean(LEFT_HAND_MODE_Q, leftHandModeQ);
        editor.commit();
    }

    public boolean getExcludeFromRecents() {
        return sp.getBoolean(EXCLUDE_FROM_RECENTS, false);
    }

    public void setExcludeFromRecents(boolean exclude) {
        editor.putBoolean(EXCLUDE_FROM_RECENTS, exclude);
        editor.commit();
    }

    public boolean getPinkThemeQ() {
        return sp.getBoolean(PINK_THEME_Q, false);
    }

    public void setPinkThemeQ(boolean pinkThemeQ) {
        editor.putBoolean(PINK_THEME_Q, pinkThemeQ);
        editor.commit();
    }

    public int getCustomPrimaryColor() {
        return sp.getInt(THEME_CUSTOM_PRIMARY_COLOR, 0xFF227D51);
    }

    public void setCustomPrimaryColor(int color) {
        editor.putInt(THEME_CUSTOM_PRIMARY_COLOR, color);
        editor.commit();
    }

    public boolean getOldDataMigrated() {
        return sp.getBoolean(OLD_DATA_MIGRATED, false);
    }

    public void setOldDataMigrated(boolean oldDataMigrated) {
        editor.putBoolean(OLD_DATA_MIGRATED, oldDataMigrated);
        editor.commit();
    }

    public boolean getShowContentAlreadyRead() {
        return sp.getBoolean(SHOW_CONTENT_ALREADY_READ, false);
    }

    public void setShowContentAlreadyRead(boolean showContentAlreadyRead) {
        editor.putBoolean(SHOW_CONTENT_ALREADY_READ, showContentAlreadyRead);
        editor.commit();
    }

    public boolean getFirstTimeRunningReader() {
        return sp.getBoolean(FIRST_TIME_RUNNING_READER, true);
    }

    public void setFirstTimeRunningReader(boolean firstTimeRunningReader) {
        editor.putBoolean(FIRST_TIME_RUNNING_READER, firstTimeRunningReader);
        editor.commit();
    }

    public int getPopupFontSize() {
        return sp.getInt(POPUP_TEXT_SIZE, 14);
    }

    public void setPopupTextSize(int size) {
        editor.putInt(POPUP_TEXT_SIZE, size);
        editor.commit();
    }

    public int getFloatingButtonAlpha() {
        return sp.getInt(FLOATING_BUTTON_ALPHA, 100);
    }

    public void setFloatingButtonAlpha(int size) {
        editor.putInt(FLOATING_BUTTON_ALPHA, size);
        editor.commit();
    }

    public int getFloatingButtonSize() {
        return sp.getInt(FLOATING_BUTTON_SIZE, ViewUtil.dp2px(60));
    }

    public void setFloatingButtonSize(int size) {
        editor.putInt(FLOATING_BUTTON_SIZE, size);
        editor.commit();
    }

    public boolean getFloatingHalfHideEnable() {
        return sp.getBoolean(FLOATING_HALF_HIDE_ENABLE, false);
    }

    public void setFloatingHalfHideEnable(boolean enable) {
        editor.putBoolean(FLOATING_HALF_HIDE_ENABLE, enable);
        editor.commit();
    }

    /** 隐藏比例，0 表示全显，90 表示几乎全隐。 */
    public int getFloatingHalfHidePercent() {
        return sp.getInt(FLOATING_HALF_HIDE_PERCENT, 50);
    }

    public void setFloatingHalfHidePercent(int percent) {
        editor.putInt(FLOATING_HALF_HIDE_PERCENT, Math.max(0, Math.min(90, percent)));
        editor.commit();
    }

    public boolean getFloatingEdgeReboundEnable() {
        return sp.getBoolean(FLOATING_EDGE_REBOUND_ENABLE, true);
    }

    public void setFloatingEdgeReboundEnable(boolean enable) {
        editor.putBoolean(FLOATING_EDGE_REBOUND_ENABLE, enable);
        editor.commit();
    }

    public boolean getFloatBallEnable() {
        return sp.getBoolean(FLOAT_BALL_ENABLE, false);
    }

    public void setFloatBallEnable(boolean status) {
        editor.putBoolean(FLOAT_BALL_ENABLE, status);
        editor.commit();
    }

    public boolean getClearSearchedEnable() {
        return sp.getBoolean(CLEAR_SEARCHED_ENABLE, false);
    }

    public void setClearSearchedEnable(boolean status) {
        editor.putBoolean(CLEAR_SEARCHED_ENABLE, status);
        editor.commit();
    }

    public boolean getPopupSwitchSymbolSelection() {
        return sp.getBoolean(POPUP_SWITCH_SYMBOL_SELECTION, false);
    }


    public void setPopupSwitchSymbolSelection(boolean status) {
        editor.putBoolean(POPUP_SWITCH_SYMBOL_SELECTION, status);
        editor.commit();
    }

    public boolean getPopupToolbarAutomaticTranslationEnable() {
        return sp.getBoolean(POPUP_TOOLBAR_AUTOMATIC_TRANSLATION_ENABLE, false);
    }

    public void setPopupToolbarAutomaticTranslationEnable(boolean status) {
        editor.putBoolean(POPUP_TOOLBAR_AUTOMATIC_TRANSLATION_ENABLE, status);
        editor.commit();
    }

    public boolean getPopupToolbarSearchEnable() {
        return sp.getBoolean(POPUP_TOOLBAR_SEARCH_ENABLE, true);
    }

    public void setPopupToolbarSearchEnable(boolean status) {
        editor.putBoolean(POPUP_TOOLBAR_SEARCH_ENABLE, status);
        editor.commit();
    }

    public boolean getPopupToolbarNoteEnable() {
        return sp.getBoolean(POPUP_TOOLBAR_NOTE_ENABLE, true);
    }

    public void setPopupToolbarNoteEnable(boolean status) {
        editor.putBoolean(POPUP_TOOLBAR_NOTE_ENABLE, status);
        editor.commit();
    }

    public boolean getPopupToolbarTagEnable() {
        return sp.getBoolean(POPUP_TOOLBAR_TAG_ENABLE, true);
    }

    public void setPopupToolbarTagEnable(boolean status) {
        editor.putBoolean(POPUP_TOOLBAR_TAG_ENABLE, status);
        editor.commit();
    }

    public boolean getPopupToolbarRotateLeftEnable() {
        return sp.getBoolean(POPUP_TOOLBAR_ROTATE_LEFT_ENABLE, true);
    }

    public void setPopupToolbarRotateLeftEnable(boolean status) {
        editor.putBoolean(POPUP_TOOLBAR_ROTATE_LEFT_ENABLE, status);
        editor.commit();
    }

    public boolean getPopupToolbarRotateRightEnable() {
        return sp.getBoolean(POPUP_TOOLBAR_ROTATE_RIGHT_ENABLE, true);
    }

    public void setPopupToolbarRotateRightEnable(boolean status) {
        editor.putBoolean(POPUP_TOOLBAR_ROTATE_RIGHT_ENABLE, status);
        editor.commit();
    }

    public boolean getPopupToolbarShareEnable() {
        return sp.getBoolean(POPUP_TOOLBAR_SHARE_ENABLE, true);
    }

    public void setPopupToolbarShareEnable(boolean status) {
        editor.putBoolean(POPUP_TOOLBAR_SHARE_ENABLE, status);
        editor.commit();
    }

    public boolean getPopupToolbarAIAnnotateEnable() {
        return sp.getBoolean(POPUP_TOOLBAR_AIANNOTATE_ENABLE, true);
    }

    public void setPopupToolbarAIAnnotateEnable(boolean status) {
        editor.putBoolean(POPUP_TOOLBAR_AIANNOTATE_ENABLE, status);
        editor.commit();
    }

    /** 弹窗底部「AI 标注」按钮是否处于高亮（开启）状态。 */
    public boolean getPopupAiAnnotationEnable() {
        return sp.getBoolean(POPUP_AI_ANNOTATION_ENABLE, false);
    }

    public void setPopupAiAnnotationEnable(boolean status) {
        editor.putBoolean(POPUP_AI_ANNOTATION_ENABLE, status);
        editor.commit();
    }

    public void setFloatingButtonPosition(Point point) {
        // 半隐模式下允许负 x，让悬浮球保持部分隐藏在屏幕边缘
        if(point.x < 1 && !getFloatingHalfHideEnable()) point.x = 1;
        if(get(ORIENTATION_PORTRAIT, true)) {
            editor.putInt(FLOATING_BUTTON_POSITION + "_p_x", point.x);
            editor.putInt(FLOATING_BUTTON_POSITION + "_p_y", point.y);
        } else {
            editor.putInt(FLOATING_BUTTON_POSITION + "_l_x", point.x);
            editor.putInt(FLOATING_BUTTON_POSITION + "_l_y", point.y);
        }
        editor.commit();
    }

    public Point getFloatingButtonPosition() {
        if(get(ORIENTATION_PORTRAIT, true)) {
            return new Point(
                    sp.getInt(FLOATING_BUTTON_POSITION + "_p_x", ScreenUtil.INSTANCE.getScreenWidthPixels(MyApplication.getContext())),
                    sp.getInt(FLOATING_BUTTON_POSITION + "_p_y", ScreenUtil.INSTANCE.getScreenHeightPixels(MyApplication.getContext()) / 2));
        } else {
            return new Point(
                    sp.getInt(FLOATING_BUTTON_POSITION + "_l_x", ScreenUtil.INSTANCE.getScreenWidthPixels(MyApplication.getContext())),
                    sp.getInt(FLOATING_BUTTON_POSITION + "_l_y", ScreenUtil.INSTANCE.getScreenHeightPixels(MyApplication.getContext()) / 2));
        }
    }


    public void setSidelineSize(int[] size) {
        if (size.length == 2) {
            editor.putInt(FLOATING_SIDELINE_SIZE + "_x", size[0]);
            editor.putInt(FLOATING_SIDELINE_SIZE + "_y", size[1]);
            editor.commit();
        }

    }

    public int[] getSidelineSize() {
        int[] size =  {
                sp.getInt(FLOATING_SIDELINE_SIZE + "_x", ViewUtil.dp2px(30f)),
                sp.getInt(FLOATING_SIDELINE_SIZE + "_y", ViewUtil.dp2px(50f))
        };
        return size;
    }

    public boolean getPopupSpinnerDeckEnable() {
        return sp.getBoolean(POPUP_SPINNER_DECK_ENABLE, false);
    }

    public void setPopupSpinnerDeckEnable(boolean status) {
        editor.putBoolean(POPUP_SPINNER_DECK_ENABLE, status);
        editor.commit();
    }

    public boolean getPopupIgnoreDeckScheme() {
        return sp.getBoolean(POPUP_IGNORE_DECK_SCHEME, false);
    }

    public void setPopupIgnoreDeckScheme(boolean status) {
        editor.putBoolean(POPUP_IGNORE_DECK_SCHEME, status);
        editor.commit();
    }

    public Long getLastDeckId() {
        return sp.getLong(LAST_MODEL_ID, -1);
    }

    public void setLastDeckId(Long deckId) {
        editor.putLong(LAST_MODEL_ID, deckId);
        editor.commit();
    }

    public String getUserMicrosoftAppId() {
        return sp.getString(USER_MICROSOFT_APP_ID, "");
    }

    public void setUserMicrosoftAppId(String userMicrosoftAppId) {
        editor.putString(USER_MICROSOFT_APP_ID, userMicrosoftAppId);
        editor.commit();
    }

    public String getUserBaidufanyiAppId() {
        return sp.getString(USER_BAIDUFANYI_APP_ID, "");
    }

    public void setUserBaidufanyiAppId(String userBaidufanyiAppId) {
        editor.putString(USER_BAIDUFANYI_APP_ID, userBaidufanyiAppId);
        editor.commit();
    }

    public String getUserBaidufanyiAppKey() {
        return sp.getString(USER_BAIDUFANYI_APP_KEY, "");
    }

    public void setUserBaidufanyiAppKey(String userBaidufanyiAppKey) {
        editor.putString(USER_BAIDUFANYI_APP_KEY, userBaidufanyiAppKey);
        editor.commit();
    }

    public int getLastPronounceLanguage() {
        return sp.getInt(LAST_PRONOUNCE_LANGUAGE, 0);//PronounceManager.LANGUAGE_ENGLISH_UK_YOUDAO_INDEX);
    }

    public void setLastPronounceLanguage(int lastPronounceLanguageIndex) {
        editor.putInt(LAST_PRONOUNCE_LANGUAGE, lastPronounceLanguageIndex);
        editor.commit();
    }


    public void setRestorePronounceSpinnerIndex(String action, int index, int languageType, boolean isExistAudioUrl, boolean isloadedTTS) {
        String PRONOUNCE_SPINNER_INDEX_NAME =
                String.format("%s_%s_%s_%s",
                        action,
                        DictLanguageType.getLanguageISO3ByLTId(languageType),
                    String.valueOf(isExistAudioUrl),
                    String.valueOf(isloadedTTS));
        editor.putInt(PRONOUNCE_SPINNER_INDEX_NAME, index);
        editor.commit();
//        Trace.e("Settings", String.format("(%d)set %s is %d", languageType, PRONOUNCE_SPINNER_INDEX_NAME, index));
    }

    public int getRestorePronounceSpinnerIndex(String action, int languageType, boolean isExistAudioUrl, boolean isloadedTTS) {
        String PRONOUNCE_SPINNER_INDEX_NAME =
                String.format("%s_%s_%s_%s",
                        action,
                        DictLanguageType.getLanguageISO3ByLTId(languageType),
                        String.valueOf(isExistAudioUrl),
                        String.valueOf(isloadedTTS));
        int index = sp.getInt(PRONOUNCE_SPINNER_INDEX_NAME, -1);
//        Trace.e("Settings", String.format("(%d)get %d from %s", languageType, index, PRONOUNCE_SPINNER_INDEX_NAME));
        return index;
    }

    public int getTranslatorCheckedIndex() {
        return sp.getInt(TRANSLATOR_CHECKED_INDEX, 0);
    }

    public void setTranslatorCheckedIndex(int index) {
        editor.putInt(TRANSLATOR_CHECKED_INDEX, index);
        editor.commit();
    }

    public int getMlKitOcrLangCheckedIndex() {
        return sp.getInt(OCR_MLKIT_CHECKED_INDEX, 0);
    }

    public void setMlKitOcrCheckedIndex(int index) {
        editor.putInt(OCR_MLKIT_CHECKED_INDEX, index);
        editor.commit();
    }

    public HashMap<String, Boolean> getTesseractOcrTraineddataCheckBoxMap() {
        Gson gson = new Gson();
        Type type= new TypeToken<HashMap<String, Boolean>>(){}.getType();
        String jsonStr = sp.getString(OCR_TESSERACT_TRAINEDDATA_CHECKBOX_MAP, "");
        if(jsonStr.equals("")) {
            return new HashMap<>();
        }
        return gson.fromJson(jsonStr, type);
    }

    public boolean setTesseractOcrTraineddataCheckBoxMap(HashMap<String, Boolean> dictCheckerMap) {
        Gson gson = new Gson();
        String jsonStr = gson.toJson(dictCheckerMap);
        editor.putString(OCR_TESSERACT_TRAINEDDATA_CHECKBOX_MAP, jsonStr);
        editor.commit();
        return true;
    }

    public String getOcrSelectedLang() {
        return sp.getString(ORC_SELECTED_LANG, "");
    }

    public void setOrcSelectedLang(String lang) {
        editor.putString(ORC_SELECTED_LANG, lang);
        editor.commit();
    }

    public String getLocatorsString() {
        return sp.getString(LOCATORS_STRING, "\n");
    }

    public void setLocatorsString(String locatorsString) {
        editor.putString(LOCATORS_STRING, locatorsString);
        editor.commit();
    }

    public String getMultiMdxConfigs() {
        return sp.getString(MULTIMDX_CONFIGS, "");
    }

    public void setMultiMdxConfigs(String configs) {
        editor.putString(MULTIMDX_CONFIGS, configs);
        editor.commit();
    }

    public String getFilePickerHistoryPath() { return sp.getString(FILE_PICKER_HISTORY_PATH, ""); }

    public void setFilePickerHistoryPath(String path) {
        editor.putString(FILE_PICKER_HISTORY_PATH, path);
        editor.commit();
    }

    public String getLastMdictImportDir() { return sp.getString(LAST_MDICT_IMPORT_DIR, ""); }

    public void setLastMdictImportDir(String path) {
        editor.putString(LAST_MDICT_IMPORT_DIR, path);
        editor.commit();
    }

//    //checkd locator
//    public String getLocatorsCheckedString() {
//        return sp.getString(LOCATORS_CHECKED_STRING, "\n");
//    }
//
//    public void setLocatorsCheckedString(String locatorsString) {
//        editor.putString(LOCATORS_CHECKED_STRING, locatorsString);
//        editor.commit();
//    }


    boolean hasKey(String key) {
        return sp.contains(key);
    }

    public String getUserDeepLXAPIURLs() {
        return sp.getString(USER_DEEPLX_APP_URL, "");
    }

    public void setUserDeepLXAPIURLs(String urls) {
        editor.putString(USER_DEEPLX_APP_URL, urls);
        editor.commit();
    }

    public String getUserDeepLAppSecretKey() {
        return sp.getString(USER_DEEPL_APP_SECRET_KEY, "");
    }

    public void setUserDeepLAppSecretKey(String key) {
        editor.putString(USER_DEEPL_APP_SECRET_KEY, key);
        editor.commit();
    }

    public String getUserCaiyunAppSecretKey() {
        return sp.getString(USER_CAIYUN_APP_SECRET_KEY, "");
    }

    public void setUserCaiyunAppSecretKey(String key) {
        editor.putString(USER_CAIYUN_APP_SECRET_KEY, key);
        editor.commit();
    }

    public String getAnkiDroidDir() {
        String dir = sp.getString(
                ANKIDROID_MEDIA_DIRECTORY,
                Environment.getExternalStorageDirectory() +
                        File.separator +
                        Constant.ANKIDROID +
                        File.separator +
                        Constant.ANKIDROID_MEDIA_DIRECTORY +
                        File.separator);
        return dir;
    }

    public void setAnkiDroidDir(String dir) {
        editor.putString(
                ANKIDROID_MEDIA_DIRECTORY,
                dir + (dir.endsWith(File.separator) ? "" : File.separator));
        editor.commit();
    }

    public HashMap<Long, String> getModelsHashMap() {
        Gson gson = new Gson();
        Type type= new TypeToken<HashMap<Long, String>>(){}.getType();
        String jsonStr = sp.getString(MODELS_MAP, "");
        if(jsonStr.equals("")) {
            return new HashMap<>();
        }
        return gson.fromJson(jsonStr, type);
    }

    public boolean setModelsHashMap(HashMap<Long, String> modelsHashMap) {
        Gson gson = new Gson();
        String jsonStr = gson.toJson(modelsHashMap);
        editor.putString(MODELS_MAP, jsonStr);
        editor.commit();
        return true;
    }

    public LinkedHashMap<Long, Boolean> getDeckSelectedLinkedHashMap() {
        Gson gson = new Gson();
        Type type= new TypeToken<LinkedHashMap<Long, Boolean>>(){}.getType();
        String jsonStr = sp.getString(DECK_SELECTED, "");
        if(jsonStr.equals("")) {
            return new LinkedHashMap<>();
        }
        return gson.fromJson(jsonStr, type);
    }

    public boolean setDeckSelectedLinkedHashMap(HashMap<Long, Boolean> deckSelectedLinkedHashMap) {
        Gson gson = new Gson();
        String jsonStr = gson.toJson(deckSelectedLinkedHashMap);
        editor.putString(DECK_SELECTED, jsonStr);
        editor.commit();
        return true;
    }

    public LinkedHashMap<String, Boolean> getPlanSelectedLinkedHashMap() {
        Gson gson = new Gson();
        Type type= new TypeToken<LinkedHashMap<String, Boolean>>(){}.getType();
        String jsonStr = sp.getString(PLAN_SELECTED, "");
        if(jsonStr.equals("")) {
            return new LinkedHashMap<>();
        }
        return gson.fromJson(jsonStr, type);
    }

    public boolean setPlanSelectedLinkedHashMap(HashMap<String, Boolean> planSelectedLinkedHashMap) {
        Gson gson = new Gson();
        String jsonStr = gson.toJson(planSelectedLinkedHashMap);
        editor.putString(PLAN_SELECTED, jsonStr);
        editor.commit();
        return true;
    }

    public List<String> getToolbarButtonOrder() {
        Gson gson = new Gson();
        Type type = new TypeToken<List<String>>(){}.getType();
        String jsonStr = sp.getString(TOOLBAR_BUTTON_ORDER, "");
        if (jsonStr.equals("")) {
            return getDefaultToolbarButtonOrder();
        }
        List<String> order = gson.fromJson(jsonStr, type);
        if (order == null || order.isEmpty()) {
            return getDefaultToolbarButtonOrder();
        }
        return order;
    }

    public boolean setToolbarButtonOrder(List<String> order) {
        Gson gson = new Gson();
        String jsonStr = gson.toJson(order);
        editor.putString(TOOLBAR_BUTTON_ORDER, jsonStr);
        editor.commit();
        return true;
    }

    public static List<String> getDefaultToolbarButtonOrder() {
        return Arrays.asList(
            "footer_scroll_top",
            "footer_scroll_bottom",
            "footer_translate",
            "footer_rotate_left",
            "footer_rotate_right",
            "footer_search",
            "footer_note",
            "footer_tag",
            "send_aianki",
            "footer_copy",
            "footer_share"
        );
    }

    public boolean put(String TAG, String value) {
        editor.putString(TAG, value);
        editor.commit();
        return true;
    }

    public boolean put(String TAG, boolean value) {
        if (TAG == POPUP_DISPLAY_STATE) Trace.i("POPUP_DISPLAY_STATE", "put_" + value);
        editor.putBoolean(TAG, value);
        editor.commit();
        return true;
    }

    public boolean put(String TAG, int value) {
        editor.putInt(TAG, value);
        editor.commit();
        return true;
    }

    public boolean put(String TAG, float value) {
        editor.putFloat(TAG, value);
        editor.commit();
        return true;
    }

    public String get(String TAG, String defaultValue) {
        return sp.getString(TAG, defaultValue);
    }

    public boolean get(String TAG, boolean defaultValue) {
        return sp.getBoolean(TAG, defaultValue);
    }

    public int get(String TAG, int defaultValue) {
        return sp.getInt(TAG, defaultValue);
    }

    public float get(String TAG, float defaultValue) {
        return sp.getFloat(TAG, defaultValue);
    }

    // ==================== AI 词典设置 ====================

    private final static String AI_ENABLE = "ai_enable";
    private final static String AI_AUTO_ENHANCE = "ai_auto_enhance";
    private final static String AI_CACHE_ENABLE = "ai_cache_enable";
    private final static String AI_CACHE_TTL = "ai_cache_ttl";
    private final static String AI_SERVER_CONFIGS = "ai_server_configs";
    private final static String AI_CURRENT_CONFIG_ID = "ai_current_config_id";
    private final static String AI_FIELD_ALIASES = "ai_field_aliases";
    private final static String AI_LOOKUP_SYSTEM_PROMPT = "ai_lookup_system_prompt";
    private final static String AI_ENHANCE_SYSTEM_PROMPT = "ai_enhance_system_prompt";
    private final static String AI_CONTEXTUAL_SYSTEM_PROMPT = "ai_contextual_system_prompt";

    public boolean getAiEnable() {
        return sp.getBoolean(AI_ENABLE, false);
    }

    public void setAiEnable(boolean enable) {
        editor.putBoolean(AI_ENABLE, enable);
        editor.commit();
    }

    public boolean getAiAutoEnhance() {
        return sp.getBoolean(AI_AUTO_ENHANCE, true);
    }

    public void setAiAutoEnhance(boolean enable) {
        editor.putBoolean(AI_AUTO_ENHANCE, enable);
        editor.commit();
    }

    public boolean getAiCacheEnable() {
        return sp.getBoolean(AI_CACHE_ENABLE, true);
    }

    public void setAiCacheEnable(boolean enable) {
        editor.putBoolean(AI_CACHE_ENABLE, enable);
        editor.commit();
    }

    public int getAiCacheTtl() {
        return sp.getInt(AI_CACHE_TTL, 1);
    }

    public void setAiCacheTtl(int days) {
        editor.putInt(AI_CACHE_TTL, days);
        editor.commit();
    }

    public List<AIServerConfig> getAiServerConfigs() {
        Gson gson = new Gson();
        Type type = new TypeToken<List<AIServerConfig>>(){}.getType();
        String jsonStr = sp.getString(AI_SERVER_CONFIGS, "");
        if (jsonStr.equals("")) {
            return new java.util.ArrayList<>();
        }
        return gson.fromJson(jsonStr, type);
    }

    public boolean setAiServerConfigs(List<AIServerConfig> configs) {
        Gson gson = new Gson();
        String jsonStr = gson.toJson(configs);
        editor.putString(AI_SERVER_CONFIGS, jsonStr);
        editor.commit();
        return true;
    }

    public String getAiCurrentConfigId() {
        return sp.getString(AI_CURRENT_CONFIG_ID, "");
    }

    public void setAiCurrentConfigId(String configId) {
        editor.putString(AI_CURRENT_CONFIG_ID, configId);
        editor.commit();
    }

    public String getAiFieldAliases() {
        return sp.getString(AI_FIELD_ALIASES, "");
    }

    public void setAiFieldAliases(String aliasesJson) {
        editor.putString(AI_FIELD_ALIASES, aliasesJson);
        editor.commit();
    }

    private final static String AI_LOOKUP_PROMPTS = "ai_lookup_prompts";
    private final static String AI_ENHANCE_PROMPTS = "ai_enhance_prompts";
    private final static String AI_CURRENT_LOOKUP_PROMPT_ID = "ai_current_lookup_prompt_id";
    private final static String AI_CURRENT_ENHANCE_PROMPT_ID = "ai_current_enhance_prompt_id";

    // ==================== AI Prompts (multiple named configs) ====================

    public List<PromptConfig> getAiLookupPrompts() {
        Gson gson = new Gson();
        Type type = new TypeToken<List<PromptConfig>>(){}.getType();
        String jsonStr = sp.getString(AI_LOOKUP_PROMPTS, "");
        if (jsonStr.equals("")) {
            List<PromptConfig> list = new ArrayList<>();
            // Migrate old single prompt
            String oldPrompt = sp.getString(AI_LOOKUP_SYSTEM_PROMPT, "");
            if (!oldPrompt.isEmpty()) {
                PromptConfig pc = new PromptConfig();
                pc.setName("查词提示词");
                pc.setContent(oldPrompt);
                list.add(pc);
                setAiLookupPrompts(list);
                setAiCurrentLookupPromptId(pc.getId());
            }
            return list;
        }
        List<PromptConfig> list = gson.fromJson(jsonStr, type);
        return list != null ? list : new ArrayList<PromptConfig>();
    }

    public void setAiLookupPrompts(List<PromptConfig> prompts) {
        Gson gson = new Gson();
        String jsonStr = gson.toJson(prompts);
        editor.putString(AI_LOOKUP_PROMPTS, jsonStr);
        editor.commit();
    }

    public List<PromptConfig> getAiEnhancePrompts() {
        Gson gson = new Gson();
        Type type = new TypeToken<List<PromptConfig>>(){}.getType();
        String jsonStr = sp.getString(AI_ENHANCE_PROMPTS, "");
        if (jsonStr.equals("")) {
            List<PromptConfig> list = new ArrayList<>();
            // Migrate old single prompt
            String oldPrompt = sp.getString(AI_ENHANCE_SYSTEM_PROMPT, "");
            if (!oldPrompt.isEmpty()) {
                PromptConfig pc = new PromptConfig();
                pc.setName("增强提示词");
                pc.setContent(oldPrompt);
                list.add(pc);
                setAiEnhancePrompts(list);
                setAiCurrentEnhancePromptId(pc.getId());
            }
            return list;
        }
        List<PromptConfig> list = gson.fromJson(jsonStr, type);
        return list != null ? list : new ArrayList<PromptConfig>();
    }

    public void setAiEnhancePrompts(List<PromptConfig> prompts) {
        Gson gson = new Gson();
        String jsonStr = gson.toJson(prompts);
        editor.putString(AI_ENHANCE_PROMPTS, jsonStr);
        editor.commit();
    }

    public String getAiCurrentLookupPromptId() {
        return sp.getString(AI_CURRENT_LOOKUP_PROMPT_ID, "");
    }

    public void setAiCurrentLookupPromptId(String id) {
        editor.putString(AI_CURRENT_LOOKUP_PROMPT_ID, id);
        editor.commit();
    }

    public String getAiCurrentEnhancePromptId() {
        return sp.getString(AI_CURRENT_ENHANCE_PROMPT_ID, "");
    }

    public void setAiCurrentEnhancePromptId(String id) {
        editor.putString(AI_CURRENT_ENHANCE_PROMPT_ID, id);
        editor.commit();
    }

    // ==================== 自定义 System Prompt (with list fallback) ====================

    public String getAiLookupSystemPrompt() {
        String currentId = getAiCurrentLookupPromptId();
        if (!currentId.isEmpty()) {
            List<PromptConfig> prompts = getAiLookupPrompts();
            for (PromptConfig pc : prompts) {
                if (pc.getId().equals(currentId)) {
                    String content = pc.getContent();
                    if (content != null && !content.isEmpty()) {
                        return content;
                    }
                }
            }
        }
        // Fallback to old key
        String oldPrompt = sp.getString(AI_LOOKUP_SYSTEM_PROMPT, "");
        if (!oldPrompt.isEmpty()) return oldPrompt;
        // Return first prompt content if any
        List<PromptConfig> prompts = getAiLookupPrompts();
        if (!prompts.isEmpty()) {
            return prompts.get(0).getContent();
        }
        return "";
    }

    public void setAiLookupSystemPrompt(String prompt) {
        // Save to active prompt config
        String currentId = getAiCurrentLookupPromptId();
        if (!currentId.isEmpty()) {
            List<PromptConfig> prompts = getAiLookupPrompts();
            for (PromptConfig pc : prompts) {
                if (pc.getId().equals(currentId)) {
                    pc.setContent(prompt);
                    setAiLookupPrompts(prompts);
                    return;
                }
            }
        }
        // Fallback to old key
        editor.putString(AI_LOOKUP_SYSTEM_PROMPT, prompt);
        editor.commit();
    }

    public String getAiEnhanceSystemPrompt() {
        String currentId = getAiCurrentEnhancePromptId();
        if (!currentId.isEmpty()) {
            List<PromptConfig> prompts = getAiEnhancePrompts();
            for (PromptConfig pc : prompts) {
                if (pc.getId().equals(currentId)) {
                    String content = pc.getContent();
                    if (content != null && !content.isEmpty()) {
                        return content;
                    }
                }
            }
        }
        // Fallback to old key
        String oldPrompt = sp.getString(AI_ENHANCE_SYSTEM_PROMPT, "");
        if (!oldPrompt.isEmpty()) return oldPrompt;
        // Return first prompt content if any
        List<PromptConfig> prompts = getAiEnhancePrompts();
        if (!prompts.isEmpty()) {
            return prompts.get(0).getContent();
        }
        return "";
    }

    public void setAiEnhanceSystemPrompt(String prompt) {
        // Save to active prompt config
        String currentId = getAiCurrentEnhancePromptId();
        if (!currentId.isEmpty()) {
            List<PromptConfig> prompts = getAiEnhancePrompts();
            for (PromptConfig pc : prompts) {
                if (pc.getId().equals(currentId)) {
                    pc.setContent(prompt);
                    setAiEnhancePrompts(prompts);
                    return;
                }
            }
        }
        // Fallback to old key
        editor.putString(AI_ENHANCE_SYSTEM_PROMPT, prompt);
        editor.commit();
    }

    // ==================== AI 释义（句中释义）标题/名称/提示词 ====================

    private final static String AI_MEANING_TITLE = "ai_meaning_title";
    private final static String AI_MEANING_NAME = "ai_meaning_name";

    public String getAiMeaningTitle() {
        return sp.getString(AI_MEANING_TITLE, "");
    }

    public void setAiMeaningTitle(String title) {
        editor.putString(AI_MEANING_TITLE, title == null ? "" : title);
        editor.commit();
    }

    public String getAiMeaningName() {
        return sp.getString(AI_MEANING_NAME, "");
    }

    public void setAiMeaningName(String name) {
        editor.putString(AI_MEANING_NAME, name == null ? "" : name);
        editor.commit();
    }

    public String getAiContextualSystemPrompt() {
        return sp.getString(AI_CONTEXTUAL_SYSTEM_PROMPT, "");
    }

    public void setAiContextualSystemPrompt(String prompt) {
        editor.putString(AI_CONTEXTUAL_SYSTEM_PROMPT, prompt == null ? "" : prompt);
        editor.commit();
    }

    // ==================== AI 释义（句中释义）按预览项组独立配置 ====================

    /** 指定预览项组的 AI 释义标题；组内未配置时退回全局设置。 */
    public String getAiMeaningTitle(String groupId) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        if (group != null && group.getAiMeaningTitle() != null
                && !group.getAiMeaningTitle().trim().isEmpty()) {
            return group.getAiMeaningTitle();
        }
        return getAiMeaningTitle();
    }

    /** 设置指定预览项组的 AI 释义标题。 */
    public void setAiMeaningTitle(String groupId, String title) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        if (group != null) {
            group.setAiMeaningTitle(title == null ? "" : title);
            savePreviewGroup(group);
        }
    }

    /** 指定预览项组的 AI 释义按钮名；组内未配置时退回全局设置。 */
    public String getAiMeaningName(String groupId) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        if (group != null && group.getAiMeaningName() != null
                && !group.getAiMeaningName().trim().isEmpty()) {
            return group.getAiMeaningName();
        }
        return getAiMeaningName();
    }

    /** 设置指定预览项组的 AI 释义按钮名。 */
    public void setAiMeaningName(String groupId, String name) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        if (group != null) {
            group.setAiMeaningName(name == null ? "" : name);
            savePreviewGroup(group);
        }
    }

    /** 指定预览项组的 AI 释义提示词；组内未配置时退回全局设置。 */
    public String getAiContextualSystemPrompt(String groupId) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        if (group != null && group.getAiMeaningPrompt() != null
                && !group.getAiMeaningPrompt().trim().isEmpty()) {
            return group.getAiMeaningPrompt();
        }
        return getAiContextualSystemPrompt();
    }

    /** 设置指定预览项组的 AI 释义提示词。 */
    public void setAiContextualSystemPrompt(String groupId, String prompt) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        if (group != null) {
            group.setAiMeaningPrompt(prompt == null ? "" : prompt);
            savePreviewGroup(group);
        }
    }

    // ==================== 历史卡片 AI 文字按钮 ====================

    private final static String HISTORY_ACTION_CONFIGS = "history_action_configs";

    /**
     * 历史卡片底部的 AI 文字按钮配置（默认组）。未配置时返回默认按钮。
     */
    public List<HistoryActionConfig> getHistoryActionConfigs() {
        return getHistoryActionConfigs(HistoryPreviewGroup.DEFAULT_GROUP_ID);
    }

    /** 指定预览项组的 AI 文字按钮配置。 */
    public List<HistoryActionConfig> getHistoryActionConfigs(String groupId) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        return group != null ? group.getActionConfigs() : new ArrayList<HistoryActionConfig>();
    }

    public void setHistoryActionConfigs(List<HistoryActionConfig> configs) {
        setHistoryActionConfigs(HistoryPreviewGroup.DEFAULT_GROUP_ID, configs);
    }

    /** 设置指定预览项组的 AI 文字按钮配置。 */
    public void setHistoryActionConfigs(String groupId, List<HistoryActionConfig> configs) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        if (group != null) {
            group.setActionConfigs(configs);
            savePreviewGroup(group);
        }
    }

    /** 迁移旧全局配置时读取旧的 AI 按钮配置（不经过组逻辑，避免递归）。 */
    private List<HistoryActionConfig> readLegacyActionConfigs() {
        Gson gson = new Gson();
        Type type = new TypeToken<List<HistoryActionConfig>>(){}.getType();
        String jsonStr = sp.getString(HISTORY_ACTION_CONFIGS, "");
        if (jsonStr.isEmpty()) {
            return defaultHistoryActionConfigs();
        }
        List<HistoryActionConfig> list = gson.fromJson(jsonStr, type);
        if (list == null) {
            list = new ArrayList<>();
        }
        // 旧数据迁移：补缺失字段的默认值
        if (!jsonStr.contains("groupBy") || !jsonStr.contains("searchBy")
                || !jsonStr.contains("expanded") || !jsonStr.contains("shareKey")) {
            for (HistoryActionConfig config : list) {
                if (!jsonStr.contains("groupBy")) {
                    config.setGroupBy(true);
                }
                if (!jsonStr.contains("searchBy")) {
                    config.setSearchBy(true);
                }
                if (!jsonStr.contains("expanded")) {
                    config.setExpanded(true);
                }
                if (!jsonStr.contains("shareKey")) {
                    config.setShareKey("");
                }
            }
        }
        return list;
    }

    private static List<HistoryActionConfig> defaultHistoryActionConfigs() {
        List<HistoryActionConfig> list = new ArrayList<>();
        long base = System.currentTimeMillis();
        HistoryActionConfig tag = new HistoryActionConfig(String.valueOf(base),
                "标签", "AI标签", "按百科全书的知识体系对例句内容分类，比如物理学。");
        tag.setGroupBy(true);
        list.add(tag);
        HistoryActionConfig summary = new HistoryActionConfig(String.valueOf(base + 1),
                "总结", "AI总结", "用一两句话总结例句的主要意思。");
        summary.setGroupBy(true);
        list.add(summary);
        return list;
    }

    // ==================== 历史记录分组方式 ====================

    public static final int GROUP_MODE_DATE = 0;
    public static final int GROUP_MODE_WORD = 1;
    public static final int GROUP_MODE_SENTENCE = 2;
    public static final int GROUP_MODE_AI_CONTENT = 4;
    /** 按卡片语言分组（语言由卡片内容检测，例句优先、单词兜底）。 */
    public static final int GROUP_MODE_LANGUAGE = 5;
    /** 按首个字符分组（按单词首字符，字母不区分大小写）。 */
    public static final int GROUP_MODE_CHAR = 6;

    private final static String HISTORY_GROUP_MODE = "history_group_mode";
    private final static String HISTORY_GROUP_AI_BUTTON_ID = "history_group_ai_button_id";
    private final static String HISTORY_GROUP_HIDE_TITLE = "history_group_hide_title";
    private final static String HISTORY_HIDE_DIVIDER = "history_hide_divider";
    private final static String HISTORY_WHISPER_ENABLED = "history_whisper_enabled";
    /** 文本分识别来源（按语言分别记住）：键后缀是语言码。 */
    private final static String HISTORY_TEXT_SCORE_CHOICE = "history_text_score_choice_";

    /** 文本分识别来源：关闭。 */
    public static final String TEXT_SCORE_OFF = "off";
    /** 文本分识别来源：内置 Whisper。 */
    public static final String TEXT_SCORE_WHISPER = "whisper";

    public int getHistoryGroupMode() {
        int mode = sp.getInt(HISTORY_GROUP_MODE, GROUP_MODE_DATE);
        // 已移除「按释义」，旧值 3 归一为按日期
        if (mode != GROUP_MODE_DATE && mode != GROUP_MODE_WORD
                && mode != GROUP_MODE_SENTENCE && mode != GROUP_MODE_AI_CONTENT
                && mode != GROUP_MODE_LANGUAGE && mode != GROUP_MODE_CHAR) {
            return GROUP_MODE_DATE;
        }
        return mode;
    }

    public void setHistoryGroupMode(int mode) {
        editor.putInt(HISTORY_GROUP_MODE, mode);
        editor.commit();
    }

    /** 组内单词排序偏好：0=时间（默认） 1=单词升序 2=单词降序（点击分组标题循环切换）。 */
    private final static String HISTORY_GROUP_WORD_SORT = "history_group_word_sort";

    public int getHistoryGroupWordSort() {
        int s = sp.getInt(HISTORY_GROUP_WORD_SORT, 0);
        return (s == 1 || s == 2) ? s : 0;
    }

    public void setHistoryGroupWordSort(int s) {
        editor.putInt(HISTORY_GROUP_WORD_SORT, s);
        editor.commit();
    }

    /** 是否“全部折叠”分组（工具栏按钮切换；与单组折叠叠加）。 */
    private final static String HISTORY_GROUP_ALL_COLLAPSED = "history_group_all_collapsed";

    public boolean getHistoryGroupsAllCollapsed() {
        return sp.getBoolean(HISTORY_GROUP_ALL_COLLAPSED, false);
    }

    public void setHistoryGroupsAllCollapsed(boolean collapsed) {
        editor.putBoolean(HISTORY_GROUP_ALL_COLLAPSED, collapsed);
        editor.commit();
    }

    public String getHistoryGroupAiButtonId() {
        return sp.getString(HISTORY_GROUP_AI_BUTTON_ID, "");
    }

    public void setHistoryGroupAiButtonId(String id) {
        editor.putString(HISTORY_GROUP_AI_BUTTON_ID, id == null ? "" : id);
        editor.commit();
    }

    /** 是否隐藏分组标题（组头行）；默认隐藏（对应「显示分组标题」开关默认不勾选）。 */
    public boolean getHistoryGroupHideTitle() {
        return sp.getBoolean(HISTORY_GROUP_HIDE_TITLE, true);
    }

    public void setHistoryGroupHideTitle(boolean hide) {
        editor.putBoolean(HISTORY_GROUP_HIDE_TITLE, hide);
        editor.commit();
    }

    /** 是否启用 Whisper 录音文本识别（文本分）；关闭后仅声学音素评分（只支持英语）。 */
    public boolean getHistoryWhisperEnabled() {
        return sp.getBoolean(HISTORY_WHISPER_ENABLED, true);
    }

    public void setHistoryWhisperEnabled(boolean enabled) {
        editor.putBoolean(HISTORY_WHISPER_ENABLED, enabled);
        editor.commit();
    }

    /**
     * 该语言的文本分识别来源：{@link #TEXT_SCORE_OFF} / {@link #TEXT_SCORE_WHISPER}
     * / 已下载的 sherpa 模型 id。未设置过时沿用旧的 Whisper 开关默认值。
     */
    public String getHistoryTextScoreChoice(String lang) {
        String key = HISTORY_TEXT_SCORE_CHOICE + (lang == null ? "" : lang.trim().toLowerCase());
        if (!sp.contains(key)) {
            return getHistoryWhisperEnabled() ? TEXT_SCORE_WHISPER : TEXT_SCORE_OFF;
        }
        return sp.getString(key, TEXT_SCORE_WHISPER);
    }

    public void setHistoryTextScoreChoice(String lang, String choice) {
        String key = HISTORY_TEXT_SCORE_CHOICE + (lang == null ? "" : lang.trim().toLowerCase());
        editor.putString(key, choice);
        editor.commit();
    }

    /**
     * 清除所有指向已下架 sherpa 模型的文本分来源设置（模型被移除时调用）。
     * 未设置过的语言不受影响，之后会按默认值处理。
     */
    public void clearHistoryTextScoreChoices(Set<String> modelIds) {
        if (modelIds == null || modelIds.isEmpty()) {
            return;
        }
        Map<String, ?> values = sp.getAll();
        SharedPreferences.Editor e = sp.edit();
        boolean changed = false;
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            if (entry.getKey().startsWith(HISTORY_TEXT_SCORE_CHOICE)
                    && entry.getValue() instanceof String
                    && modelIds.contains((String) entry.getValue())) {
                e.remove(entry.getKey());
                changed = true;
            }
        }
        if (changed) {
            e.commit();
        }
    }

    /** 是否隐藏历史列表项之间的分割线；默认隐藏（对应「显示分割线」开关默认不勾选）。 */
    public boolean getHistoryHideDivider() {
        return sp.getBoolean(HISTORY_HIDE_DIVIDER, true);
    }

    public void setHistoryHideDivider(boolean hide) {
        editor.putBoolean(HISTORY_HIDE_DIVIDER, hide);
        editor.commit();
    }

    // ==================== 历史搜索范围（最近选择） ====================

    private final static String HISTORY_SEARCH_BASE_SCOPE = "history_search_base_scope";
    private final static String HISTORY_SEARCH_AI_BUTTON_ID = "history_search_ai_button_id";

    /** 最近选择的搜索范围（baseScope；<0 表示按某个 AI 按钮的内容搜索），默认 0=单词。 */
    public int getHistorySearchBaseScope() {
        return sp.getInt(HISTORY_SEARCH_BASE_SCOPE, 0);
    }

    public void setHistorySearchBaseScope(int scope) {
        editor.putInt(HISTORY_SEARCH_BASE_SCOPE, scope);
        editor.commit();
    }

    /** 最近选择的 AI 按钮搜索范围（baseScope<0 时有效）。 */
    public String getHistorySearchAiButtonId() {
        return sp.getString(HISTORY_SEARCH_AI_BUTTON_ID, "");
    }

    public void setHistorySearchAiButtonId(String id) {
        editor.putString(HISTORY_SEARCH_AI_BUTTON_ID, id == null ? "" : id);
        editor.commit();
    }

    // ==================== 历史搜索记录 ====================

    private final static String SEARCH_INPUT_TEXT = "history_search_input_text";
    private final static String SEARCH_HISTORY = "history_search_history";
    private final static String SEARCH_HISTORY_ENABLED = "history_search_enabled";
    private final static String SEARCH_HISTORY_MAX_COUNT = "history_search_max_count";
    private static final int SEARCH_HISTORY_MAX = 100;
    private static final int SEARCH_HISTORY_DEFAULT_COUNT = 6;

    /** 历史页搜索输入框内容：非空时下次进入保留，清空则下次为空。 */
    public String getSearchInputText() {
        return sp.getString(SEARCH_INPUT_TEXT, "");
    }

    public void setSearchInputText(String text) {
        editor.putString(SEARCH_INPUT_TEXT, text == null ? "" : text);
        editor.commit();
    }

    /** 是否启用搜索历史，默认开启。 */
    public boolean getSearchHistoryEnabled() {
        return sp.getBoolean(SEARCH_HISTORY_ENABLED, true);
    }

    public void setSearchHistoryEnabled(boolean enabled) {
        editor.putBoolean(SEARCH_HISTORY_ENABLED, enabled);
        editor.commit();
    }

    /** 搜索历史保留条数，默认 6，限制在 1 ~ 100。 */
    public int getSearchHistoryMaxCount() {
        int v = sp.getInt(SEARCH_HISTORY_MAX_COUNT, SEARCH_HISTORY_DEFAULT_COUNT);
        if (v < 1) {
            return 1;
        }
        if (v > SEARCH_HISTORY_MAX) {
            return SEARCH_HISTORY_MAX;
        }
        return v;
    }

    public void setSearchHistoryMaxCount(int count) {
        int v = count;
        if (v < 1) {
            v = 1;
        }
        if (v > SEARCH_HISTORY_MAX) {
            v = SEARCH_HISTORY_MAX;
        }
        editor.putInt(SEARCH_HISTORY_MAX_COUNT, v);
        editor.commit();
    }

    /** 最近搜索记录（最新在前）；禁用时返回空。 */
    public List<String> getSearchHistory() {
        if (!getSearchHistoryEnabled()) {
            return new ArrayList<>();
        }
        String json = sp.getString(SEARCH_HISTORY, "");
        if (json.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            List<String> list = new Gson().fromJson(json, new TypeToken<List<String>>(){}.getType());
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /** 记录一次搜索（去重，最新在前，最多保留设置条数）；禁用时忽略。 */
    public void addSearchHistory(String text) {
        if (!getSearchHistoryEnabled()) {
            return;
        }
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        String trimmed = text.trim();
        List<String> list = getSearchHistory();
        list.remove(trimmed);
        list.add(0, trimmed);
        int max = getSearchHistoryMaxCount();
        while (list.size() > max) {
            list.remove(list.size() - 1);
        }
        editor.putString(SEARCH_HISTORY, new Gson().toJson(list));
        editor.commit();
    }

    /** 删除一条搜索记录。 */
    public void removeSearchHistory(String text) {
        List<String> list = getSearchHistory();
        if (text != null && list.remove(text)) {
            editor.putString(SEARCH_HISTORY, new Gson().toJson(list));
            editor.commit();
        }
    }

    /** 清空全部搜索记录。 */
    public void clearSearchHistory() {
        editor.remove(SEARCH_HISTORY);
        editor.commit();
    }

    // ==================== 历史留存率波形 ====================

    private final static String HISTORY_RETENTION_WAVE = "history_retention_wave";
    private final static String HISTORY_WAVE_HIDE_LINE = "history_wave_hide_line";
    private final static String HISTORY_WAVE_SHOW_REFERENCE = "history_wave_show_reference";
    private final static String HISTORY_WAVE_SHOW_FILL = "history_wave_show_fill";

    public static final int RETENTION_WAVE_ANALOG = 0;
    public static final int RETENTION_WAVE_DIGITAL = 1;
    public static final int RETENTION_WAVE_NONE = 2;

    /** 历史列表项背景的留存率波形类型。 */
    public int getHistoryRetentionWave() {
        int v = sp.getInt(HISTORY_RETENTION_WAVE, RETENTION_WAVE_ANALOG);
        if (v < RETENTION_WAVE_ANALOG || v > RETENTION_WAVE_NONE) {
            return RETENTION_WAVE_ANALOG;
        }
        return v;
    }

    public void setHistoryRetentionWave(int wave) {
        if (wave < RETENTION_WAVE_ANALOG || wave > RETENTION_WAVE_NONE) {
            wave = RETENTION_WAVE_ANALOG;
        }
        editor.putInt(HISTORY_RETENTION_WAVE, wave);
        editor.commit();
    }

    /** 是否隐藏波形线条（模拟的曲线、数字的竖线/横线），只保留填充区域。 */
    public boolean getHistoryWaveHideLine() {
        return sp.getBoolean(HISTORY_WAVE_HIDE_LINE, false);
    }

    public void setHistoryWaveHideLine(boolean hide) {
        editor.putBoolean(HISTORY_WAVE_HIDE_LINE, hide);
        editor.commit();
    }

    /** 是否显示上次留存率参考线（红色那条），默认显示。 */
    public boolean getHistoryWaveShowReference() {
        return sp.getBoolean(HISTORY_WAVE_SHOW_REFERENCE, true);
    }

    public void setHistoryWaveShowReference(boolean show) {
        editor.putBoolean(HISTORY_WAVE_SHOW_REFERENCE, show);
        editor.commit();
    }

    /** 是否显示当前记忆填充（曲线下方区域），默认显示。 */
    public boolean getHistoryWaveShowFill() {
        return sp.getBoolean(HISTORY_WAVE_SHOW_FILL, true);
    }

    public void setHistoryWaveShowFill(boolean show) {
        editor.putBoolean(HISTORY_WAVE_SHOW_FILL, show);
        editor.commit();
    }

    // ==================== 历史卡片例句可点击词下划线样式 ====================

    private final static String HISTORY_LINK_UNDERLINE_STYLE = "history_link_underline_style";
    /** 下划线样式：波浪线。 */
    public static final int LINK_UNDERLINE_WAVY = 0;
    /** 下划线样式：直线。 */
    public static final int LINK_UNDERLINE_STRAIGHT = 1;

    /** 例句可点击词的下划线样式，默认波浪线（墨水屏下颜色区分失效，需线条提示）。 */
    public int getHistoryLinkUnderlineStyle() {
        int style = sp.getInt(HISTORY_LINK_UNDERLINE_STYLE, LINK_UNDERLINE_WAVY);
        // 兼容旧数据：仅保留波浪线/直线，其余归为波浪线
        if (style != LINK_UNDERLINE_STRAIGHT) {
            style = LINK_UNDERLINE_WAVY;
        }
        return style;
    }

    public void setHistoryLinkUnderlineStyle(int style) {
        editor.putInt(HISTORY_LINK_UNDERLINE_STYLE, style);
        editor.commit();
    }

    // ==================== 历史卡片自动朗读 ====================

    private final static String HISTORY_AUTO_READ_WORD = "history_auto_read_word";
    private final static String HISTORY_AUTO_READ_WORD_COUNT = "history_auto_read_word_count";
    private final static String HISTORY_AUTO_READ_SENTENCE = "history_auto_read_sentence";
    private final static String HISTORY_AUTO_READ_SENTENCE_COUNT = "history_auto_read_sentence_count";

    /** 显示历史卡片时是否自动朗读单词（默认开，读 1 次）。 */
    public boolean getHistoryAutoReadWord() {
        return sp.getBoolean(HISTORY_AUTO_READ_WORD, true);
    }

    public void setHistoryAutoReadWord(boolean enable) {
        editor.putBoolean(HISTORY_AUTO_READ_WORD, enable);
        editor.commit();
    }

    /** 自动朗读单词次数，最少 1。 */
    public int getHistoryAutoReadWordCount() {
        return Math.max(1, sp.getInt(HISTORY_AUTO_READ_WORD_COUNT, 1));
    }

    public void setHistoryAutoReadWordCount(int count) {
        editor.putInt(HISTORY_AUTO_READ_WORD_COUNT, Math.max(1, count));
        editor.commit();
    }

    /** 显示历史卡片时是否自动朗读例句（默认开，读 1 次）。 */
    public boolean getHistoryAutoReadSentence() {
        return sp.getBoolean(HISTORY_AUTO_READ_SENTENCE, true);
    }

    public void setHistoryAutoReadSentence(boolean enable) {
        editor.putBoolean(HISTORY_AUTO_READ_SENTENCE, enable);
        editor.commit();
    }

    /** 自动朗读例句次数，最少 1。 */
    public int getHistoryAutoReadSentenceCount() {
        return Math.max(1, sp.getInt(HISTORY_AUTO_READ_SENTENCE_COUNT, 1));
    }

    public void setHistoryAutoReadSentenceCount(int count) {
        editor.putInt(HISTORY_AUTO_READ_SENTENCE_COUNT, Math.max(1, count));
        editor.commit();
    }

    // ==================== 历史卡片制作牌组 ====================

    private final static String HISTORY_CARD_DECK_ID = "history_card_deck_id";

    /** 上次制作历史卡片时选择的牌组；-1 表示尚未选择。 */
    public long getHistoryCardDeckId() {
        return sp.getLong(HISTORY_CARD_DECK_ID, -1L);
    }

    public void setHistoryCardDeckId(long deckId) {
        editor.putLong(HISTORY_CARD_DECK_ID, deckId);
        editor.commit();
    }

    // ==================== 历史卡片自动划卡 ====================

    private final static String HISTORY_AUTO_SWIPE_ENABLED = "history_auto_swipe_enabled";
    private final static String HISTORY_AUTO_SWIPE_DELAY = "history_auto_swipe_delay";
    private final static String HISTORY_AUTO_SWIPE_LOOP = "history_auto_swipe_loop";
    private final static String HISTORY_AUTO_SWIPE_DIRECTION = "history_auto_swipe_direction";

    /** 是否启用自动划卡（自动朗读完成后延时切换卡片），默认关。 */
    public boolean getHistoryAutoSwipeEnabled() {
        return sp.getBoolean(HISTORY_AUTO_SWIPE_ENABLED, false);
    }

    public void setHistoryAutoSwipeEnabled(boolean enabled) {
        editor.putBoolean(HISTORY_AUTO_SWIPE_ENABLED, enabled);
        editor.commit();
    }

    /** 自动划卡延时秒数，默认 3，范围 1 ~ 60。 */
    public int getHistoryAutoSwipeDelaySeconds() {
        int v = sp.getInt(HISTORY_AUTO_SWIPE_DELAY, 3);
        return Math.max(1, Math.min(60, v));
    }

    public void setHistoryAutoSwipeDelaySeconds(int seconds) {
        editor.putInt(HISTORY_AUTO_SWIPE_DELAY, Math.max(1, Math.min(60, seconds)));
        editor.commit();
    }

    /** 是否循环切换（true 循环，false 顺序到边界停止），默认顺序。 */
    public boolean getHistoryAutoSwipeLoop() {
        return sp.getBoolean(HISTORY_AUTO_SWIPE_LOOP, false);
    }

    public void setHistoryAutoSwipeLoop(boolean loop) {
        editor.putBoolean(HISTORY_AUTO_SWIPE_LOOP, loop);
        editor.commit();
    }

    /** 自动划卡方向："left"=左划(下一页)，"right"=右划(上一页)，默认左划。 */
    public String getHistoryAutoSwipeDirection() {
        return sp.getString(HISTORY_AUTO_SWIPE_DIRECTION, "left");
    }

    public void setHistoryAutoSwipeDirection(String direction) {
        editor.putString(HISTORY_AUTO_SWIPE_DIRECTION,
                "right".equals(direction) ? "right" : "left");
        editor.commit();
    }

    // ==================== 历史卡发音评分 ====================

    private final static String HISTORY_PRONUNCIATION_TARGET = "history_pronunciation_target";
    private final static String HISTORY_PHONETIC_STYLE = "history_phonetic_style";
    /** 历史记录设置里选择的「语言」：发音评分与语音识别模型两区共用。 */
    private final static String HISTORY_MODEL_LANG = "history_model_lang";
    /** 每语言当前音素词典 key 的 Settings 键前缀（+ lang）。 */
    private final static String HISTORY_PHONEME_DICT_PREFIX = "phoneme_dict_key_";
    /** 每语言当前音素打分模型 name 的 Settings 键前缀（+ lang）。 */
    private final static String HISTORY_CTC_MODEL_PREFIX = "history_ctc_model_";
    /** 录音自动停止（检测静音自动结束录音）：单词/例句各自独立。 */
    private final static String HISTORY_RECORD_AUTO_STOP_WORD = "history_record_auto_stop_word";
    private final static String HISTORY_RECORD_AUTO_STOP_SENTENCE = "history_record_auto_stop_sentence";

    /** 发音评分目标："word"=单词，"sentence"=例句，默认单词。 */
    public String getHistoryPronunciationTarget() {
        return sp.getString(HISTORY_PRONUNCIATION_TARGET, "word");
    }

    public void setHistoryPronunciationTarget(String target) {
        editor.putString(HISTORY_PRONUNCIATION_TARGET,
                "sentence".equals(target) ? "sentence" : "word");
        editor.commit();
    }

    /** 单词录音是否自动停止（检测到静音自动结束；默认手动）。 */
    public boolean getHistoryRecordAutoStopWord() {
        return sp.getBoolean(HISTORY_RECORD_AUTO_STOP_WORD, false);
    }

    public void setHistoryRecordAutoStopWord(boolean auto) {
        editor.putBoolean(HISTORY_RECORD_AUTO_STOP_WORD, auto);
        editor.commit();
    }

    /** 例句录音是否自动停止（检测到静音自动结束；默认手动）。 */
    public boolean getHistoryRecordAutoStopSentence() {
        return sp.getBoolean(HISTORY_RECORD_AUTO_STOP_SENTENCE, false);
    }

    public void setHistoryRecordAutoStopSentence(boolean auto) {
        editor.putBoolean(HISTORY_RECORD_AUTO_STOP_SENTENCE, auto);
        editor.commit();
    }

    /** 音素音标风格："us"=美式，"uk"=英式（历史遗留，改用词典选择后不再使用）。 */
    public String getHistoryPhoneticStyle() {
        return sp.getString(HISTORY_PHONETIC_STYLE, "us");
    }

    public void setHistoryPhoneticStyle(String style) {
        editor.putString(HISTORY_PHONETIC_STYLE, "us".equals(style) ? "us" : "uk");
        editor.commit();
    }

    /** 历史记录设置里选择的语言（发音评分 + 语音识别模型共用）；默认 en。 */
    public String getHistoryModelLang() {
        return sp.getString(HISTORY_MODEL_LANG, "en");
    }

    public void setHistoryModelLang(String lang) {
        editor.putString(HISTORY_MODEL_LANG, lang == null ? "" : lang.trim().toLowerCase());
        editor.commit();
    }

    /** 指定语言当前使用的音素词典 key（如 "en_us"）；未选择返回空串。 */
    public String getPhonemeDictKey(String lang) {
        return sp.getString(HISTORY_PHONEME_DICT_PREFIX + lang, "");
    }

    public void setPhonemeDictKey(String lang, String key) {
        editor.putString(HISTORY_PHONEME_DICT_PREFIX + lang, key);
        editor.commit();
    }

    /** 指定语言当前使用的音素打分模型 name（如 "default"/"xlsr"）；默认该语言第一个模型。 */
    public String getPhonemeCtcModel(String lang) {
        return sp.getString(HISTORY_CTC_MODEL_PREFIX + lang, "default");
    }

    public void setPhonemeCtcModel(String lang, String name) {
        editor.putString(HISTORY_CTC_MODEL_PREFIX + lang, name == null ? "" : name);
        editor.commit();
    }

    // ==================== 首次自动获取内容标记 ====================

    private final static String AUTO_FETCHED_KEYS = "history_auto_fetched_keys";

    /** 该卡片的该按钮是否已执行过首次自动获取（无论成败）。 */
    public boolean isAutoFetched(long timestamp, String configId) {
        Set<String> set = sp.getStringSet(AUTO_FETCHED_KEYS, new HashSet<String>());
        return set != null && set.contains(timestamp + "_" + configId);
    }

    /** 记录该卡片的该按钮已执行首次自动获取。 */
    public void markAutoFetched(long timestamp, String configId) {
        Set<String> set = new HashSet<>(sp.getStringSet(AUTO_FETCHED_KEYS, new HashSet<String>()));
        set.add(timestamp + "_" + configId);
        editor.putStringSet(AUTO_FETCHED_KEYS, set);
        editor.commit();
    }

    /** 是否显示波形过渡动画（默认开）。 */
    private final static String HISTORY_WAVE_ANIM_ENABLE = "history_wave_anim_enable";

    public boolean getHistoryWaveAnimEnable() {
        // 默认不勾选：入场动画默认关闭
        return sp.getBoolean(HISTORY_WAVE_ANIM_ENABLE, false);
    }

    public void setHistoryWaveAnimEnable(boolean enable) {
        editor.putBoolean(HISTORY_WAVE_ANIM_ENABLE, enable);
        editor.commit();
    }

    /** 波形过渡动画起点：从上次复习留存率 / 从 0 增长。 */
    private final static String HISTORY_WAVE_ANIM_MODE = "history_wave_anim_mode";
    public static final int WAVE_ANIM_LAST_REVIEW = 0;
    public static final int WAVE_ANIM_ZERO = 1;

    public int getHistoryWaveAnimMode() {
        // 默认「从 0 增长」，保证进入历史时总能看到入场动画
        int v = sp.getInt(HISTORY_WAVE_ANIM_MODE, WAVE_ANIM_ZERO);
        if (v != WAVE_ANIM_LAST_REVIEW && v != WAVE_ANIM_ZERO) {
            return WAVE_ANIM_ZERO;
        }
        return v;
    }

    public void setHistoryWaveAnimMode(int mode) {
        if (mode != WAVE_ANIM_LAST_REVIEW && mode != WAVE_ANIM_ZERO) {
            mode = WAVE_ANIM_LAST_REVIEW;
        }
        editor.putInt(HISTORY_WAVE_ANIM_MODE, mode);
        editor.commit();
    }

    // ==================== 单词测试 ====================

    private final static String QUIZ_MODE = "quiz_mode";
    private final static String QUIZ_QUESTION_COUNT = "quiz_question_count";
    private final static String GAME_ALLOW_ROLLBACK = "game_allow_rollback";
    private final static String GAME_SHOW_MONITOR_VALUES = "game_show_monitor_values";
    public static final int QUIZ_QUESTION_COUNT_MIN = 1;

    /** 单词测试当前选择的测试模式（0=看词选义 1=看义选词 2=例句选义 3=听力默写 4=完形填空）。 */
    public int getQuizMode() {
        return sp.getInt(QUIZ_MODE, 0);
    }

    public void setQuizMode(int mode) {
        editor.putInt(QUIZ_MODE, mode);
        editor.commit();
    }

    /** 每次测试选题个数，最少 {@link #QUIZ_QUESTION_COUNT_MIN}。 */
    public int getQuizQuestionCount() {
        return Math.max(sp.getInt(QUIZ_QUESTION_COUNT, QUIZ_QUESTION_COUNT_MIN),
                QUIZ_QUESTION_COUNT_MIN);
    }

    public void setQuizQuestionCount(int count) {
        editor.putInt(QUIZ_QUESTION_COUNT, Math.max(count, QUIZ_QUESTION_COUNT_MIN));
        editor.commit();
    }

    // ==================== 游戏：允许回滚（全局） ====================

    /** 答对测验后是否打开模拟器时间回溯回滚（全局开关）。 */
    public boolean isGameRollbackEnabled() {
        return sp.getBoolean(GAME_ALLOW_ROLLBACK, false);
    }

    public void setGameRollbackEnabled(boolean enable) {
        editor.putBoolean(GAME_ALLOW_ROLLBACK, enable);
        editor.commit();
    }

    /** 是否在模拟器画面边缘显示监视地址的当前值。 */
    public boolean isShowMonitorValuesEnabled() {
        return sp.getBoolean(GAME_SHOW_MONITOR_VALUES, false);
    }

    public void setShowMonitorValuesEnabled(boolean enable) {
        editor.putBoolean(GAME_SHOW_MONITOR_VALUES, enable);
        editor.commit();
    }

    private final static String QUIZ_AUTO_NEXT = "quiz_auto_next";
    private final static String QUIZ_AUTO_NEXT_DELAY = "quiz_auto_next_delay";
    public static final int QUIZ_AUTO_NEXT_DELAY_MIN = 1;
    public static final int QUIZ_AUTO_NEXT_DELAY_MAX = 30;
    public static final int QUIZ_AUTO_NEXT_DELAY_DEFAULT = 3;

    /** 答题（提交/选择答案）后是否自动进入下一题，默认开启。 */
    public boolean getQuizAutoNext() {
        return sp.getBoolean(QUIZ_AUTO_NEXT, true);
    }

    public void setQuizAutoNext(boolean enable) {
        editor.putBoolean(QUIZ_AUTO_NEXT, enable);
        editor.commit();
    }

    /** 答后自动下一题的等待时间（秒），默认 3 秒。 */
    public int getQuizAutoNextDelaySeconds() {
        int v = sp.getInt(QUIZ_AUTO_NEXT_DELAY, QUIZ_AUTO_NEXT_DELAY_DEFAULT);
        return Math.min(Math.max(v, QUIZ_AUTO_NEXT_DELAY_MIN), QUIZ_AUTO_NEXT_DELAY_MAX);
    }

    public void setQuizAutoNextDelaySeconds(int seconds) {
        editor.putInt(QUIZ_AUTO_NEXT_DELAY,
                Math.min(Math.max(seconds, QUIZ_AUTO_NEXT_DELAY_MIN), QUIZ_AUTO_NEXT_DELAY_MAX));
        editor.commit();
    }

    // ==================== 历史卡片预览项顺序 ====================

    private final static String PREVIEW_ITEM_ORDER = "preview_item_order";

    public static final String PREVIEW_BLOCK_WORD = "word";
    public static final String PREVIEW_BLOCK_SENTENCE = "sentence";
    public static final String PREVIEW_BLOCK_DEFINITION = "definition";
    public static final String PREVIEW_BLOCK_NOTE = "note";
    public static final String PREVIEW_BLOCK_URL = "url";
    /** 旧版「AI按钮」区块标识，迁移时展开为各 AI 按钮配置项。 */
    public static final String PREVIEW_BLOCK_AI = "ai_actions";

    private static final String PREVIEW_CONFIG_PREFIX = "config:";

    /** 是否为 AI 按钮配置项（形如 config:&lt;id&gt;）。 */
    public static boolean isPreviewConfigKey(String key) {
        return key != null && key.startsWith(PREVIEW_CONFIG_PREFIX);
    }

    /** 从配置项 key 取出按钮 id。 */
    public static String previewConfigId(String key) {
        return key == null ? "" : key.substring(PREVIEW_CONFIG_PREFIX.length());
    }

    /** 由按钮 id 生成配置项 key。 */
    public static String previewConfigKey(String id) {
        return PREVIEW_CONFIG_PREFIX + id;
    }

    private static boolean isKnownBlockKey(String key) {
        return PREVIEW_BLOCK_WORD.equals(key) || PREVIEW_BLOCK_SENTENCE.equals(key)
                || PREVIEW_BLOCK_DEFINITION.equals(key) || PREVIEW_BLOCK_NOTE.equals(key)
                || PREVIEW_BLOCK_URL.equals(key);
    }

    private static List<String> allBlockKeys() {
        return new ArrayList<>(Arrays.asList(
                PREVIEW_BLOCK_WORD, PREVIEW_BLOCK_SENTENCE, PREVIEW_BLOCK_DEFINITION,
                PREVIEW_BLOCK_NOTE, PREVIEW_BLOCK_URL));
    }

    /**
     * 预览项顺序（默认组）。
     */
    public List<String> getPreviewItemOrder() {
        return getPreviewItemOrder(HistoryPreviewGroup.DEFAULT_GROUP_ID);
    }

    /** 指定预览项组的预览项顺序。 */
    public List<String> getPreviewItemOrder(String groupId) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        return group != null ? group.getPreviewOrder() : new ArrayList<String>();
    }

    public void setPreviewItemOrder(List<String> order) {
        setPreviewItemOrder(HistoryPreviewGroup.DEFAULT_GROUP_ID, order);
    }

    /** 设置指定预览项组的预览项顺序。 */
    public void setPreviewItemOrder(String groupId, List<String> order) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        if (group != null) {
            group.setPreviewOrder(order);
            savePreviewGroup(group);
        }
    }

    /** 迁移旧全局配置时读取旧的预览项顺序（不经过组逻辑，避免递归）。 */
    private List<String> readLegacyPreviewOrder(List<HistoryActionConfig> configs) {
        List<String> def = defaultPreviewItemOrder(configs);
        String json = sp.getString(PREVIEW_ITEM_ORDER, "");
        if (json.isEmpty()) {
            return def;
        }
        List<String> stored;
        try {
            stored = new Gson().fromJson(json,
                    new TypeToken<List<String>>(){}.getType());
        } catch (Exception e) {
            stored = null;
        }
        if (stored == null || stored.isEmpty()) {
            return def;
        }

        Set<String> configIds = new HashSet<>();
        for (HistoryActionConfig c : configs) {
            configIds.add(c.getId());
        }

        List<String> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String key : stored) {
            if (PREVIEW_BLOCK_AI.equals(key)) {
                // 旧版 AI 区块：展开为当前所有 AI 按钮配置项
                for (HistoryActionConfig c : configs) {
                    String ck = previewConfigKey(c.getId());
                    if (seen.add(ck)) {
                        result.add(ck);
                    }
                }
                seen.add(key);
            } else if (isKnownBlockKey(key)) {
                if (seen.add(key)) {
                    result.add(key);
                }
            } else if (isPreviewConfigKey(key)) {
                String id = previewConfigId(key);
                if (configIds.contains(id) && seen.add(key)) {
                    result.add(key);
                }
            }
        }
        // 补上缺失的区块与配置项
        for (String bk : allBlockKeys()) {
            if (seen.add(bk)) {
                result.add(bk);
            }
        }
        for (HistoryActionConfig c : configs) {
            String ck = previewConfigKey(c.getId());
            if (seen.add(ck)) {
                result.add(ck);
            }
        }
        return result;
    }

    private static List<String> defaultPreviewItemOrder(List<HistoryActionConfig> configs) {
        List<String> list = allBlockKeys();
        if (configs != null) {
            for (HistoryActionConfig c : configs) {
                list.add(previewConfigKey(c.getId()));
            }
        }
        return list;
    }

    // ==================== 预览区块配置（标题/分组/搜索/默认展开/内容布局） ====================

    private final static String PREVIEW_BLOCK_CONFIGS = "preview_block_configs";

    /**
     * 预览区块配置列表（默认组）。
     */
    public List<HistoryPreviewBlockConfig> getPreviewBlockConfigs() {
        return getPreviewBlockConfigs(HistoryPreviewGroup.DEFAULT_GROUP_ID);
    }

    /** 指定预览项组的预览区块配置列表。 */
    public List<HistoryPreviewBlockConfig> getPreviewBlockConfigs(String groupId) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        if (group == null) {
            return defaultPreviewBlockConfigs();
        }
        List<HistoryPreviewBlockConfig> blocks = group.getBlockConfigs();
        if (blocks == null || blocks.isEmpty()) {
            return defaultPreviewBlockConfigs();
        }
        // 按默认顺序合并，缺失的区块补默认值，字段缺失的补默认值
        List<HistoryPreviewBlockConfig> defs = defaultPreviewBlockConfigs();
        List<HistoryPreviewBlockConfig> merged = new ArrayList<>();
        for (HistoryPreviewBlockConfig def : defs) {
            HistoryPreviewBlockConfig actual = findBlockConfig(blocks, def.getBlockKey());
            if (actual == null) {
                merged.add(def);
            } else {
                merged.add(mergeBlockConfig(def, actual));
            }
        }
        return merged;
    }

    public HistoryPreviewBlockConfig getPreviewBlockConfig(String blockKey) {
        return getPreviewBlockConfig(HistoryPreviewGroup.DEFAULT_GROUP_ID, blockKey);
    }

    /** 指定预览项组的某个区块配置。 */
    public HistoryPreviewBlockConfig getPreviewBlockConfig(String groupId, String blockKey) {
        for (HistoryPreviewBlockConfig c : getPreviewBlockConfigs(groupId)) {
            if (blockKey.equals(c.getBlockKey())) {
                return c;
            }
        }
        return null;
    }

    public void setPreviewBlockConfigs(List<HistoryPreviewBlockConfig> configs) {
        setPreviewBlockConfigs(HistoryPreviewGroup.DEFAULT_GROUP_ID, configs);
    }

    /** 设置指定预览项组的预览区块配置列表。 */
    public void setPreviewBlockConfigs(String groupId, List<HistoryPreviewBlockConfig> configs) {
        HistoryPreviewGroup group = getPreviewGroup(groupId);
        if (group != null) {
            group.setBlockConfigs(configs);
            savePreviewGroup(group);
        }
    }

    /** 迁移旧全局配置时读取旧的预览区块配置（不经过组逻辑，避免递归）。 */
    private List<HistoryPreviewBlockConfig> readLegacyBlockConfigs() {
        String json = sp.getString(PREVIEW_BLOCK_CONFIGS, "");
        List<HistoryPreviewBlockConfig> list = null;
        if (!json.isEmpty()) {
            try {
                list = new Gson().fromJson(json,
                        new TypeToken<List<HistoryPreviewBlockConfig>>(){}.getType());
            } catch (Exception e) {
                list = null;
            }
        }
        List<HistoryPreviewBlockConfig> defs = defaultPreviewBlockConfigs();
        if (list == null) {
            return defs;
        }
        // 按默认顺序合并，缺失的区块补默认值，字段缺失的补默认值
        List<HistoryPreviewBlockConfig> merged = new ArrayList<>();
        for (HistoryPreviewBlockConfig def : defs) {
            HistoryPreviewBlockConfig actual = findBlockConfig(list, def.getBlockKey());
            if (actual == null) {
                merged.add(def);
            } else {
                merged.add(mergeBlockConfig(def, actual));
            }
        }
        return merged;
    }

    private static HistoryPreviewBlockConfig findBlockConfig(
            List<HistoryPreviewBlockConfig> list, String blockKey) {
        for (HistoryPreviewBlockConfig c : list) {
            if (c != null && blockKey.equals(c.getBlockKey())) {
                return c;
            }
        }
        return null;
    }

    private static HistoryPreviewBlockConfig mergeBlockConfig(
            HistoryPreviewBlockConfig def, HistoryPreviewBlockConfig actual) {
        HistoryPreviewBlockConfig c = new HistoryPreviewBlockConfig(def.getBlockKey(), def.getTitle());
        c.setGroupBy(actual.isGroupBy());
        c.setSearchBy(actual.isSearchBy());
        c.setExpanded(actual.isExpanded());
        c.setSelectable(actual.isSelectable());
        c.setHideTitleBar(actual.isHideTitleBar());
        c.setShowTitleBarBackground(actual.isShowTitleBarBackground());
        c.setHideDivider(actual.isHideDivider());
        c.setPaddingTop(actual.getPaddingTop());
        c.setPaddingBottom(actual.getPaddingBottom());
        c.setPaddingLeft(actual.getPaddingLeft());
        c.setPaddingRight(actual.getPaddingRight());
        c.setAlign(actual.getAlign() == null ? def.getAlign() : actual.getAlign());
        c.setTitle(actual.getTitle() == null ? def.getTitle() : actual.getTitle());
        c.setSentenceAnalysis(actual.isSentenceAnalysis());
        c.setAutoSearchVideoDict(actual.isAutoSearchVideoDict());
        return c;
    }

    private static List<HistoryPreviewBlockConfig> defaultPreviewBlockConfigs() {
        List<HistoryPreviewBlockConfig> list = new ArrayList<>();
        list.add(new HistoryPreviewBlockConfig(PREVIEW_BLOCK_WORD, ""));
        list.add(new HistoryPreviewBlockConfig(PREVIEW_BLOCK_SENTENCE, ""));
        list.add(new HistoryPreviewBlockConfig(PREVIEW_BLOCK_DEFINITION, ""));
        list.add(new HistoryPreviewBlockConfig(PREVIEW_BLOCK_NOTE, ""));
        list.add(new HistoryPreviewBlockConfig(PREVIEW_BLOCK_URL, ""));
        return list;
    }

    // ==================== 预览项组 ====================

    private final static String PREVIEW_GROUPS = "preview_groups";

    /**
     * 预览项组的解析缓存。
     * <p>
     * {@link #getPreviewGroup(String)} 会被列表渲染逐条调用（按语言分组时每张卡片要解析多次），
     * 每次都跑一遍 Gson 解析整份 JSON 会把列表拖慢到秒级，因此缓存解析结果；
     * 所有写入 {@link #PREVIEW_GROUPS} 的路径都必须调用 {@link #invalidatePreviewGroupsCache()}。
     */
    private volatile List<HistoryPreviewGroup> mPreviewGroupsCache;

    private void invalidatePreviewGroupsCache() {
        mPreviewGroupsCache = null;
    }

    /** 写入预览组 JSON 并让解析缓存失效（所有写路径统一走这里）。 */
    private void writePreviewGroupsJson(String json) {
        editor.putString(PREVIEW_GROUPS, json);
        editor.commit();
        invalidatePreviewGroupsCache();
    }

    /**
     * 确保存在至少一个「默认」预览项组。
     * 首次升级时把旧的全局配置（按钮/顺序/区块）整体迁移进「默认」组。
     */
    public void ensurePreviewGroups() {
        String json = sp.getString(PREVIEW_GROUPS, "");
        if (!json.isEmpty()) {
            return;
        }
        List<HistoryActionConfig> configs = readLegacyActionConfigs();
        HistoryPreviewGroup def = new HistoryPreviewGroup(
                HistoryPreviewGroup.DEFAULT_GROUP_ID,
                "默认",
                readLegacyPreviewOrder(configs),
                configs,
                readLegacyBlockConfigs());
        List<HistoryPreviewGroup> groups = new ArrayList<>();
        groups.add(def);
        writePreviewGroupsJson(new Gson().toJson(groups));
    }

    /** 读取全部预览项组（原始 JSON，不触发 ensure；每次返回新解析的实例，供写入路径修改）。 */
    private List<HistoryPreviewGroup> readPreviewGroupsRaw() {
        String json = sp.getString(PREVIEW_GROUPS, "");
        if (json.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            List<HistoryPreviewGroup> list = new Gson().fromJson(json,
                    new TypeToken<List<HistoryPreviewGroup>>(){}.getType());
            return list != null ? list : new ArrayList<HistoryPreviewGroup>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /** 解析后的预览项组只读快照（带缓存）。 */
    private List<HistoryPreviewGroup> readPreviewGroupsCached() {
        List<HistoryPreviewGroup> cache = mPreviewGroupsCache;
        if (cache != null) {
            return cache;
        }
        cache = readPreviewGroupsRaw();
        mPreviewGroupsCache = cache;
        return cache;
    }

    /** 全部预览项组；未初始化时先迁移旧配置创建「默认」组。返回浅拷贝，避免调用方改动缓存。 */
    public List<HistoryPreviewGroup> getPreviewGroups() {
        ensurePreviewGroups();
        return new ArrayList<>(readPreviewGroupsCached());
    }

    /** 按 id 取预览项组；不存在时回退默认组；默认组也不存在时返回 null（应先 ensure）。 */
    public HistoryPreviewGroup getPreviewGroup(String groupId) {
        ensurePreviewGroups();
        String id = (groupId == null || groupId.isEmpty())
                ? HistoryPreviewGroup.DEFAULT_GROUP_ID : groupId;
        List<HistoryPreviewGroup> groups = readPreviewGroupsCached();
        for (HistoryPreviewGroup g : groups) {
            if (id.equals(g.getId())) {
                return g;
            }
        }
        for (HistoryPreviewGroup g : groups) {
            if (HistoryPreviewGroup.DEFAULT_GROUP_ID.equals(g.getId())) {
                return g;
            }
        }
        return null;
    }

    public HistoryPreviewGroup getDefaultPreviewGroup() {
        return getPreviewGroup(HistoryPreviewGroup.DEFAULT_GROUP_ID);
    }

    /** 保存全部预览项组（用于调整组顺序等）。 */
    public void savePreviewGroups(List<HistoryPreviewGroup> groups) {
        if (groups == null) {
            return;
        }
        writePreviewGroupsJson(new Gson().toJson(groups));
    }

    /** 把按钮配置同步到所有预览项组（含预览项顺序），供「显示在所有组」使用。 */
    public void syncConfigToAllGroups(HistoryActionConfig config) {
        if (config == null || config.getId() == null) {
            return;
        }
        List<HistoryPreviewGroup> groups = getPreviewGroups();
        String key = previewConfigKey(config.getId());
        for (HistoryPreviewGroup group : groups) {
            List<HistoryActionConfig> configs = group.getActionConfigs();
            boolean found = false;
            for (int i = 0; i < configs.size(); i++) {
                if (config.getId().equals(configs.get(i).getId())) {
                    configs.set(i, config);
                    found = true;
                    break;
                }
            }
            if (!found) {
                configs.add(config);
            }
            List<String> order = group.getPreviewOrder();
            if (!order.contains(key)) {
                order.add(key);
            }
            savePreviewGroup(group);
        }
    }

    /** 所有预览项组里是否存在同名按钮（排除 excludeConfigId）。 */
    public boolean hasActionConfigName(String name, String excludeConfigId) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        for (HistoryPreviewGroup group : getPreviewGroups()) {
            for (HistoryActionConfig c : group.getActionConfigs()) {
                if (c.getDisplayName().equals(name)
                        && (excludeConfigId == null || !excludeConfigId.equals(c.getId()))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 从所有预览项组移除某按钮（含预览项顺序）。 */
    public void removeConfigFromAllGroups(String configId) {
        removeConfigFromOtherGroups(configId, null);
    }

    /** 从除 keepGroupId 之外的所有预览项组移除某按钮（含预览项顺序）。keepGroupId 为 null 时移除全部。 */
    public void removeConfigFromOtherGroups(String configId, String keepGroupId) {
        if (configId == null || configId.isEmpty()) {
            return;
        }
        List<HistoryPreviewGroup> groups = getPreviewGroups();
        String key = previewConfigKey(configId);
        for (HistoryPreviewGroup group : groups) {
            if (keepGroupId != null && keepGroupId.equals(group.getId())) {
                continue;
            }
            boolean changed = false;
            List<HistoryActionConfig> configs = group.getActionConfigs();
            for (int i = configs.size() - 1; i >= 0; i--) {
                if (configId.equals(configs.get(i).getId())) {
                    configs.remove(i);
                    changed = true;
                }
            }
            if (orderRemove(group.getPreviewOrder(), key)) {
                changed = true;
            }
            if (changed) {
                savePreviewGroup(group);
            }
        }
    }

    private static boolean orderRemove(List<String> order, String key) {
        return order != null && order.remove(key);
    }

    /** 保存（新增或覆盖）一个预览项组。 */
    public void savePreviewGroup(HistoryPreviewGroup group) {
        if (group == null || group.getId() == null) {
            return;
        }
        List<HistoryPreviewGroup> groups = readPreviewGroupsRaw();
        boolean found = false;
        for (int i = 0; i < groups.size(); i++) {
            if (group.getId().equals(groups.get(i).getId())) {
                groups.set(i, group);
                found = true;
                break;
            }
        }
        if (!found) {
            groups.add(group);
        }
        writePreviewGroupsJson(new Gson().toJson(groups));
    }

    /** 新增一个预览项组：初始复制「默认」组的完整配置，便于基于默认修改。返回新组。 */
    public HistoryPreviewGroup addPreviewGroup(String name) {
        Gson gson = new Gson();
        HistoryPreviewGroup def = getDefaultPreviewGroup();
        HistoryPreviewGroup group = def != null
                ? gson.fromJson(gson.toJson(def), HistoryPreviewGroup.class)
                : new HistoryPreviewGroup();
        group.setId(String.valueOf(System.currentTimeMillis()));
        group.setName(name == null ? "" : name);
        // 为组内按钮分配全新 id，避免新组按钮与默认组按钮共享内容（ai_actions 按按钮 id 存储）；
        // 「显示在所有组」的按钮保留原 id，保证跨组共享同一份内容
        Map<String, String> idMap = new HashMap<>();
        List<HistoryActionConfig> configs = group.getActionConfigs();
        for (int i = 0; i < configs.size(); i++) {
            HistoryActionConfig c = configs.get(i);
            if (c.isAllGroups()) {
                continue;
            }
            String oldId = c.getId();
            String newId = String.valueOf(System.currentTimeMillis()) + "_" + i;
            c.setId(newId);
            idMap.put(oldId, newId);
        }
        List<String> order = group.getPreviewOrder();
        List<String> newOrder = new ArrayList<>(order.size());
        for (String key : order) {
            if (isPreviewConfigKey(key)) {
                String mapped = idMap.get(previewConfigId(key));
                newOrder.add(mapped != null ? previewConfigKey(mapped) : key);
            } else {
                newOrder.add(key);
            }
        }
        group.setPreviewOrder(newOrder);
        savePreviewGroup(group);
        // 新组也纳入所有「显示在所有组」的按钮
        for (HistoryPreviewGroup g : getPreviewGroups()) {
            for (HistoryActionConfig c : g.getActionConfigs()) {
                if (c.isAllGroups()) {
                    syncConfigToAllGroups(c);
                }
            }
        }
        return group;
    }

    /** 删除一个预览项组；「默认」组不可删除。返回是否删除成功。 */
    public boolean deletePreviewGroup(String id) {
        if (HistoryPreviewGroup.DEFAULT_GROUP_ID.equals(id)) {
            return false;
        }
        List<HistoryPreviewGroup> groups = readPreviewGroupsRaw();
        boolean removed = false;
        for (int i = groups.size() - 1; i >= 0; i--) {
            if (id.equals(groups.get(i).getId())) {
                groups.remove(i);
                removed = true;
                break;
            }
        }
        if (removed) {
            writePreviewGroupsJson(new Gson().toJson(groups));
        }
        return removed;
    }

    // ==================== 最近使用的预览项组 ====================

    private final static String PREVIEW_GROUP_RECENT = "preview_group_recent";
    /** 最近使用列表最大长度。 */
    private static final int PREVIEW_GROUP_RECENT_MAX = 3;

    /** 记录一次预览项组使用/切换：把该组移到最近列表头部（去重），供卡片上单击快速切换。 */
    public void recordPreviewGroupUsed(String groupId) {
        if (groupId == null || groupId.isEmpty()) {
            return;
        }
        List<String> recent = getRecentPreviewGroups();
        recent.remove(groupId);
        recent.add(0, groupId);
        while (recent.size() > PREVIEW_GROUP_RECENT_MAX) {
            recent.remove(recent.size() - 1);
        }
        editor.putString(PREVIEW_GROUP_RECENT, new Gson().toJson(recent));
        editor.commit();
    }

    /** 最近使用的预览项组 id 列表（最近在前）；为空时视为仅默认组。 */
    public List<String> getRecentPreviewGroups() {
        String json = sp.getString(PREVIEW_GROUP_RECENT, "");
        if (json.isEmpty()) {
            List<String> def = new ArrayList<>();
            def.add(HistoryPreviewGroup.DEFAULT_GROUP_ID);
            return def;
        }
        try {
            List<String> list = new Gson().fromJson(json,
                    new TypeToken<List<String>>(){}.getType());
            return list != null ? list : new ArrayList<String>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /** 从最近使用列表中找一个不同于当前组的组 id，用于单击快速切换。找不到返回 null。 */
    public String findQuickSwitchGroupId(String current) {
        List<String> recent = getRecentPreviewGroups();
        for (String id : recent) {
            if (id != null && !id.equals(current)) {
                return id;
            }
        }
        return null;
    }

    /**
     * 按语言选择预览项组：在设置了该语言的组中，优先取最近使用的那一个；
     * 多个组设置同一语言时，按最近使用列表从近到远匹配；没有匹配返回 null。
     */
    public HistoryPreviewGroup getPreviewGroupByLanguage(String language) {
        if (language == null || language.isEmpty()) {
            return null;
        }
        List<HistoryPreviewGroup> matched = new ArrayList<>();
        for (HistoryPreviewGroup g : getPreviewGroups()) {
            String lang = g.getLanguage();
            if (lang != null && language.equalsIgnoreCase(lang)) {
                matched.add(g);
            }
        }
        if (matched.isEmpty()) {
            return null;
        }
        for (String recentId : getRecentPreviewGroups()) {
            for (HistoryPreviewGroup g : matched) {
                if (recentId.equals(g.getId())) {
                    return g;
                }
            }
        }
        return matched.get(0);
    }

    // ==================== 自动备份 ====================

    private final static String AUTO_BACKUP_ENABLED = "auto_backup_enabled";
    private final static String AUTO_BACKUP_TREE_URI = "auto_backup_tree_uri";
    private final static String AUTO_BACKUP_KEEP_COUNT = "auto_backup_keep_count";
    private final static String AUTO_BACKUP_NOTIFY_MODE = "auto_backup_notify_mode";
    private final static String AUTO_BACKUP_INTERVAL_VALUE = "auto_backup_interval_value";
    private final static String AUTO_BACKUP_INTERVAL_UNIT = "auto_backup_interval_unit";
    private final static String AUTO_BACKUP_LAST_TIME = "auto_backup_last_time";

    public static final int AUTO_BACKUP_NOTIFY_ALL = 0;        // 成功+失败都提示
    public static final int AUTO_BACKUP_NOTIFY_ERROR_ONLY = 1; // 仅失败提示

    public static final int AUTO_BACKUP_INTERVAL_UNIT_MINUTES = 0;
    public static final int AUTO_BACKUP_INTERVAL_UNIT_HOURS = 1;
    public static final int AUTO_BACKUP_INTERVAL_UNIT_DAYS = 2;

    public boolean isAutoBackupEnabled() {
        return sp.getBoolean(AUTO_BACKUP_ENABLED, false);
    }

    public void setAutoBackupEnabled(boolean enabled) {
        editor.putBoolean(AUTO_BACKUP_ENABLED, enabled);
        editor.commit();
    }

    public String getAutoBackupTreeUri() {
        return sp.getString(AUTO_BACKUP_TREE_URI, "");
    }

    public void setAutoBackupTreeUri(String uri) {
        editor.putString(AUTO_BACKUP_TREE_URI, uri == null ? "" : uri);
        editor.commit();
    }

    /** 自动备份保留的最近份数，最小 1。 */
    public int getAutoBackupKeepCount() {
        int count = sp.getInt(AUTO_BACKUP_KEEP_COUNT, 5);
        return count < 1 ? 1 : count;
    }

    public void setAutoBackupKeepCount(int count) {
        editor.putInt(AUTO_BACKUP_KEEP_COUNT, count < 1 ? 1 : count);
        editor.commit();
    }

    /** 自动备份成功后的提示方式：成功+失败都提示，或仅失败提示。 */
    public int getAutoBackupNotifyMode() {
        return sp.getInt(AUTO_BACKUP_NOTIFY_MODE, AUTO_BACKUP_NOTIFY_ALL);
    }

    public void setAutoBackupNotifyMode(int mode) {
        if (mode != AUTO_BACKUP_NOTIFY_ALL && mode != AUTO_BACKUP_NOTIFY_ERROR_ONLY) {
            mode = AUTO_BACKUP_NOTIFY_ALL;
        }
        editor.putInt(AUTO_BACKUP_NOTIFY_MODE, mode);
        editor.commit();
    }

    /** 自动备份间隔数值，0 表示不限制（每次启动都备份）。 */
    public int getAutoBackupIntervalValue() {
        int value = sp.getInt(AUTO_BACKUP_INTERVAL_VALUE, 0);
        return value < 0 ? 0 : value;
    }

    public void setAutoBackupIntervalValue(int value) {
        editor.putInt(AUTO_BACKUP_INTERVAL_VALUE, value < 0 ? 0 : value);
        editor.commit();
    }

    /** 自动备份间隔单位：分钟/小时/天。 */
    public int getAutoBackupIntervalUnit() {
        int unit = sp.getInt(AUTO_BACKUP_INTERVAL_UNIT, AUTO_BACKUP_INTERVAL_UNIT_DAYS);
        if (unit != AUTO_BACKUP_INTERVAL_UNIT_MINUTES
                && unit != AUTO_BACKUP_INTERVAL_UNIT_HOURS
                && unit != AUTO_BACKUP_INTERVAL_UNIT_DAYS) {
            return AUTO_BACKUP_INTERVAL_UNIT_DAYS;
        }
        return unit;
    }

    public void setAutoBackupIntervalUnit(int unit) {
        if (unit != AUTO_BACKUP_INTERVAL_UNIT_MINUTES
                && unit != AUTO_BACKUP_INTERVAL_UNIT_HOURS
                && unit != AUTO_BACKUP_INTERVAL_UNIT_DAYS) {
            unit = AUTO_BACKUP_INTERVAL_UNIT_DAYS;
        }
        editor.putInt(AUTO_BACKUP_INTERVAL_UNIT, unit);
        editor.commit();
    }

    /** 上次自动备份成功的时间（毫秒时间戳），0 表示从未备份。 */
    public long getAutoBackupLastTime() {
        return sp.getLong(AUTO_BACKUP_LAST_TIME, 0);
    }

    public void setAutoBackupLastTime(long time) {
        editor.putLong(AUTO_BACKUP_LAST_TIME, time);
        editor.commit();
    }

    /** 按当前间隔设置换算成毫秒，间隔为 0 时返回 0（不限制）。 */
    public long getAutoBackupIntervalMillis() {
        int value = getAutoBackupIntervalValue();
        if (value <= 0) {
            return 0;
        }
        long multiplier;
        switch (getAutoBackupIntervalUnit()) {
            case AUTO_BACKUP_INTERVAL_UNIT_MINUTES:
                multiplier = 60 * 1000L;
                break;
            case AUTO_BACKUP_INTERVAL_UNIT_HOURS:
                multiplier = 60 * 60 * 1000L;
                break;
            case AUTO_BACKUP_INTERVAL_UNIT_DAYS:
            default:
                multiplier = 24 * 60 * 60 * 1000L;
                break;
        }
        return value * multiplier;
    }

}