package com.viclab.ocr.mathpix;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.TypedArray;
import android.os.Build;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.Nullable;

import com.viclab.ocr.R;
import com.x5.template.Chunk;
import com.x5.template.Theme;
import com.x5.template.providers.AndroidTemplates;

import org.apache.commons.text.StringEscapeUtils;

/**
 * @ProjectName: VICOCR
 * @Package: com.viclab.ocr.mathpix
 * @ClassName: MathxView
 * @Description: java类作用描述
 * @Author: ss
 * @CreateDate: 2022/10/4 9:53 PM
 * @UpdateUser: 更新者
 * @UpdateDate: 2022/10/4 9:53 PM
 * @UpdateRemark: 更新说明
 * @Version: 1.0
 */

public class MathxView extends WebView {

    private String TAG = "MathxView";
    private String mText = "";
    private String mConfig;
    private int mEngine;

    public MathxView(Context context) {
        this(context, null);
        init(context, null);
    }

    public MathxView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context, attrs);
    }

    public MathxView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context, attrs);
    }


    @SuppressLint("SetJavaScriptEnabled")
    private void init(Context context, AttributeSet attrs) {

        this.getSettings().setJavaScriptEnabled(true);
        this.getSettings().setLoadWithOverviewMode(true);
        this.getSettings().setCacheMode(WebSettings.LOAD_NO_CACHE);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT)
            setLayerType(View.LAYER_TYPE_HARDWARE, null);
        else
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);

        if (attrs != null) {
            TypedArray math = context.obtainStyledAttributes(attrs, R.styleable.MathxView);

            if (math.hasValue(R.styleable.MathxView_text))
                setText(math.getString(R.styleable.MathxView_text));
            if (math.hasValue(R.styleable.MathxView_engine))
                setEngine(math.getInt(R.styleable.MathxView_text, 0));

            math.recycle();
        }

        Object webViewClient = new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                view.loadUrl("javascript:MathJax.Hub.Queue(['Typeset',MathJax.Hub]);");
            }
        };

        update();
    }

    @Nullable
    public final String getText() {
        return this.mText;
    }

    public final void setText(@Nullable String text) {
        this.mText = text;
        Log.i("text", text);
        update();
    }

    private void update() {
        loadDataWithBaseURL(
                "file:///android_asset/",
                String.format("<html lang=\"en\">\n" +
                        "<head>\n" +
                        "<script>" +
                        "MathJax = {" +
                        "tex: {inlineMath: [['$', '$'], ['\\\\(', '\\\\)']]}, " +
                        "svg: {fontCache: 'global'}, " +
                        "chtml: {scale: %s,}};" +
                        "</script>" +
                        "<script type=\"text/javascript\" async src=\"mathjax/tex-chtml.js\">\n" +
                        "</script>\n" +
                        "</head>\n" +
                        "<body>\n" +
                        "<script>\n" +
                        "var s = \" %s \";" +
                        "document.body.style.color = \"%s\";" +
                        "document.write(s);\n" +
                        "</script>\n" +
                        "</body>\n" +
                        "</html>", "1", StringEscapeUtils.escapeJava(this.getText()), "#000000"),
                "text/html", "UTF-8", null
        );
    }

    private Chunk getChunk() {
        String TEMPLATE_KATEX = "katex";
        String TEMPLATE_MATHJAX = "mathjax";
        String template = TEMPLATE_KATEX;
        AndroidTemplates loader = new AndroidTemplates(getContext());
        switch (mEngine) {
            case Engine.KATEX: template = TEMPLATE_KATEX; break;
            case Engine.MATHJAX: template = TEMPLATE_MATHJAX; break;
        }

        return new Theme(loader).makeChunk(template);
    }

//    public void setText(String text) {
//        mText = text;
//        Chunk chunk = getChunk();
//
//        String TAG_FORMULA = "formula";
//        String TAG_CONFIG = "config";
//        String TAG_TEXT_SCALE = "text_scale";
//        String TAG_TEXT_COLOR = "text_color";
//
//        chunk.set(TAG_FORMULA, mText);
//        chunk.set(TAG_CONFIG, mConfig);
//        chunk.set(TAG_TEXT_SCALE, 1);
//        chunk.set(TAG_TEXT_COLOR, "#000000");
//        this.loadDataWithBaseURL("file:///android_asset/", chunk.toString(), "text/html", "utf-8", "about:blank");
//    }
//
//    public String getText() {
//        return mText;
//    }

    /**
     * Tweak the configuration of MathJax.
     * The `config` string is a call statement for MathJax.Hub.Config().
     * For example, to enable auto line breaking, you can call:
     * config.("MathJax.Hub.Config({
     *      CommonHTML: { linebreaks: { automatic: true } },
     *      "HTML-CSS": { linebreaks: { automatic: true } },
     *      SVG: { linebreaks: { automatic: true } }
     *  });");
     *
     * This method should be call BEFORE setText() and AFTER setEngine().
     * PLEASE PAY ATTENTION THAT THIS METHOD IS FOR MATHJAX ONLY.
     * @param config
     */
    public void config(String config) {
        if (mEngine == Engine.MATHJAX) {
            this.mConfig = config;
        }
    }

    /**
     * Set the js engine used for rendering the formulas.
     * @param engine must be one of the constants in class Engine
     *
     * This method should be call BEFORE setText().
     */
    public void setEngine(int engine) {
        switch (engine) {
            case Engine.KATEX: {
                mEngine = Engine.KATEX;
                break;
            }
            case Engine.MATHJAX: {
                mEngine = Engine.MATHJAX;
                break;
            }
            default: mEngine = Engine.KATEX;
        }
    }

    public static class Engine {
        final public static int KATEX = 0;
        final public static int MATHJAX = 1;
    }


    /*this method will return the latex into inline*/
    public static String inLine(String text) {
        return String.format("\\( %s \\)", text);
    }

    /*this method will return the latex into display form*/
    public static String display(String text) {
        return String.format("$$ %s $$", text);
    }

}