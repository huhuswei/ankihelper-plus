package com.mmjang.ankihelper;

//import android.app.Activity;
//import androidx.appcompat.app.AppCompatActivity;
import android.app.Application;
import android.content.Context;

import androidx.multidex.MultiDexApplication;

import com.jakewharton.threetenabp.AndroidThreeTen;
import com.liulishuo.filedownloader.FileDownloader;
import com.liulishuo.filedownloader.connection.FileDownloadUrlConnection;
import com.mmjang.ankihelper.anki.AnkiDroidHelper;
import com.mmjang.ankihelper.data.ai.AIServiceManager;
import com.mmjang.ankihelper.speech.LangDetector;
import com.mmjang.ankihelper.ui.floating.IUserService;
import com.mmjang.ankihelper.ui.floating.UserService;
import com.mmjang.ankihelper.ui.history.ReviveQuizView;
import com.mmjang.ankihelper.util.DarkModeUtils;
//import com.tencent.bugly.crashreport.CrashReport;

import org.litepal.LitePal;

import okhttp3.OkHttpClient;

/**
 * Created by liao on 2017/4/27.
 */

public class MyApplication extends MultiDexApplication {
    private static Context context;
    private static Application application;
    /** 划词助手：标记弹窗是否在前台（弹窗内不弹划词 Toast）。 */
    public static volatile boolean popupInForeground = false;
    private static AnkiDroidHelper mAnkiDroid;
    private static OkHttpClient okHttpClient;
    private static MyApplication instance;
    private static UserService shizukuService;
    @Override
    public void onCreate() {
        super.onCreate();
        context = getApplicationContext();
        application = this;
        LitePal.initialize(context);
//        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)
        DarkModeUtils.init(this);
//        CrashReport.initCrashReport(getApplicationContext(), "398dc6145b", false);
        AndroidThreeTen.init(this);

        /**
         * just for cache Application's Context, and ':filedownloader' progress will NOT be launched
         * by below code, so please do not worry about performance.
         * @see FileDownloader#init(Context)
         */
        FileDownloader.setupOnApplicationOnCreate(this)
                .connectionCreator(new FileDownloadUrlConnection
                        .Creator(new FileDownloadUrlConnection.Configuration()
                        .connectTimeout(15_000) // set connection timeout.
                        .readTimeout(15_000) // set read timeout.
                ))
                .commit();

        AIServiceManager.getInstance().init(this);

        // 初始化 FC 模拟器框架（原由 NesApplication/BaseApplication 完成）
        com.blankj.utilcode.util.Utils.init(this);
        com.qizhuo.framework.gamedata.dao.DbManager.init(this, "gamename");
        com.qizhuo.framework.base.EmulatorHolder.setEmulatorClass(com.qizhuo.fcnes.NesEmulator.class);
        // 注册 FC 模拟器失血/死亡中断测验视图提供者
        ReviveQuizView.register();

        // 初始化内嵌 B站 播放/字幕模块（buvid3、登录 cookie、面板布局存储等）
        com.bilibili.pure.BilibiliApp.INSTANCE.init(this);
        // B站模块不是 AppCompatActivity，收不到 AppCompatDelegate 的暗黑设置，注入宿主的判定
        com.bilibili.pure.BilibiliApp.INSTANCE.setDarkThemeResolver(
                () -> DarkModeUtils.isDarkMode(getApplicationContext()));
        // 跟读面板「加入词典」直接执行视频词典的整理 / 归档页的完全删除
        com.bilibili.pure.ui.player.VideoDictionaryHost.INSTANCE.install(
                new com.mmjang.ankihelper.data.subtitle.VideoDictionaryAutomationImpl());

        // 清理已下架的 sherpa 模型（如 English zipformer chunk-16）及其残留选择
        com.mmjang.ankihelper.data.ai.asr.sherpa.SherpaModelManager.INSTANCE.cleanupRemovedModels(this);

        // 注册 sherpa-onnx 离线识别引擎（JNI 不可用时自动跳过，不影响其它功能）
        com.mmjang.ankihelper.data.ai.asr.sherpa.SherpaAsrEngine.INSTANCE.register();


        // 后台预热文本语言识别模型（FastText lid.176），避免首次使用卡顿
        LangDetector.warmUp();
    }

    public static Context getContext() {
        return context;
    }

    public static Application getApplication(){
        return application;
    }

    public static AnkiDroidHelper getAnkiDroid() {
        if (mAnkiDroid == null) {
            mAnkiDroid = new AnkiDroidHelper(getApplication());
        }
        return mAnkiDroid;
    }

//    private static void getAnkiDroidPermission(AppCompatActivity activity) {
//
//    }

    public static OkHttpClient getOkHttpClient(){
        if(okHttpClient == null){
            okHttpClient = new OkHttpClient();
        }
        return okHttpClient;
    }

    public static UserService getShizukuService() {
        if(shizukuService == null) {
            shizukuService = new UserService();
        }
        return shizukuService;
    }

    public static MyApplication getInstance() {
        return instance;
    }

    public static void initRunningAndroid() {

    }

}
