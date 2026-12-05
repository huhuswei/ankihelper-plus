package com.mmjang.ankihelper.ui.history;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.style.ReplacementSpan;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 波浪下划线 Span：在文字下方绘制一条主题色的正弦波浪线。
 * 可点击词文字保持例句文本色，仅用主题色波浪线提示「这是可跳转的词条」。
 * 通过 {@link #getSize} 为行底部预留波浪线空间，避免最后一行被裁剪。
 */
public class WavyUnderlineSpan extends ReplacementSpan {

    /** 波浪线颜色（主题色）；文字仍用传入 paint 的文本色。 */
    private final int mColor;
    private final float mStrokeWidth;
    private final float mAmplitude;
    private final float mWaveLength;
    /** 波浪线相对文字底部（descent 线）的向下偏移。 */
    private final float mBaselineOffset;
    /** getSize 为波浪线额外预留的底部空间。 */
    private final float mExtraDescent;

    public WavyUnderlineSpan(int color, float density) {
        mColor = color;
        mStrokeWidth = Math.max(1f, 1.2f * density);
        mAmplitude = 2f * density;
        mWaveLength = 8f * density;
        mBaselineOffset = mStrokeWidth + 0.5f * density;
        mExtraDescent = mAmplitude + mStrokeWidth + 2f * density;
    }

    @Override
    public int getSize(@NonNull Paint paint, CharSequence text, int start, int end,
                       @Nullable Paint.FontMetricsInt fm) {
        int width = Math.round(paint.measureText(text, start, end));
        if (fm != null) {
            int extra = Math.round(mExtraDescent);
            fm.descent += extra;
            fm.bottom += extra;
        }
        return width;
    }

    @Override
    public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x,
                     int top, int y, int bottom, @NonNull Paint paint) {
        // 画文字：用传入 paint 的颜色（即例句文本色），保持与周围文本一致
        Paint textPaint = new Paint(paint);
        canvas.drawText(text, start, end, x, y, textPaint);

        // 正弦波浪线：位于文字底部下方，幅度对称；用主题色
        float width = textPaint.measureText(text, start, end);
        float y0 = y + paint.getFontMetrics().descent + mBaselineOffset;

        Paint linePaint = new Paint(paint);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(mStrokeWidth);
        linePaint.setColor(mColor);
        linePaint.setAntiAlias(true);
        linePaint.setStrokeCap(Paint.Cap.ROUND);

        float startX = x;
        float endX = x + width;
        int periodCount = Math.max(1, Math.round((endX - startX) / mWaveLength));
        // 每周期 8 个采样点，角度总范围 = periodCount 个完整周期
        int steps = periodCount * 8;
        Path path = new Path();
        for (int i = 0; i <= steps; i++) {
            float px = startX + (endX - startX) * i / steps;
            float py = y0 - mAmplitude * (float) Math.sin(2 * Math.PI * periodCount * i / steps);
            if (i == 0) {
                path.moveTo(px, py);
            } else {
                path.lineTo(px, py);
            }
        }
        canvas.drawPath(path, linePaint);
    }
}
