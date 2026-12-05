package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * 波形图：支持固定缩放（不压缩长波形）、水平滚动、播放进度跟随、
 * 触摸拖动浏览与点击定位（跳跃播放）。
 * <p>
 * 播放时：进度指针保持在视口中间、波形向左滚动；滚动到底后指针继续右移直到结束。
 */
public class WaveformView extends View {

    private float[] mAmplitudes = new float[0];
    /** 时域采样（-1~1）。 */
    private float[] mSamples = null;
    /** 有效波形占整体数据长度的比例（录音波形只占前部真实时长）。 */
    private float mActiveRatio = 1f;
    /** 缩放：每像素对应的数据点数量（越大波形越"压缩"）。 */
    private float mPointsPerPixel = 1f;
    /** 视口左边界对应的数据点位置。 */
    private float mScrollOffset = 0f;
    /** 播放进度 0~1，<0 表示未播放。 */
    private float mProgress = -1f;
    /** 播放时是否自动跟随滚动。 */
    private boolean mFollowPlayback = true;
    /** 点击定位后指针固定的屏幕 x 坐标（px）；<0 表示未设置，默认居中。 */
    private float mAnchorScreenX = -1f;
    /** 点击在视口左半区：居中滚动（自然滚到中间）；右半区：锚点固定。 */
    private boolean mClickLeftHalf = false;
    /** A-B 复读区间（数据坐标）；<0 表示未设置。 */
    private float mRepeatA = -1f;
    private float mRepeatB = -1f;
    /** 是否启用 A-B 复读（拖动滑标后启用）。 */
    private boolean mRepeatEnabled = false;
    /** 正在拖动的滑标：'a' / 'b'，0 表示未拖动。 */
    private char mDraggingMarker = 0;
    /** 滑标是否显示（默认隐藏，点击视窗上边切换）。 */
    private boolean mRepeatVisible = false;
    /** A-B 滑标可移动的最大数据坐标；<0 表示默认用有效波形长度。 */
    private float mRepeatMax = -1f;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSamplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 未播放部分的波形颜色（半透明灰），用于回放时的"波形绘制"进度动画。 */
    private final Paint mUnplayedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mMidLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 墨水屏灰阶网格（极细虚线时间轴）。 */
    private final Paint mGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean mShowGrid = false;
    /** 播放进度 0~1，<0 表示不显示指针。 */
    private final Paint mProgressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** A-B 复读滑标画笔。 */
    private final Paint mRepeatPaintA = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRepeatPaintB = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 滑标字母标注画笔。 */
    private final Paint mLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** 点击定位回调。 */
    public interface OnSeekListener {
        void onSeek(float progress);
    }

    /** 滚动联动回调（拖动本视图时同步另一个叠加视图）。 */
    public interface OnScrollListener {
        void onScroll(float scrollOffsetData);
    }

    /** A-B 复读区间变化回调（拖动滑标 / 切换显隐时同步另一个叠加视图）。 */
    public interface OnRepeatChangeListener {
        void onRepeatChange(float aData, float bData, boolean enabled, boolean visible);
    }

    private OnSeekListener mOnSeekListener;
    private OnScrollListener mOnScrollListener;
    private OnRepeatChangeListener mOnRepeatChangeListener;
    /** 点击视窗上边区域切换滑标显隐的阈值（dp）。 */
    private static final float TOP_TOGGLE_HEIGHT_DP = 20f;

    private float mTouchStartX;
    private float mTouchScrollStart;
    private boolean mDragging = false;
    private static final float TOUCH_SLOP = 8f;

    public WaveformView(Context context) {
        super(context);
        init();
    }

