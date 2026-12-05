package com.mmjang.ankihelper.ui.history;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;

import com.mmjang.ankihelper.data.Settings;

/**
 * 历史列表项背景：留存率波形。
 *
 * 支持三种渲染模式（{@link Settings} 的 RETENTION_WAVE_*）：
 * <ul>
 *   <li>模拟：每个词挂一个周期正弦，相邻正弦按 Hann 权重自然叠加 + 面积填充（默认）；</li>
 *   <li>数字：阶梯波，台阶边缘用叠加谐波正弦模拟；</li>
 *   <li>无：不绘制。</li>
 * </ul>
 * 水平位置由记忆保留率决定（保留率越高越靠右）。
 */
public class HistoryWaveItemView extends LinearLayout {

    private static final int SAMPLES = 64;
    /** 模拟波形正弦振幅占可用宽度的比例（词值处为波峰）。 */
    private static final float RIPPLE_RATIO = 0.07f;

    private final Paint mLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 上次留存率参考线画笔（浅色）。 */
    private final Paint mRefLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // ---- 绘制缓存：路径只在数据/尺寸/动画进度变化时重建，避免每帧读取设置、解析主题并分配 Path ----
    private final Path mLinePath = new Path();
    private final Path mFillPath = new Path();
    private final Path mRefPath = new Path();
    private final android.util.TypedValue mTypedValue = new android.util.TypedValue();
    private final float[] mHsv = new float[3];
    /** 路径需要重建（数据/尺寸/配置/动画进度变化时置位）。 */
    private boolean mPathsDirty = true;
    /** 本次构建是否生成了参考线路径。 */
    private boolean mHasRef = false;
    private float mDensity = 1f;
    /** 绘制配置（绑定数据时刷新一次，绘制时直接使用）。 */
    private int mWaveMode = Settings.RETENTION_WAVE_ANALOG;
    private int mAnimMode = Settings.WAVE_ANIM_LAST_REVIEW;
    private boolean mHideLine = false;
    private boolean mShowFill = true;
    private boolean mShowReference = false;

    /** 保留率百分比 0-100（目标值）。 */
    private float mPrevPrev = 100f;
    private float mPrev = 100f;
    private float mCur = 100f;
    private float mNext = 100f;
    private float mNextNext = 100f;
    /** 过渡动画起点值（上次复习留存率）。 */
    private float mPrevPrevS = 0f;
    private float mPrevS = 0f;
    private float mCurS = 0f;
    private float mNextS = 0f;
    private float mNextNextS = 0f;
    /** 过渡进度 0~1；1 表示不播放动画直接显示目标值。 */
    private float mAnimProgress = 1f;
    private ValueAnimator mAnimator;
    private boolean mHasData = false;

    private int mLineColor = 0xFF227D51;
    private int mFillColor = 0x33227D51;
    private int mRefLineColor = 0xFFFF5252; // 参考线颜色，绘制前按主题主色计算（兜底红色）

    public HistoryWaveItemView(Context context) {
        this(context, null);
    }

