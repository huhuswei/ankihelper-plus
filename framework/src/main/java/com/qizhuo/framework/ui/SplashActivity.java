package com.qizhuo.framework.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

import com.qizhuo.framework.R;


/**
 * 简化后的启动页：仅延迟跳转到游戏库页（已移除广告/权限逻辑）。
 */
public class SplashActivity extends Activity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            Intent intent = new Intent();
            intent.setAction(getString(R.string.action_gallery_page));
            startActivity(intent);
            finish();
        }, 3000L);
    }
}
