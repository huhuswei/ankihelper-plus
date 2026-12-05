package com.qizhuo.framework.base;

import android.content.Context;
import android.view.View;

/**
 * 失血/死亡中断测验的桥接器。
 *
 * 框架层（模拟器）不知道 AnkiHelper 如何出题，因此由 App 模块在启动前注册一个
 * {@link QuizViewProvider}；当模拟器检测到失血(1)/死亡(2)时，框架调用 provider
 * 生成测验视图并弹窗展示，游戏保持暂停。答对后通过 {@link QuizCallback} 回血/复活并恢复。
 */
public class ReviveQuizBridge {

    /** 测验结果回调（都在 UI 线程）。 */
    public interface QuizCallback {
        /** 测验通过：回血/复活并恢复游戏。 */
        void onQuizSuccess();

        /** 放弃游戏：退出模拟器。 */
        void onQuizExit();
    }

    /** 由 App 模块实现，负责生成测验视图。 */
    public interface QuizViewProvider {
        /**
         * 创建测验视图。
         *
         * @param context 上下文
         * @param event   1=失血 2=死亡
         * @param callback 结果回调
         */
        View createQuizView(Context context, int event, QuizCallback callback);
    }

    private static QuizViewProvider sProvider;

    public static void setQuizViewProvider(QuizViewProvider provider) {
        sProvider = provider;
    }

    public static QuizViewProvider getQuizViewProvider() {
        return sProvider;
    }
}