    public WaveformView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public WaveformView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeWidth(1.5f * getResources().getDisplayMetrics().density);
        mSamplePaint.setStyle(Paint.Style.STROKE);
        mSamplePaint.setStrokeWidth(1.5f * getResources().getDisplayMetrics().density);
        mUnplayedPaint.setStyle(Paint.Style.STROKE);
        mUnplayedPaint.setStrokeWidth(1.5f * getResources().getDisplayMetrics().density);
        mUnplayedPaint.setColor(0x66FFFFFF);
        mMidLinePaint.setStrokeWidth(1f * getResources().getDisplayMetrics().density);
        mGridPaint.setStyle(Paint.Style.STROKE);
        mGridPaint.setStrokeWidth(1f * getResources().getDisplayMetrics().density);
        mGridPaint.setPathEffect(new DashPathEffect(new float[]{3f, 8f}, 0f));
        mProgressPaint.setColor(0xFFFFFFFF);
        mProgressPaint.setStrokeWidth(2f * getResources().getDisplayMetrics().density);
        mRepeatPaintA.setColor(0xFF00C853); // A 标绿色
        mRepeatPaintA.setStrokeWidth(2f * getResources().getDisplayMetrics().density);
        mRepeatPaintB.setColor(0xFFD50000); // B 标红色
        mRepeatPaintB.setStrokeWidth(2f * getResources().getDisplayMetrics().density);
        mLabelPaint.setColor(0xFF00C853);
        mLabelPaint.setTextSize(11f * getResources().getDisplayMetrics().density);
        mLabelPaint.setTextAlign(Paint.Align.CENTER);
    }

    /** 设置波形颜色。 */
    public void setWaveColor(int color) {
        mPaint.setColor(color);
        mSamplePaint.setColor(color);
        mStrokePaint.setColor(Color.argb((int) (Color.alpha(color) * 0.35f),
                Color.red(color), Color.green(color), Color.blue(color)));
        mMidLinePaint.setColor(Color.argb((int) (Color.alpha(color) * 0.25f),
                Color.red(color), Color.green(color), Color.blue(color)));
        invalidate();
    }

    /** 深色模式下给波形加白色外发光：小半径 + 高亮度，边缘清晰、带霓虹感。 */
    public void setGlow(boolean glow) {
        if (glow) {
            float radius = 3.5f * getResources().getDisplayMetrics().density;
            mPaint.setShadowLayer(radius, 0f, 0f, 0xB0FFFFFF);
            mSamplePaint.setShadowLayer(radius, 0f, 0f, 0xB0FFFFFF);
            mStrokePaint.setShadowLayer(radius, 0f, 0f, 0xB0FFFFFF);
        } else {
            mPaint.clearShadowLayer();
            mSamplePaint.clearShadowLayer();
            mStrokePaint.clearShadowLayer();
        }
        invalidate();
    }

    /** 墨水屏灰阶网格：极细虚线（时间轴）。color 为 0 时关闭。 */
    public void setShowGrid(boolean show, int color) {
        mShowGrid = show;
        mGridPaint.setColor(color);
        invalidate();
    }

    /** 设置归一化振幅数组（0~1 包络）。 */
    public void setAmplitudes(float[] amplitudes) {
        mAmplitudes = amplitudes != null ? amplitudes : new float[0];
        mSamples = null;
        invalidate();
    }

    /** 设置时域采样（-1~1）。 */
    public void setSamples(float[] samples) {
        mSamples = samples;
        mAmplitudes = new float[0];
        mActiveRatio = 1f;
        mScrollOffset = 0f;
        invalidate();
    }

    /** 设置有效波形占整体长度的比例（0~1），进度/定位在该范围内。 */
    public void setActiveRatio(float ratio) {
        mActiveRatio = Math.max(0f, Math.min(1f, ratio));
        invalidate();
    }

    /** 设置缩放：每像素对应的数据点数。 */
    public void setPointsPerPixel(float ppp) {
        mPointsPerPixel = Math.max(0.05f, ppp);
        invalidate();
    }

    /** 设置播放进度（0~1），播放时驱动滚动。 */
    public void setProgress(float progress) {
        mProgress = progress;
        updateFollowScroll();
        invalidate();
    }

    /** 播放时自动跟随滚动：更新 scrollOffset。
     * 在 setProgress 时同步执行，使叠加的另一视图能立即同步到最新滚动位置，避免滑标/波形错位。 */
    private void updateFollowScroll() {
        if (mProgress < 0f || !mFollowPlayback) {
            return;
        }
        int w = getWidth();
        if (w <= 0) {
            return;
        }
        float viewData = w * mPointsPerPixel;
        float effectiveData = getEffectiveData();
        float playData = mProgress * effectiveData;
        float maxScroll = Math.max(0f, effectiveData - viewData);
        if (maxScroll <= 0f) {
            mScrollOffset = 0f;
        } else if (mClickLeftHalf || mAnchorScreenX < 0f) {
            // 左半区 / 按钮播放：居中滚动（只向前，不回滚）
            float target = Math.max(0f, Math.min(maxScroll, playData - viewData * 0.5f));
            if (playData < mScrollOffset || playData > mScrollOffset + viewData) {
                mScrollOffset = target;
            } else if (target > mScrollOffset) {
                mScrollOffset = target;
            }
        } else {
            // 右半区：指针固定在点击位置（锚点），波形滚动，滚完右移
            float anchorData = mAnchorScreenX * mPointsPerPixel;
            mScrollOffset = Math.max(0f, Math.min(maxScroll, playData - anchorData));
        }
    }

    /** 清除播放进度指针。 */
    public void clearProgress() {
        mProgress = -1f;
        invalidate();
    }

    public void setFollowPlayback(boolean follow) {
        mFollowPlayback = follow;
        invalidate();
    }

    public void setOnSeekListener(OnSeekListener listener) {
        mOnSeekListener = listener;
    }

    public void setOnScrollListener(OnScrollListener listener) {
        mOnScrollListener = listener;
    }

    /** 有效波形数据长度（点）。 */
    public float getEffectiveData() {
        return mSamples != null ? mSamples.length * mActiveRatio : 0f;
    }

    /** 复制另一个视图的点击滚动模式（左半居中 / 右半锚点），用于叠加波形播放时的联动。 */
    public void adoptScrollMode(WaveformView from) {
        mAnchorScreenX = from.mAnchorScreenX;
        mClickLeftHalf = from.mClickLeftHalf;
    }

    /** 重置为默认滚动模式（指针居中），用于按钮从头播放。 */
    public void resetScrollMode() {
        mAnchorScreenX = -1f;
        mClickLeftHalf = false;
    }

    public void setOnRepeatChangeListener(OnRepeatChangeListener listener) {
        mOnRepeatChangeListener = listener;
    }

    /** 设置 A-B 复读区间（数据坐标）与显隐状态。 */
    public void setRepeatAB(float aData, float bData, boolean enabled, boolean visible) {
        mRepeatA = aData;
        mRepeatB = bData;
        mRepeatEnabled = enabled;
        mRepeatVisible = visible;
        invalidate();
    }

    /** 设置 A-B 滑标可移动的最大数据坐标（标准与录音中较长者）。 */
    public void setRepeatRange(float maxData) {
        mRepeatMax = maxData;
    }

    public float getRepeatA() {
        return mRepeatA;
    }

    public float getRepeatB() {
        return mRepeatB;
    }

    public boolean isRepeatEnabled() {
        return mRepeatEnabled;
    }

    public void setRepeatVisible(boolean visible) {
        mRepeatVisible = visible;
        invalidate();
    }

    public boolean isRepeatVisible() {
        return mRepeatVisible;
    }

    /** 外部同步滚动（联动），不触发回调。 */
    public void syncScrollOffset(float scrollOffsetData) {
        mScrollOffset = Math.max(0f, scrollOffsetData);
        invalidate();
    }

    /** 当前视口左边界对应的数据点位置。 */
    public float getScrollOffset() {
        return mScrollOffset;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float centerY = h / 2f;
        // 波形高度略小于视图高度，上下留边距，避免波峰/波谷贴边显示不完整
        float usableH = h * 0.8f;
        if (mShowGrid) {
            drawGrid(canvas, w, h, centerY);
        }
        canvas.drawLine(0f, centerY, (float) w, centerY, mMidLinePaint);

        if (mSamples != null && mSamples.length > 1) {
            drawScrollingWave(canvas, w, h, centerY, usableH);
        } else if (mAmplitudes.length > 0) {
            drawEnvelope(canvas, w, centerY, usableH);
        }

        // 进度指针：始终按当前滚动位置绘制，从点击位置自然连续移动，绝不突然跳到中间
        if (mProgress >= 0f && mProgress <= 1f) {
            float x;
            if (mSamples != null && mSamples.length > 1) {
                float effectiveData = mSamples.length * mActiveRatio;
                float playData = mProgress * effectiveData;
                x = (playData - mScrollOffset) / mPointsPerPixel;
            } else {
                x = mProgress * w;
            }
            canvas.drawLine(x, 0f, x, (float) h, mProgressPaint);
        }

        // A-B 复读滑标（画在最上层）
        drawRepeatMarkers(canvas, h);
    }

    /** 墨水屏灰阶网格：极细虚线时间轴 + 水平基线（增强几何感）。 */
    private void drawGrid(Canvas canvas, int w, int h, float centerY) {
        float spacing = 32f * getResources().getDisplayMetrics().density;
        for (float x = spacing; x < w; x += spacing) {
            canvas.drawLine(x, 0f, x, (float) h, mGridPaint);
        }
        canvas.drawLine(0f, centerY, (float) w, centerY, mGridPaint);
    }

    /** 绘制 A-B 复读滑标（竖线 + 顶部把手 + 字母标注），A 绿色、B 红色。 */
    private void drawRepeatMarkers(Canvas canvas, int h) {
        if (!mRepeatVisible) {
            return;
        }
        if (mSamples == null || mSamples.length <= 1) {
            return;
        }
        if (mRepeatA >= 0f) {
            drawRepeatMarker(canvas, mRepeatA, h, mRepeatPaintA, "a", 1f); // a 在右下角
        }
        if (mRepeatB >= 0f) {
            drawRepeatMarker(canvas, mRepeatB, h, mRepeatPaintB, "b", -1f); // b 在左下角
        }
    }

    private void drawRepeatMarker(Canvas canvas, float data, int h, Paint paint, String label, float dir) {
        float x = (data - mScrollOffset) / mPointsPerPixel;
        if (x < -40f || x > getWidth() + 40f) {
            return; // 在视口外
        }
        canvas.drawLine(x, 0f, x, (float) h, paint);
        canvas.drawRect(x - 7f, 0f, x + 7f, 12f, paint); // 顶部把手
        mLabelPaint.setColor(paint.getColor());
        canvas.drawText(label, x + dir * 10f, (float) h - 8f, mLabelPaint); // 底部侧面标注字母
    }

    /** 绘制可滚动时域波形（支持缩放、滚动、进度分段着色）。 */
    private void drawScrollingWave(Canvas canvas, int w, int h, float centerY, float usableH) {
        int totalData = mSamples.length;
        float effectiveData = totalData * mActiveRatio;
        float viewData = w * mPointsPerPixel; // 视口能显示的数据点数

        int startIdx = (int) mScrollOffset;
        if (startIdx < 0) {
            startIdx = 0;
        }
        int endIdx = (int) (mScrollOffset + viewData) + 1;
        if (endIdx > totalData) {
            endIdx = totalData;
        }
        if (endIdx <= startIdx) {
            return;
        }

        Path sp = new Path();
        boolean started = false;
        for (int i = startIdx; i < endIdx; i++) {
            float v = mSamples[i];
            if (v < -1f) {
                v = -1f;
            } else if (v > 1f) {
                v = 1f;
            }
            float x = (i - mScrollOffset) / mPointsPerPixel;
            float y = centerY - v * usableH / 2f;
            if (!started) {
                sp.moveTo(x, y);
                started = true;
            } else {
                sp.lineTo(x, y);
            }
        }

        // 播放中始终有"波形绘制"动画（已播放原色/未播放灰色），不依赖是否自动跟随滚动
        // 灰色只在录音波形有效区域内（activeRatio），不覆盖后部空白，保证按真实时长
        if (mProgress >= 0f) {
            float playData = mProgress * effectiveData;
            float pointerX = (playData - mScrollOffset) / mPointsPerPixel;
            // 有效波形区域末尾（视口内）：灰色只画到这里
            float endX = (effectiveData - mScrollOffset) / mPointsPerPixel;
            float unplayedEnd = Math.max(pointerX, Math.min((float) w, endX));
            canvas.save();
            canvas.clipRect(0f, 0f, pointerX, (float) h);
            canvas.drawPath(sp, mSamplePaint);
            canvas.restore();
            if (unplayedEnd > pointerX) {
                canvas.save();
                canvas.clipRect(pointerX, 0f, unplayedEnd, (float) h);
                canvas.drawPath(sp, mUnplayedPaint);
                canvas.restore();
            }
        } else {
            canvas.drawPath(sp, mSamplePaint);
        }
    }

    /** 绘制包络波形（不滚动，初始临时显示）。 */
    private void drawEnvelope(Canvas canvas, int w, float centerY, float usableH) {
        float step = mAmplitudes.length > 1 ? (float) w / (mAmplitudes.length - 1) : 0f;
        Path path = new Path();
        for (int i = 0; i < mAmplitudes.length; i++) {
            float x = i * step;
            float y = centerY - clampedAmp(i) * usableH / 2f;
            if (i == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        for (int i = mAmplitudes.length - 1; i >= 0; i--) {
            float x = i * step;
            float y = centerY + clampedAmp(i) * usableH / 2f;
            path.lineTo(x, y);
        }
        path.close();
        canvas.drawPath(path, mPaint);
        Path envelope = new Path();
        for (int i = 0; i < mAmplitudes.length; i++) {
            float x = i * step;
            float y = centerY - clampedAmp(i) * usableH / 2f;
            if (i == 0) {
                envelope.moveTo(x, y);
            } else {
                envelope.lineTo(x, y);
            }
        }
        canvas.drawPath(envelope, mStrokePaint);
    }

    /** 检测触摸点是否落在 A/B 滑标上，返回 'a' / 'b' / 0。 */
    private char hitMarker(float x) {
        if (!mRepeatVisible) {
            return 0;
        }
        if (mRepeatA >= 0f) {
            float ax = (mRepeatA - mScrollOffset) / mPointsPerPixel;
            if (Math.abs(x - ax) < 22f) {
                return 'a';
            }
        }
        if (mRepeatB >= 0f) {
            float bx = (mRepeatB - mScrollOffset) / mPointsPerPixel;
            if (Math.abs(x - bx) < 22f) {
                return 'b';
            }
        }
        return 0;
    }

    /** 拖动滑标更新 A/B 数据坐标（保证 a <= b）。 */
    private void moveMarker(float x) {
        float max = (mRepeatMax > 0f) ? mRepeatMax : getEffectiveData();
        if (max <= 0f) {
            return;
        }
        float data = Math.max(0f, Math.min(max, mScrollOffset + x * mPointsPerPixel));
        if (mDraggingMarker == 'a') {
            float maxA = (mRepeatB >= 0f) ? mRepeatB : max;
            mRepeatA = Math.min(data, maxA);
        } else if (mDraggingMarker == 'b') {
            float minB = (mRepeatA >= 0f) ? mRepeatA : 0f;
            mRepeatB = Math.max(data, minB);
        }
        mRepeatEnabled = true;
        if (mOnRepeatChangeListener != null) {
            mOnRepeatChangeListener.onRepeatChange(mRepeatA, mRepeatB, true, mRepeatVisible);
        }
        invalidate();
    }

    private float clampedAmp(int index) {
        float amp = mAmplitudes[index];
        if (amp < 0f) {
            return 0f;
        }
        if (amp > 1f) {
            return 1f;
        }
        return amp;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (mSamples == null || mSamples.length <= 1) {
            return super.onTouchEvent(event);
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                // 先判断是否点在 A/B 滑标上
                mDraggingMarker = hitMarker(event.getX());
                if (mDraggingMarker != 0) {
                    return true; // 进入滑标拖动
                }
                mTouchStartX = event.getX();
                mTouchScrollStart = mScrollOffset;
                mDragging = false;
                mFollowPlayback = false;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (mDraggingMarker != 0) {
                    moveMarker(event.getX());
                    return true;
                }
                float dx = event.getX() - mTouchStartX;
                if (!mDragging && Math.abs(dx) > TOUCH_SLOP) {
                    mDragging = true;
                }
                if (mDragging) {
                    mScrollOffset = mTouchScrollStart - dx * mPointsPerPixel;
                    // 手动拖动以整个数据数组为滚动上限：两个叠加波形的数组都被填到标准波形长度，
                    // 避免录音波形有效长度较短时限制浏览范围，同时不影响播放时的自动跟随
                    float maxScroll = Math.max(0f, mSamples.length - getWidth() * mPointsPerPixel);
                    mScrollOffset = Math.max(0f, Math.min(maxScroll, mScrollOffset));
                    if (mOnScrollListener != null) {
                        mOnScrollListener.onScroll(mScrollOffset);
                    }
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (mDraggingMarker != 0) {
                    mDraggingMarker = 0;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    return true;
                }
                if (!mDragging) {
                    // 点击视窗上边区域：切换滑标显示/隐藏
                    float topThreshold = TOP_TOGGLE_HEIGHT_DP
                            * getResources().getDisplayMetrics().density;
                    if (event.getY() < topThreshold) {
                        if (!mRepeatVisible) {
                            // 显示滑标：A 标放在点击位置下方，B 标放在其右侧
                            float max = (mRepeatMax > 0f) ? mRepeatMax : getEffectiveData();
                            float aData = mScrollOffset + event.getX() * mPointsPerPixel;
                            aData = Math.max(0f, Math.min(max, aData));
                            float bData = Math.min(max, aData + getWidth() * mPointsPerPixel * 0.5f);
                            if (bData <= aData) {
                                bData = max;
                            }
                            mRepeatA = aData;
                            mRepeatB = bData;
                            mRepeatEnabled = true;
                        }
                        mRepeatVisible = !mRepeatVisible;
                        if (mOnRepeatChangeListener != null) {
                            mOnRepeatChangeListener.onRepeatChange(
                                    mRepeatA, mRepeatB, mRepeatEnabled, mRepeatVisible);
                        }
                        invalidate();
                        if (getParent() != null) {
                            getParent().requestDisallowInterceptTouchEvent(false);
                        }
                        return true;
                    }
                }
                if (!mDragging && mOnSeekListener != null) {
                    // 点击定位：计算进度（不 clamp，保留超出本视图有效长度的数据坐标，
                    // 由上层按目标波形完整换算，避免滚动到长波形末端时定位偏左）
                    float effectiveData = mSamples.length * mActiveRatio;
                    float clickData = mScrollOffset + event.getX() * mPointsPerPixel;
                    float progress = effectiveData > 0f ? clickData / effectiveData : 0f;
                    // 点击位置作为指针锚点；左半区居中滚动、右半区锚点固定
                    mAnchorScreenX = event.getX();
                    mClickLeftHalf = event.getX() <= getWidth() / 2f;
                    mOnSeekListener.onSeek(progress);
                }
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                mDraggingMarker = 0;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }
}
