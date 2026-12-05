package com.mmjang.ankihelper.data.dict;

import android.content.Context;
import android.text.TextUtils;
import android.widget.ListAdapter;

import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.dict.mdict.MdictInformation;
import com.mmjang.ankihelper.data.dict.mdict.MdictManager;
import com.mmjang.ankihelper.util.Constant;
import com.mmjang.ankihelper.util.Utils;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class MultiMdx implements IDictionary {

    private Context mContext;
    private ExternalDatabase mDb;
    private List<Integer> mMemberDictIds = new ArrayList<>();
    private int mLanguageType = DictLanguageType.ALL;
    private int mSpinnerLang = 0; // 对话框语言筛选值，0=全部语言→使用mLanguageType
    private MultiMdxConfig mConfig = null;
    /** 缓存的 member Mdict 实例，查询时创建、导出时复用。与 Mdict 保持同一实例模式。 */
    private Map<Integer, com.cy.mdict.Mdict> mMemberMdictCache = new HashMap<>();

    private static final String DICT_NAME = "MultiMdx";
    private static final String DICT_INTRO = "数据来自 MDX 词典";
    private static final String[] EXP_ELE_LIST = new String[]{
            Constant.DICT_FIELD_KEYWORD,
            Constant.MDX_ADD_TAG + Constant.DICT_FIELD_DEFINITION  // "+释义"
    };
    private String[] mExportElements = null;
    private String mAudioUrl = "";

    public MultiMdx(Context context) {
        mContext = context;
        mDb = ExternalDatabase.getInstance();
    }

    public void initFromConfig(MultiMdxConfig config) {
        mConfig = config;
        mExportElements = config.getCustomFields().split(MdictManager.SPLIT_TAG);
        mMemberDictIds = new ArrayList<>(config.getMemberDictIds());
        updateLanguageType();
    }

    public MultiMdxConfig getMConfig() {
        return mConfig;
    }

    public void setMemberDictIds(List<Integer> ids) {
        mMemberDictIds = ids;
        updateLanguageType();
    }

    public List<Integer> getMemberDictIds() {
        return mMemberDictIds;
    }

    private void updateLanguageType() {
        Set<Integer> langs = new HashSet<>();
        for (int id : mMemberDictIds) {
            MdictInformation info = mDb.getMdictInfoById(id);
            if (info != null) {
                langs.add(info.getDictLang());
            }
        }
        mLanguageType = langs.size() == 1 ? langs.iterator().next() : DictLanguageType.ALL;
    }

    @Override
    public String getDictionaryName() {
        return mConfig != null ? mConfig.getName() : DICT_NAME;
    }

    @Override
    public int getLanguageType() {
        return mSpinnerLang != 0 ? mSpinnerLang : mLanguageType;
    }

    public void setSpinnerLang(int spinnerLang) {
        mSpinnerLang = spinnerLang;
    }

    public int getSpinnerLang() {
        return mSpinnerLang;
    }

    @Override
    public String getAudioUrl() {
        return mAudioUrl;
    }

    @Override
    public boolean isExistAudioUrl() {
        return false;
    }

    @Override
    public boolean setAudioUrl(String audioUrl) {
        mAudioUrl = audioUrl;
        return true;
    }

    @Override
    public String getIntroduction() {
        if (mConfig != null && !TextUtils.isEmpty(mConfig.getDictIntro())) {
            return mConfig.getDictIntro();
        }
        return DICT_INTRO;

    }

    @Override
    public String[] getExportElementsList() {
        String[] base = mExportElements != null ? mExportElements : EXP_ELE_LIST;
        String[] result = Arrays.copyOf(base, base.length);
        return result;
    }

    /**
     * 获取缓存的 member Mdict 实例，供 PopupActivity 导出时复用（与 Mdict 同一实例模式）。
     */
    public com.cy.mdict.Mdict getMemberMdictInstance(int dictId) {
        return mMemberMdictCache.get(dictId);
    }

    @Override
    public List<Definition> wordLookup(String key) {
        key = Utils.keyCleanup(key);
        List<Definition> re = new ArrayList<>();
        for (int id : mMemberDictIds) {
            if (mSpinnerLang != 0 && !langMatches(id, mSpinnerLang)) continue;
            MdictInformation info = mDb.getMdictInfoById(id);
            if (info == null) continue;
            String dictPath = info.getDictName();
            File file = new File(dictPath);
            if (!file.exists()) continue;
            try {
                String cssUrl = new File(info.getDictCss()).exists() ? info.getDictCss() : "";
                String jsUrl = new File(info.getDictJs()).exists() ? info.getDictJs() : "";
                com.cy.mdict.Mdict mdx = new com.cy.mdict.Mdict(dictPath, cssUrl, jsUrl);
                mMemberMdictCache.put(id, mdx);

                // 使用共享引擎进行语言感知的词形展开查询
                List<Definition> memberResults = new ArrayList<>();
                MdxQueryEngine.queryWithFormsStream(key, mdx, info, mContext,
                    raw -> memberResults.add(buildDefinition(raw, mdx, cssUrl, jsUrl)),
                    () -> {}
                );
                re.addAll(memberResults);
            } catch (IOException e) {
                // skip problematic member dict
            }
        }
        return re;
    }

    @Override
    public void wordLookupStream(String key, Consumer<Definition> onResult, Runnable onComplete) {
        key = Utils.keyCleanup(key);
        int total = mMemberDictIds.size();
        if (total == 0) {
            onComplete.run();
            return;
        }
        final int[] remaining = {total};
        for (int id : mMemberDictIds) {
            if (mSpinnerLang != 0 && !langMatches(id, mSpinnerLang)) {
                if (--remaining[0] <= 0) onComplete.run();
                continue;
            }
            MdictInformation info = mDb.getMdictInfoById(id);
            if (info == null) {
                if (--remaining[0] <= 0) onComplete.run();
                continue;
            }
            String dictPath = info.getDictName();
            File file = new File(dictPath);
            if (!file.exists()) {
                if (--remaining[0] <= 0) onComplete.run();
                continue;
            }
            try {
                String cssUrl = new File(info.getDictCss()).exists() ? info.getDictCss() : "";
                String jsUrl = new File(info.getDictJs()).exists() ? info.getDictJs() : "";
                com.cy.mdict.Mdict mdx = new com.cy.mdict.Mdict(dictPath, cssUrl, jsUrl);
                mMemberMdictCache.put(id, mdx);

                MdxQueryEngine.queryWithFormsStream(key, mdx, info, mContext,
                    raw -> onResult.accept(buildDefinition(raw, mdx, cssUrl, jsUrl)),
                    () -> { if (--remaining[0] <= 0) onComplete.run(); }
                );
            } catch (IOException e) {
                if (--remaining[0] <= 0) onComplete.run();
            }
        }
    }

    /**
     * 使用 MultiMdx 自身的自定义字段构造 Definition。
     * 逻辑与 Mdict.fromResultsToDefinition() 一致，区别在于使用本词典的字段 schema。
     */
    private Definition buildDefinition(String[] result, com.cy.mdict.Mdict mdx,
                                       String cssUrl, String jsUrl) {
        String[] fields = getExportElementsList();
        LinkedHashMap<String, String> eleMap = new LinkedHashMap<>();
        for (String field : fields) {
            if (field.equals(Constant.DICT_FIELD_KEYWORD))
                eleMap.put(Constant.DICT_FIELD_KEYWORD, result[0]);
            else if (field.contains(Constant.MDX_ADD_TAG))
                eleMap.put(field, result[1]);
            else
                eleMap.put(field, "");
        }

        // add custom CSS/JS as link/script tags
        StringBuilder headExtra = new StringBuilder();
        String cssFileName = "";
        String jsFileName = "";
        if (!TextUtils.isEmpty(cssUrl)) {
            cssFileName = cssUrl.substring(cssUrl.lastIndexOf(File.separator) + 1);
            headExtra.append("<link rel=\"stylesheet\" href=\"").append(cssFileName)
                    .append("\" type=\"text/css\">");
        }
        if (!TextUtils.isEmpty(jsUrl)) {
            jsFileName = jsUrl.substring(jsUrl.lastIndexOf(File.separator) + 1);
            headExtra.append("<script src=\"").append(jsFileName).append("\"></script>");
        }

        String contentClean = result[1].replaceAll("(?i)<\\/?body[^>]*>", "");
        String displayedHtml =
                "<html><head>" +
                        "<meta charset=\"" + mdx.getEncoding() + "\">" +
                        headExtra +
                        "<style>" +
                        "*{-webkit-user-select:text;user-select:text;}" +
                        "img{max-width:100%;height:auto;}" +
                        "a:active, a:hover, a:visited{" +
                        "    -webkit-tap-highlight-color: rgba(255, 255, 255, 0);" +
                        "}</style>" +
                        "</head><body>" +
                        contentClean +
                        "</body></html>";

        String audioFileName = Utils.getSpecificFileName(result[0]);
        Definition.ResInformation resInfor = new Definition.ResInformation(
                "", "", "",
                audioFileName, Constant.MP3_SUFFIX, "",
                cssUrl, cssFileName,
                jsUrl, jsFileName
        );
        return new Definition(eleMap, displayedHtml, resInfor);
    }

    private boolean langMatches(int dictId, int langFilter) {
        MdictInformation info = mDb.getMdictInfoById(dictId);
        return info != null && (info.getDictLang() & langFilter) != 0;
    }

    @Override
    public ListAdapter getAutoCompleteAdapter(Context context, int layout) {
        return null;
    }
}
