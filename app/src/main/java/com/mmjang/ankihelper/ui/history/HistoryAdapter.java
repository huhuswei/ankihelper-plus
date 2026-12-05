package com.mmjang.ankihelper.ui.history;

import android.graphics.Typeface;
import android.text.Html;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.history.HistoryPOJO;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 历史记录列表适配器。数据源是 {@link Object} 列表：
 * 组头条目为 {@link Header}（含显示文本与原始组键），记录条目为 {@link HistoryPOJO}。
 */
public class HistoryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Callback {
        void onItemClick(HistoryPOJO history);
        void onItemLongClick(HistoryPOJO history);
    }

    /** 多选状态变化回调（参数为当前选中的记录数）。 */
    public interface SelectionListener {
        void onSelectionChanged(int selectedCount);
    }

    /** 单击分组标题栏回调（用于折叠/展开该组），参数为该组的原始键。 */
    public interface OnHeaderClickListener {
        void onHeaderClick(String groupKey);
    }

    /** 长按分组标题栏回调（用于切换组内排序），参数为该组的原始键。 */
    public interface OnHeaderLongClickListener {
        void onHeaderLongClick(String groupKey);
    }

    /** 分组标题条目：title 用于显示，key 为稳定的原始组键，count 为该组卡片数，collapsed 决定视觉样式。 */
    public static class Header {
        public final String title;
        public final String key;
        public final int count;
        public final boolean collapsed;

        public Header(String title, String key, int count, boolean collapsed) {
            this.title = title;
            this.key = key;
            this.count = count;
            this.collapsed = collapsed;
        }
    }

    private OnHeaderClickListener mOnHeaderClickListener;
    private OnHeaderLongClickListener mOnHeaderLongClickListener;

    public void setOnHeaderClickListener(OnHeaderClickListener listener) {
        mOnHeaderClickListener = listener;
    }

    private static int resolveThemeColor(android.content.Context context, int attr) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, value, true)) {
            return value.data;
        }
        return 0xFF000000;
    }

    public void setOnHeaderLongClickListener(OnHeaderLongClickListener listener) {
        mOnHeaderLongClickListener = listener;
    }

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_ITEM = 1;

    private final List<Object> mData = new ArrayList<>();
    private final Callback mCallback;
    private SelectionListener mSelectionListener;
    /** 是否处于多选模式；退出时自动清空选择。 */
    private boolean mSelectionMode = false;
    /** 多选模式下选中的记录时间戳。 */
    private final Set<Long> mSelectedTimestamps = new HashSet<>();
    private final SimpleDateFormat mTimeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat mDateFormat = new SimpleDateFormat("MM-dd", Locale.getDefault());
    private final SimpleDateFormat mDateFormatWithYear = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    /** true 时右侧显示日期（非日期分组时用），false 显示时间（日期分组时用）。 */
    private boolean mShowDate = false;

    /** 词条（单词项）按出现顺序的记忆保留率百分比，0-100；无保留率记 0。 */
    private final List<Float> mItemRetentions = new ArrayList<>();
    /** 过渡动画起点（上次复习留存率），与 mItemRetentions 对齐。 */
    private final List<Float> mItemRetentionStarts = new ArrayList<>();
    /** RecyclerView position -> 词条在 mItemRetentions 中的序号（header 位置没有）。 */
    private final Map<Integer, Integer> mPositionToItem = new HashMap<>();
    /** 列表是否正在滚动：滚动中绑定的项不播动画。 */
    private boolean mScrolling = false;
    /**
     * 已经播过入场动画的卡片时间戳。
     * 用时间戳而不是 position：DiffUtil 更新后位置会变，按位置记会导致重复播放/漏播。
     */
    private final Set<Long> mSeenAnimItems = new HashSet<>();
    /** setShowDate 改变后需要整表重绑（右侧标签内容依赖该开关）。 */
    private boolean mShowDateChanged = false;

    /**
     * 单词 → [stage, lastReview, useAi, reviewCount, successCount, lastRetention]。
     * 由页面在后台线程一次性查询后注入，避免每次 setData 都在 UI 线程扫 word_review 全表。
     */
    private Map<String, long[]> mWordReviews = Collections.emptyMap();

    /** 释义 HTML → Spanned 解析缓存：滚动复用 item 时不必反复 fromHtml。 */
    private final LruCache<String, Spanned> mHtmlCache = new LruCache<>(256);

    /** 日期标签复用同一个 Calendar，避免每次绑定分配。 */
    private final Calendar mCalendar = Calendar.getInstance();
    /** 当前年份缓存（-1 表示未初始化）。 */
    private int mCurrentYear = -1;

    public HistoryAdapter(Callback callback) {
        mCallback = callback;
    }

    public void setSelectionListener(SelectionListener listener) {
        mSelectionListener = listener;
    }

    public boolean isSelectionMode() {
        return mSelectionMode;
    }

    /** 进入/退出多选模式；退出时清空选择。 */
    public void setSelectionMode(boolean enabled) {
        if (mSelectionMode == enabled) {
            return;
        }
        mSelectionMode = enabled;
        mSelectedTimestamps.clear();
        notifyDataSetChanged();
        notifySelectionChanged();
    }

    public int getSelectedCount() {
        return mSelectedTimestamps.size();
    }

    public boolean isSelected(long timestamp) {
        return mSelectedTimestamps.contains(timestamp);
    }

    /** 当前选中记录的时间戳快照。 */
    public Set<Long> getSelectedTimestamps() {
        return new HashSet<>(mSelectedTimestamps);
    }

    /** 当前列表中可见的记录（不含分组标题，已排除折叠组内记录）。 */
    public List<HistoryPOJO> getVisibleRecords() {
        List<HistoryPOJO> result = new ArrayList<>();
        for (Object o : mData) {
            if (o instanceof HistoryPOJO) {
                result.add((HistoryPOJO) o);
            }
        }
        return result;
    }

    /** 当前可见记录是否全部已选中；没有可见记录时返回 false。 */
    public boolean areAllVisibleSelected() {
        boolean hasRecord = false;
        for (Object o : mData) {
            if (o instanceof HistoryPOJO) {
                hasRecord = true;
                if (!mSelectedTimestamps.contains(((HistoryPOJO) o).getTimeStamp())) {
                    return false;
                }
            }
        }
        return hasRecord;
    }

    /** 切换单条记录的选择状态。 */
    public void toggleSelection(long timestamp) {
        if (!mSelectedTimestamps.remove(timestamp)) {
            mSelectedTimestamps.add(timestamp);
        }
        notifySelectionChanged();
    }

    /** 全选当前可见记录。 */
    public void selectAllVisible() {
        for (Object o : mData) {
            if (o instanceof HistoryPOJO) {
                mSelectedTimestamps.add(((HistoryPOJO) o).getTimeStamp());
            }
        }
        notifyDataSetChanged();
        notifySelectionChanged();
    }

    /** 清空全部选择。 */
    public void clearSelection() {
        if (mSelectedTimestamps.isEmpty()) {
            return;
        }
        mSelectedTimestamps.clear();
        notifyDataSetChanged();
        notifySelectionChanged();
    }

    /** 移除指定时间戳的选择（批量制作成功后保留失败项）。 */
    public void removeSelections(java.util.Collection<Long> timestamps) {
        if (timestamps == null || timestamps.isEmpty()) {
            return;
        }
        if (mSelectedTimestamps.removeAll(timestamps)) {
            notifyDataSetChanged();
            notifySelectionChanged();
        }
    }

    /** 刷新指定时间戳对应的列表项（批量制卡后 note id 变化，需要显示「已添加到 Anki」标识）。 */
    public void notifyRecordsChanged(java.util.Collection<Long> timestamps) {
        if (timestamps == null || timestamps.isEmpty()) {
            return;
        }
        for (int i = 0; i < mData.size(); i++) {
            Object o = mData.get(i);
            if (o instanceof HistoryPOJO
                    && timestamps.contains(((HistoryPOJO) o).getTimeStamp())) {
                notifyItemChanged(i);
            }
        }
    }

    /** 删除记录后清理已不存在的选择。 */
    public void retainSelections(Set<Long> timestamps) {
        if (timestamps == null) {
            timestamps = Collections.emptySet();
        }
        if (mSelectedTimestamps.retainAll(timestamps)) {
            notifyDataSetChanged();
            notifySelectionChanged();
        }
    }

    private void notifySelectionChanged() {
        if (mSelectionListener != null) {
            mSelectionListener.onSelectionChanged(mSelectedTimestamps.size());
        }
    }

    /**
     * 注入单词复习数据（必须在 {@link #applyData(List, DiffUtil.DiffResult)} 之前调用才生效）。
     * 数据加载放在后台线程，避免主线程做全表查询。
     */
    public void setWordReviews(Map<String, long[]> reviews) {
        mWordReviews = reviews == null ? Collections.<String, long[]>emptyMap() : reviews;
    }

    public void setShowDate(boolean showDate) {
        if (mShowDate != showDate) {
            mShowDate = showDate;
            mShowDateChanged = true;
        }
    }

    /** 列表滚动状态：滚动中绑定不播动画。 */
    public void setScrolling(boolean scrolling) {
        mScrolling = scrolling;
    }

    /** 当前列表快照（必须在主线程调用），供后台线程计算 Diff。 */
    public List<Object> snapshotData() {
        return new ArrayList<>(mData);
    }

    /** 整页重新加载后允许所有卡片重新播放入场动画。 */
    public void resetAnimationSeen() {
        mSeenAnimItems.clear();
    }

    /** 应用新列表：用后台算好的 Diff 精准更新，避免整表重绑。 */
    public void applyData(List<Object> data, DiffUtil.DiffResult diff) {
        mData.clear();
        if (data != null) {
            mData.addAll(data);
        }
        buildRetentionSequence();
        // 右侧标签依赖 setShowDate；该开关变化时内容比较发现不了，只能整表重绑
        if (mShowDateChanged || diff == null) {
            mShowDateChanged = false;
            notifyDataSetChanged();
        } else {
            diff.dispatchUpdatesTo(this);
        }
    }

    /** 同步应用（在调用线程计算 Diff）；页面正常路径应使用后台计算好的 {@link #calculateDiff}。 */
    public void setData(List<Object> data) {
        List<Object> old = snapshotData();
        List<Object> now = data == null ? Collections.emptyList() : data;
        applyData(data, calculateDiff(old, now));
    }

    /** 计算两份列表的差异（纯读，可放后台线程）。 */
    public static DiffUtil.DiffResult calculateDiff(List<Object> oldData, List<Object> newData) {
        return DiffUtil.calculateDiff(new DiffCallback(
                oldData == null ? Collections.emptyList() : oldData,
                newData == null ? Collections.emptyList() : newData));
    }

    /** DiffUtil 回调：卡片用 timestamp 作稳定标识，组头用 key。 */
    private static final class DiffCallback extends DiffUtil.Callback {
        private final List<Object> mOld;
        private final List<Object> mNew;

        DiffCallback(List<Object> oldData, List<Object> newData) {
            mOld = oldData;
            mNew = newData;
        }

        @Override
        public int getOldListSize() {
            return mOld.size();
        }

        @Override
        public int getNewListSize() {
            return mNew.size();
        }

        @Override
        public boolean areItemsTheSame(int oldPos, int newPos) {
            Object a = mOld.get(oldPos);
            Object b = mNew.get(newPos);
            if (a instanceof Header && b instanceof Header) {
                return TextUtils.equals(((Header) a).key, ((Header) b).key);
            }
            if (a instanceof HistoryPOJO && b instanceof HistoryPOJO) {
                return ((HistoryPOJO) a).getTimeStamp() == ((HistoryPOJO) b).getTimeStamp();
            }
            return false;
        }

        @Override
        public boolean areContentsTheSame(int oldPos, int newPos) {
            Object a = mOld.get(oldPos);
            Object b = mNew.get(newPos);
            if (a instanceof Header && b instanceof Header) {
                Header ha = (Header) a;
                Header hb = (Header) b;
                return ha.count == hb.count
                        && ha.collapsed == hb.collapsed
                        && TextUtils.equals(ha.title, hb.title);
            }
            if (a instanceof HistoryPOJO && b instanceof HistoryPOJO) {
                HistoryPOJO ha = (HistoryPOJO) a;
                HistoryPOJO hb = (HistoryPOJO) b;
                return eq(ha.getWord(), hb.getWord())
                        && eq(ha.getSentence(), hb.getSentence())
                        && eq(ha.getDefinition(), hb.getDefinition())
                        && eq(ha.getAiDefinition(), hb.getAiDefinition())
                        && eq(ha.getPreviewGroupId(), hb.getPreviewGroupId())
                        && eq(ha.getLanguage(), hb.getLanguage())
                        // 是否已保存到 Anki 会随制卡变化，列表项需要重新绑定
                        && ha.getNoteId() == hb.getNoteId();
            }
            return false;
        }

        private static boolean eq(String a, String b) {
            return a == null ? b == null : a.equals(b);
        }
    }

    /** 按词条出现顺序收集每个单词的保留率；header 不参与曲线。 */
    private void buildRetentionSequence() {
        mItemRetentions.clear();
        mItemRetentionStarts.clear();
        mPositionToItem.clear();
        Map<String, long[]> reviews = mWordReviews;
        long now = System.currentTimeMillis();
        int itemIndex = 0;
        for (int i = 0; i < mData.size(); i++) {
            Object o = mData.get(i);
            if (o instanceof HistoryPOJO) {
                mPositionToItem.put(i, itemIndex);
                HistoryPOJO h = (HistoryPOJO) o;
                mItemRetentions.add(retentionOf(h, reviews, now));
                mItemRetentionStarts.add(lastReviewRetentionOf(h, reviews));
                itemIndex++;
            }
        }
    }

    /**
     * 单个单词的记忆保留率百分比（波形用，不按复习次数门控）。
     * 复习次数 &lt; 5 时按 SM-2 名义留存率，&gt;= 5 时按二项式模型；从未复习为 0。
     */
    private float retentionOf(HistoryPOJO history, Map<String, long[]> reviews, long now) {
        long[] r = reviews.get(history.getWord());
        if (r == null) {
            return 0f;
        }
        int stage = (int) r[0];
        long last = r[1];
        int reviewCount = (int) r[3];
        int success = (int) r[4];
        double ret = RetentionModel.retention(stage, last, reviewCount, success, now);
        return Math.round(ret * 100f);
    }

    /** 过渡起点：上次复习前一刻的留存率（优先读已保存的 lastretention，未保存时退化为现算）。 */
    private float lastReviewRetentionOf(HistoryPOJO history, Map<String, long[]> reviews) {
        long[] r = reviews.get(history.getWord());
        if (r == null) {
            return 0f;
        }
        long saved = r[5];
        if (saved >= 0) {
            return saved;
        }
        // 未保存过（升级前旧数据 / 首次复习）：退化为「复习那一刻用当前 stage 算出的留存率」
        int stage = (int) r[0];
        long last = r[1];
        if (stage > 0 && last > 0) {
            int reviewCount = (int) r[3];
            int success = (int) r[4];
            double ret = RetentionModel.retention(stage, last, reviewCount, success, last);
            return Math.round(ret * 100f);
        }
        return 0f;
    }

    private String formatRightLabel(long timeStamp) {
        Date date = new Date(timeStamp);
        if (!mShowDate) {
            return mTimeFormat.format(date);
        }
        if (mCurrentYear < 0) {
            mCurrentYear = mCalendar.get(Calendar.YEAR);
        }
        mCalendar.setTime(date);
        if (mCalendar.get(Calendar.YEAR) == mCurrentYear) {
            return mDateFormat.format(date);
        }
        return mDateFormatWithYear.format(date);
    }

    /** 释义 HTML → Spanned（带缓存）。 */
    private Spanned htmlOf(String html) {
        Spanned cached = mHtmlCache.get(html);
        if (cached != null) {
            return cached;
        }
        Spanned parsed = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY);
        mHtmlCache.put(html, parsed);
        return parsed;
    }

    @Override
    public int getItemViewType(int position) {
        return mData.get(position) instanceof Header ? TYPE_HEADER : TYPE_ITEM;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new HeaderViewHolder(inflater.inflate(R.layout.item_history_header, parent, false));
        }
        return new ItemViewHolder(inflater.inflate(R.layout.item_history, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof HeaderViewHolder) {
            final Header header = (Header) mData.get(position);
            HeaderViewHolder headerHolder = (HeaderViewHolder) holder;
            headerHolder.tvDate.setText(header.title);
            headerHolder.tvCount.setText(holder.itemView.getContext()
                    .getString(R.string.str_group_card_count, header.count));
            // 视觉参照历史卡片区块：展开=主题色加粗，折叠=主题色 50% 变淡且常规字重
            android.content.Context ctx = holder.itemView.getContext();
            int primary = resolveThemeColor(ctx, android.R.attr.colorPrimary);
            int secondary = ctx.getResources().getColor(R.color.secondary_text);
            int faded = (primary & 0x00FFFFFF) | 0x80000000;
            int fadedSecondary = (secondary & 0x00FFFFFF) | 0x80000000;
            if (header.collapsed) {
                // 折叠：标题主题色常规字重（不淡化、不加粗），三角与计数作视觉区分
                headerHolder.tvIndicator.setText("▸");
                headerHolder.tvDate.setTextColor(primary);
                headerHolder.tvDate.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
                headerHolder.tvIndicator.setTextColor(faded);
                headerHolder.tvCount.setTextColor(fadedSecondary);
            } else {
                headerHolder.tvIndicator.setText("▾");
                headerHolder.tvDate.setTextColor(primary);
                headerHolder.tvDate.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                headerHolder.tvIndicator.setTextColor(primary);
                headerHolder.tvCount.setTextColor(secondary);
            }
            if (mOnHeaderClickListener != null) {
                holder.itemView.setOnClickListener(v ->
                        mOnHeaderClickListener.onHeaderClick(header.key));
            }
            if (mOnHeaderLongClickListener != null) {
                holder.itemView.setOnLongClickListener(v -> {
                    mOnHeaderLongClickListener.onHeaderLongClick(header.key);
                    return true;
                });
            }
        } else {
            ItemViewHolder itemHolder = (ItemViewHolder) holder;
            HistoryPOJO history = (HistoryPOJO) mData.get(position);
            itemHolder.tvWord.setText(history.getWord());
            itemHolder.tvTime.setText(formatRightLabel(history.getTimeStamp()));
            // 已保存到 Anki 的记录：在日期左侧显示标识（noteId > 0 表示有对应的 note）
            itemHolder.ivAnkiAdded.setVisibility(history.getNoteId() > 0 ? View.VISIBLE : View.GONE);
            itemHolder.cbSelect.setVisibility(mSelectionMode ? View.VISIBLE : View.GONE);
            itemHolder.cbSelect.setChecked(mSelectionMode
                    && mSelectedTimestamps.contains(history.getTimeStamp()));

            String sentence = history.getSentence();
            if (TextUtils.isEmpty(sentence)) {
                itemHolder.tvSentence.setVisibility(View.GONE);
            } else {
                itemHolder.tvSentence.setVisibility(View.VISIBLE);
                itemHolder.tvSentence.setText(sentence);
            }

            String definition = TextUtils.isEmpty(history.getAiDefinition())
                    ? history.getDefinition() : history.getAiDefinition();
            if (TextUtils.isEmpty(definition)) {
                itemHolder.tvDefinition.setVisibility(View.GONE);
            } else {
                itemHolder.tvDefinition.setVisibility(View.VISIBLE);
                itemHolder.tvDefinition.setText(
                        htmlOf(definition.replaceAll("\\s+", " ").trim()));
            }

            itemHolder.itemView.setOnClickListener(v -> {
                if (mSelectionMode) {
                    toggleSelection(history.getTimeStamp());
                    itemHolder.cbSelect.setChecked(mSelectedTimestamps.contains(history.getTimeStamp()));
                } else if (mCallback != null) {
                    mCallback.onItemClick(history);
                }
            });
            itemHolder.itemView.setOnLongClickListener(v -> {
                if (mSelectionMode) {
                    toggleSelection(history.getTimeStamp());
                    itemHolder.cbSelect.setChecked(mSelectedTimestamps.contains(history.getTimeStamp()));
                } else if (mCallback != null) {
                    mCallback.onItemLongClick(history);
                }
                return true;
            });

            // 波浪曲线：前前/前/当前/下一/下下一 的保留率 + 过渡动画起点
            Integer idx = mPositionToItem.get(position);
            if (idx != null) {
                int i = idx;
                float cur = mItemRetentions.get(i);
                float prev = i > 0 ? mItemRetentions.get(i - 1) : cur;
                float prevPrev = i > 1 ? mItemRetentions.get(i - 2) : prev;
                float next = i < mItemRetentions.size() - 1 ? mItemRetentions.get(i + 1) : cur;
                float nextNext = i < mItemRetentions.size() - 2 ? mItemRetentions.get(i + 2) : next;
                float curS = mItemRetentionStarts.get(i);
                float prevS = i > 0 ? mItemRetentionStarts.get(i - 1) : curS;
                float prevPrevS = i > 1 ? mItemRetentionStarts.get(i - 2) : prevS;
                float nextS = i < mItemRetentionStarts.size() - 1
                        ? mItemRetentionStarts.get(i + 1) : curS;
                float nextNextS = i < mItemRetentionStarts.size() - 2
                        ? mItemRetentionStarts.get(i + 2) : nextS;
                itemHolder.waveItem.setAnimStart(prevPrevS, prevS, curS, nextS, nextNextS);
                boolean animEnabled = Settings.getInstance(itemHolder.itemView.getContext())
                        .getHistoryWaveAnimEnable();
                // 只在「开关开启 + 未滚动 + 该卡片首次绑定」时播动画，滚动中/重复绑定都静态
                if (animEnabled && !mScrolling && mSeenAnimItems.add(history.getTimeStamp())) {
                    itemHolder.waveItem.setCurve(prevPrev, prev, cur, next, nextNext);
                } else {
                    itemHolder.waveItem.setCurveInstant(prevPrev, prev, cur, next, nextNext);
                }
            }
        }
    }

    @Override
    public int getItemCount() {
        return mData.size();
    }

    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        final TextView tvIndicator;
        final TextView tvDate;
        final TextView tvCount;

        HeaderViewHolder(@NonNull View itemView) {
            super(itemView);
            tvIndicator = itemView.findViewById(R.id.tv_header_indicator);
            tvDate = itemView.findViewById(R.id.tv_header_date);
            tvCount = itemView.findViewById(R.id.tv_header_count);
        }
    }

    static class ItemViewHolder extends RecyclerView.ViewHolder {
        final HistoryWaveItemView waveItem;
        final TextView tvWord;
        final TextView tvSentence;
        final TextView tvDefinition;
        final TextView tvTime;
        final ImageView ivAnkiAdded;
        final CheckBox cbSelect;

        ItemViewHolder(@NonNull View itemView) {
            super(itemView);
            waveItem = (HistoryWaveItemView) itemView;
            tvWord = itemView.findViewById(R.id.tv_history_word);
            tvSentence = itemView.findViewById(R.id.tv_history_sentence);
            tvDefinition = itemView.findViewById(R.id.tv_history_definition);
            tvTime = itemView.findViewById(R.id.tv_history_time);
            ivAnkiAdded = itemView.findViewById(R.id.iv_history_anki_added);
            cbSelect = itemView.findViewById(R.id.cb_history_select);
        }
    }
}
