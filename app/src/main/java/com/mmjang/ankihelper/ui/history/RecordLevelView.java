package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

/**
 * 跟读录音电平动画：一条线在中间随音量起伏波动（类似欧路词典跟读动画）。
 * 录音时替代用户波形显示，声音大则波幅大，静音时接近一条直线。
 */
public class RecordLevelView extends View {

    private final Paint mWavePaint = new Paint();
    private final Paint mBasePaint = new Paint();
    private float mLevel = 0f;
    private float mSmoothed = 0f;
    private float mPhase = 0f;

    public RecordLevelView(Context context) {
        super(context);
        init();
    }

    public RecordLevelView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public RecordLevelView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        mWavePaint.setColor(0xFFE53935);
        mWavePaint.setStrokeWidth(3f);
        mWavePaint.setStyle(Paint.Style.STROKE);
        mWavePaint.setAntiAlias(true);
        mBasePaint.setColor(0x40FFFFFF);
        mBasePaint.setStrokeWidth(1f);
        mBasePaint.setAntiAlias(true);
    }

    /** 设置当前音量电平（0~1），驱动线条起伏。 */
    public void setLevel(float level) {
        mLevel = Math.max(0f, Math.min(1f, level));
        mPhase += 0.18f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float midY = h * 0.5f;
        // 平滑电平，避免忽大忽小太生硬
        mSmoothed += (mLevel - mSmoothed) * 0.3f;
        float amp = h * 0.42f * (0.1f + 0.9f * mSmoothed);
        // 中间基线
        canvas.drawLine(0f, midY, w, midY, mBasePaint);
        // 随音量起伏的正弦波线
        Path path = new Path();
        int segments = Math.max(16, w / 4);
        for (int i = 0; i <= segments; i++) {
            float x = w * i / (float) segments;
            float y = midY + (float) Math.sin(i * 0.32 + mPhase) * amp;
            if (i == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        canvas.drawPath(path, mWavePaint);
    }
}