    public HistoryWaveItemView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public HistoryWaveItemView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        // 必须在下面的 dp() 之前初始化
        mDensity = getResources().getDisplayMetrics().density;
        mLinePaint.setStyle(Paint.Style.STROKE);
        mLinePaint.setStrokeWidth(dp(1.5f));
        mLinePaint.setStrokeCap(Paint.Cap.ROUND);
        mLinePaint.setStrokeJoin(Paint.Join.ROUND);
        mFillPaint.setStyle(Paint.Style.FILL);
        mRefLinePaint.setStyle(Paint.Style.STROKE);
        mRefLinePaint.setStrokeWidth(dp(1f));
        mRefLinePaint.setStrokeCap(Paint.Cap.ROUND);
        mRefLinePaint.setStrokeJoin(Paint.Join.ROUND);
        refreshConfig();
        setWillNotDraw(false);
    }

    /** 读取绘制设置并解析主题色；只在绑定数据时调用，绘制阶段不再访问 Settings/Theme。 */
    private void refreshConfig() {
        Settings settings = Settings.getInstance(getContext());
        mWaveMode = settings.getHistoryRetentionWave();
        mHideLine = settings.getHistoryWaveHideLine();
        mAnimMode = settings.getHistoryWaveAnimMode();
        mShowReference = mAnimMode == Settings.WAVE_ANIM_LAST_REVIEW
                && settings.getHistoryWaveShowReference();
        mShowFill = settings.getHistoryWaveShowFill();
        resolveColors();
        mPathsDirty = true;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        mPathsDirty = true;
    }

    /** 设置过渡动画的起点值（上次复习留存率），在 {@link #setCurve} 之前调用。 */
    public void setAnimStart(float prevPrev, float prev, float cur, float next, float nextNext) {
        mPrevPrevS = prevPrev;
        mPrevS = prev;
        mCurS = cur;
        mNextS = next;
        mNextNextS = nextNext;
    }

    /** 传入目标保留率序列，并播放过渡动画。 */
    public void setCurve(float prevPrev, float prev, float cur, float next, float nextNext) {
        setCurveImpl(prevPrev, prev, cur, next, nextNext);
        startAnimation();
    }

    /** 传入目标保留率序列，不播放动画（直接显示目标值）。 */
    public void setCurveInstant(float prevPrev, float prev, float cur, float next, float nextNext) {
        setCurveImpl(prevPrev, prev, cur, next, nextNext);
        stopEntranceAnimation();
        mAnimProgress = 1f;
        invalidate();
    }

    private void setCurveImpl(float prevPrev, float prev, float cur, float next, float nextNext) {
        mPrevPrev = prevPrev;
        mPrev = prev;
        mCur = cur;
        mNext = next;
        mNextNext = nextNext;
        mHasData = true;
        // 每次绑定都重读设置：用户改完波形设置返回列表后，item 复用时能立刻应用新配置
        refreshConfig();
    }

    private void startAnimation() {
        stopEntranceAnimation();
        mAnimProgress = 0f;
        mAnimator = ValueAnimator.ofFloat(0f, 1f);
        mAnimator.setDuration(800);
        mAnimator.setInterpolator(new DecelerateInterpolator());
        mAnimator.addUpdateListener(a -> {
            mAnimProgress = (float) a.getAnimatedValue();
            mPathsDirty = true;
            invalidate();
        });
        mAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                mAnimProgress = 1f;
                mPathsDirty = true;
                invalidate();
            }
        });
        mAnimator.start();
        invalidate();
    }

    private void stopEntranceAnimation() {
        if (mAnimator != null) {
            mAnimator.cancel();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopEntranceAnimation();
        super.onDetachedFromWindow();
    }

    /** 把留存率百分比(0-100)映射为显示用归一化值(0-1)：平方放大高值区的差异。 */
    private float displayNorm(float retPct) {
        float f = retPct / 100f;
        return f * f;
    }

    /** 根据动画模式取当前应显示的值：从上次复习留存率过渡，或从 0 增长。 */
    private float effective(float target, float start, int mode) {
        float s = (mode == Settings.WAVE_ANIM_LAST_REVIEW) ? start : 0f;
        return s + (target - s) * mAnimProgress;
    }

    private void resolveColors() {
        if (getContext().getTheme().resolveAttribute(
                android.R.attr.colorPrimary, mTypedValue, true)) {
            // 主线更淡：主题色但 alpha 降到 ~63%
            mLineColor = (mTypedValue.data & 0x00FFFFFF) | 0xA0000000;
        }
        // 填充更淡：主题色 alpha 降到 ~15%
        mFillColor = (mLineColor & 0x00FFFFFF) | 0x26000000;
        // 参考线颜色按主题主色计算，并调淡（alpha ~50%）
        mRefLineColor = (referenceColorFor(mLineColor & 0x00FFFFFF) & 0x00FFFFFF) | 0x80000000;
    }

    /** 计算与主题主色对比明显的参考线颜色：取主色的补色（色相旋转 180°）。 */
    private int referenceColorFor(int baseColor) {
        android.graphics.Color.colorToHSV(baseColor, mHsv);
        if (mHsv[1] < 0.2f) {
            // 主色接近灰/黑白（低饱和），补色区分度差，固定用醒目的亮橙
            return 0xFFFF7043;
        }
        mHsv[0] = (mHsv[0] + 180f) % 360f;
        mHsv[2] = Math.max(mHsv[2], 0.7f); // 保证亮度，在浅色填充上仍清晰
        return android.graphics.Color.HSVToColor(mHsv);
    }

    private float dp(float value) {
        return value * mDensity;
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (mHasData && buildPathsIfNeeded()) {
            drawCached(canvas);
        }
        super.dispatchDraw(canvas);
    }

    /** 按需重建路径；返回是否可绘制（尺寸有效且不是「无波形」模式）。 */
    private boolean buildPathsIfNeeded() {
        if (mWaveMode == Settings.RETENTION_WAVE_NONE) {
            return false;
        }
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return false;
        }
        if (!mPathsDirty) {
            return true;
        }
        mPathsDirty = false;
        mLinePath.reset();
        mFillPath.reset();
        mRefPath.reset();
        mHasRef = false;
        // 过渡动画：按起点+进度计算当前应显示的保留率
        float prevPrev = effective(mPrevPrev, mPrevPrevS, mAnimMode);
        float prev = effective(mPrev, mPrevS, mAnimMode);
        float cur = effective(mCur, mCurS, mAnimMode);
        float next = effective(mNext, mNextS, mAnimMode);
        float nextNext = effective(mNextNext, mNextNextS, mAnimMode);
        float leftPad = dp(8);
        float rightPad = dp(8);
        float amplitude = Math.max(w - leftPad - rightPad, 1f);
        if (mWaveMode == Settings.RETENTION_WAVE_DIGITAL) {
            float baseline = leftPad;
            float xCur = baseline + displayNorm(cur) * amplitude;
            float xNext = baseline + displayNorm(next) * amplitude;
            float xCurS = baseline + displayNorm(mCurS) * amplitude;
            float xNextS = baseline + displayNorm(mNextS) * amplitude;
            // 相位基于目标位置（动画结束后的 x），动画期间不变，避免波纹形态逐帧抖动
            float phaseCur = hashNoise(baseline + displayNorm(mCur) * amplitude, 0f)
                    * (float) Math.PI;
            float phaseNext = hashNoise(baseline + displayNorm(mNext) * amplitude, (float) h)
                    * (float) Math.PI;
            buildDigital(baseline, xCur, xNext, h, xCurS, xNextS, phaseCur, phaseNext);
        } else {
            buildAnalog(leftPad, amplitude, h,
                    prevPrev, prev, cur, next, nextNext,
                    mPrevPrevS, mPrevS, mCurS, mNextS, mNextNextS);
        }
        return true;
    }

    /** 用缓存的路径直接绘制（每帧不再读设置、解析主题或分配 Path）。 */
    private void drawCached(Canvas canvas) {
        if (mShowFill) {
            mFillPaint.setColor(mFillColor);
            canvas.drawPath(mFillPath, mFillPaint);
        }
        if (mHasRef) {
            mRefLinePaint.setColor(mRefLineColor);
            canvas.drawPath(mRefPath, mRefLinePaint);
        }
        if (!mHideLine) {
            mLinePaint.setColor(mLineColor);
            canvas.drawPath(mLinePath, mLinePaint);
        }
    }

    /**
     * 模拟：每个词的值在它那项的中点挂一个完整周期正弦波（词值处为波峰），
     * 相邻三个词的正弦用截断 Hann 权重加权叠加，形成「自然叠加」的平滑连续曲线。
     * 可选上次留存率参考线（红色），用同样的正弦叠加。
     */
    private void buildAnalog(float baseline, float amplitude, int h,
                             float prevPrev, float prev, float cur, float next, float nextNext,
                             float prevPrevS, float prevS, float curS, float nextS, float nextNextS) {
        float ripple = amplitude * RIPPLE_RATIO;
        // 用完整 5 值序列计算每项振幅，保证相邻项在共享边界处振幅一致、曲线连续
        float xPrevPrev = baseline + displayNorm(prevPrev) * amplitude;
        float xPrev = baseline + displayNorm(prev) * amplitude;
        float xCur = baseline + displayNorm(cur) * amplitude;
        float xNext = baseline + displayNorm(next) * amplitude;
        float xNextNext = baseline + displayNorm(nextNext) * amplitude;
        float xPrevPrevS = baseline + displayNorm(prevPrevS) * amplitude;
        float xPrevS = baseline + displayNorm(prevS) * amplitude;
        float xCurS = baseline + displayNorm(curS) * amplitude;
        float xNextS = baseline + displayNorm(nextS) * amplitude;
        float xNextNextS = baseline + displayNorm(nextNextS) * amplitude;

        float firstX = 0;
        boolean first = true;
        for (int i = 0; i <= SAMPLES; i++) {
            float y = (float) i / SAMPLES * h;
            float x = analogXAt(y, h, xPrevPrev, xPrev, xCur, xNext, xNextNext, ripple);
            if (first) {
                firstX = x;
                mLinePath.moveTo(x, y);
                mFillPath.moveTo(x, y);
                first = false;
            } else {
                mLinePath.lineTo(x, y);
                mFillPath.lineTo(x, y);
            }
        }
        // 封闭填充区域：曲线底端 → 左边缘底端 → 左边缘顶端 → 曲线顶端
        mFillPath.lineTo(baseline, h);
        mFillPath.lineTo(baseline, 0);
        mFillPath.lineTo(firstX, 0);
        mFillPath.close();

        // 上次记忆曲线参考线：红色正弦叠加，画在填充之上；与主线重合处被后画的实线盖住
        if (mShowReference) {
            buildAnalogRef(h, xPrevPrevS, xPrevS, xCurS, xNextS, xNextNextS, ripple);
            mHasRef = true;
        }
    }


    /**
     * 全局正弦叠加：在垂直位置 y 处，把相邻三个词（上/本/下）的周期正弦按
     * 截断 Hann 权重叠加。词 i 中心（y=h/2）权重为 1，曲线落在本词正弦波峰
     * （=xCur+ripple）；item 顶/底边界处只由边界两侧的两个词各半贡献，跨项连续。
     */
    private float analogXAt(float y, float h,
                            float xPrevPrev, float xPrev, float xCur, float xNext, float xNextNext,
                            float ripple) {
        float yPrev = -h / 2f;
        float yCur = h / 2f;
        float yNext = 3f * h / 2f;
        float wPrev = hannWeight(y, yPrev, h);
        float wCur = hannWeight(y, yCur, h);
        float wNext = hannWeight(y, yNext, h);
        float sumW = wPrev + wCur + wNext;
        if (sumW <= 0f) {
            return xCur;
        }
        float amplitude = ripple / RIPPLE_RATIO;
        // 每项振幅用它在序列中的真实左右相邻计算，保证相邻项在共享边界处一致、曲线连续；
        // 留存率相同（差异为 0）时振幅为 0，曲线平缓
        float rPrev = ripple * diffRatio(xPrev, xPrevPrev, xCur, amplitude);
        float rCur = ripple * diffRatio(xCur, xPrev, xNext, amplitude);
        float rNext = ripple * diffRatio(xNext, xCur, xNextNext, amplitude);
        float sPrev = xPrev + rPrev * (float) Math.cos(2 * Math.PI * (y - yPrev) / h);
        float sCur = xCur + rCur * (float) Math.cos(2 * Math.PI * (y - yCur) / h);
        float sNext = xNext + rNext * (float) Math.cos(2 * Math.PI * (y - yNext) / h);
        return (wPrev * sPrev + wCur * sCur + wNext * sNext) / sumW;
    }

    /** 中心值与相邻值的差异比例 [0,1]：差异越大振幅越大，与相邻项相同则振幅为 0。 */
    private static float diffRatio(float center, float a, float b, float amplitude) {
        if (amplitude <= 0f) {
            return 0f;
        }
        float diff = Math.abs(center - a) + Math.abs(center - b);
        return Math.min(1f, diff / (amplitude * 2f));
    }

    /** 截断 Hann 权重：中心为 1，±h 处衰减到 0，区间外为 0（保证跨项连续）。 */
    private static float hannWeight(float y, float yCenter, float h) {
        float u = (y - yCenter) / h;
        if (Math.abs(u) >= 1f) {
            return 0f;
        }
        return 0.5f * (1f + (float) Math.cos(Math.PI * u));
    }

    /** 构建参考线（红色上次留存率）的正弦叠加曲线路径到 {@link #mRefPath}。 */
    private void buildAnalogRef(int h,
                                float xPrevPrevS, float xPrevS, float xCurS,
                                float xNextS, float xNextNextS, float ripple) {
        mRefPath.reset();
        boolean first = true;
        for (int i = 0; i <= SAMPLES; i++) {
            float y = (float) i / SAMPLES * h;
            float x = analogXAt(y, h, xPrevPrevS, xPrevS, xCurS, xNextS, xNextNextS, ripple);
            if (first) {
                mRefPath.moveTo(x, y);
                first = false;
            } else {
                mRefPath.lineTo(x, y);
            }
        }
    }

    /**
     * 数字：阶梯波——当前值处一条垂直台阶，底部水平台阶连到下一值；左侧矩形填充。
     * 台阶与水平段都用方波傅里叶级数（叠加多个奇次正弦谐波）绘制，
     * 线条带细微的吉布斯波纹，呈「由无数个正弦波叠加模拟的数字波形」。
     * 水平段波纹被限制在 [0, h] 内，避免超出 item 底部被裁剪导致断线。
     */
    private void buildDigital(float baseline, float xCur, float xNext, int h,
                              float xCurS, float xNextS, float phaseCur, float phaseNext) {
        float ripple = dp(1.5f);

        // 填充：顶边水平、右侧垂直台阶带波纹、底边水平，贴合波纹主线
        mFillPath.moveTo(baseline, 0);
        mFillPath.lineTo(xCur, 0);
        appendRippledLine(mFillPath, xCur, 0, xCur, h, ripple, h, phaseCur);
        mFillPath.lineTo(baseline, h);
        mFillPath.close();

        // 主线：垂直台阶 + 底部水平台阶，都用叠加正弦波纹
        mLinePath.moveTo(xCur, 0);
        appendRippledLine(mLinePath, xCur, 0, xCur, h, ripple, h, phaseCur);
        appendRippledLine(mLinePath, xCur, h, xNext, h, ripple, h, phaseNext);

        // 上次留存率参考线：同样用叠加正弦波纹的红色数字阶梯，画在填充之上
        if (mShowReference) {
            mRefPath.reset();
            mRefPath.moveTo(xCurS, 0);
            appendRippledLine(mRefPath, xCurS, 0, xCurS, h, ripple, h, phaseCur);
            appendRippledLine(mRefPath, xCurS, h, xNextS, h, ripple, h, phaseNext);
            mHasRef = true;
        }
    }

    /**
     * 在两点间画一条带叠加正弦波纹的线段：水平段加纵向波纹（限制在 [0,h] 内，防裁剪断线），
     * 垂直段加横向波纹。波纹由多个正弦谐波叠加生成，每条线段相位不同，形态多样。
     */
    private void appendRippledLine(Path path, float x0, float y0, float x1, float y1,
                                   float ripple, int h, float phase) {
        float length = (float) Math.hypot(x1 - x0, y1 - y0);
        if (length < 1f) {
            path.lineTo(x1, y1);
            return;
        }
        boolean horizontal = Math.abs(x1 - x0) > Math.abs(y1 - y0);
        int steps = Math.max(24, (int) (length / dp(1.5f)));
        for (int i = 1; i <= steps; i++) {
            float t = (float) i / steps;
            float x = x0 + (x1 - x0) * t;
            float y = y0 + (y1 - y0) * t;
            float off = ripple * rippleWave((float) (2 * Math.PI * t), phase);
            if (horizontal) {
                y += off;
                if (y < 0f) {
                    y = 0f;
                }
                if (y > h) {
                    y = h;
                }
            } else {
                x += off;
            }
            path.lineTo(x, y);
        }
    }

    /**
     * 平滑谐波叠加波纹：Σ sin(kθ + kφ)/k² 逼近三角波，细腻连续、无方波跳变拐点；
     * φ 为线段特有相位，使每条线条的波纹形态不同；减去相位常数项保证 θ=0/2π 处为 0。
     */
    private static float rippleWave(float theta, float phase) {
        float sum = 0f;
        float offset = 0f;
        for (int k = 1; k <= 8;  k++) {
            float ph = k * phase;
            sum += (float) Math.sin(k * theta + ph) / (k * k);
            offset += (float) Math.sin(ph) / (k * k);
        }
        return sum - offset;
    }

    /**
     * 确定性哈希 [-1,1]：基于位置生成稳定值，用于给每条线段一个专属相位，
     * 使各单词项的波纹纹路各不相同；同一位置每次绘制结果一致。
     */
    private static float hashNoise(float a, float b) {
        int h = Float.floatToIntBits(a) ^ (Float.floatToIntBits(b) * 31);
        h = (h ^ (h >>> 13)) * 0x5bd1e995;
        h ^= h >>> 15;
        return ((h & 0xffff) / 32768f) - 1f;
    }
}
