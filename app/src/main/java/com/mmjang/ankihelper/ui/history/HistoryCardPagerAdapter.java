package com.mmjang.ankihelper.ui.history;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.viewpager.widget.PagerAdapter;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.history.HistoryPOJO;

import java.util.List;

/**
 * 历史卡片的经典 ViewPager 适配器。
 * 复用 {@link HistoryCardAdapter} 的卡片绑定逻辑，页面内长按选词由 TextView 自己接管，
 * 不会与 ViewPager 的左右翻页冲突。
 */
public class HistoryCardPagerAdapter extends PagerAdapter {

    private final Activity mActivity;
    private final List<HistoryPOJO> mList;
    private final HistoryCardAdapter mCardAdapter;

    public HistoryCardPagerAdapter(Activity activity, List<HistoryPOJO> list,
                                   HistoryCardAdapter.SpeakListener speakListener) {
        mActivity = activity;
        mList = list;
        mCardAdapter = new HistoryCardAdapter(activity, list, speakListener);
        // 卡片内容（AI 释义 / AI 按钮结果）变化时，重建可见页面
        mCardAdapter.setRefreshCallback(position -> notifyDataSetChanged());
    }

    @Override
    public int getCount() {
        return mList == null ? 0 : mList.size();
    }

    @Override
    public boolean isViewFromObject(@NonNull View view, @NonNull Object object) {
        return view == object;
    }

    @NonNull
    @Override
    public Object instantiateItem(@NonNull ViewGroup container, int position) {
        View view = LayoutInflater.from(mActivity).inflate(R.layout.item_history_card, container, false);
        HistoryCardAdapter.CardViewHolder holder = new HistoryCardAdapter.CardViewHolder(view);
        mCardAdapter.bindCard(holder, position);
        container.addView(view);
        return view;
    }

    @Override
    public void destroyItem(@NonNull ViewGroup container, int position, @NonNull Object object) {
        container.removeView((View) object);
    }

    @Override
    public int getItemPosition(@NonNull Object object) {
        return POSITION_NONE; // notifyDataSetChanged 时重建页面
    }

    HistoryPOJO getItem(int position) {
        return mCardAdapter.getItem(position);
    }

    void removeAt(int position) {
        mCardAdapter.removeItem(position);
    }

    /** 卡片显示时通知内部适配器（触发首次自动获取等）。 */
    void onCardShown(int position) {
        mCardAdapter.onCardShown(position);
    }

    /** 按时间戳找卡片在列表中的位置，找不到返回 -1。 */
    int findPositionByTimestamp(long timestamp) {
        return mCardAdapter.findPositionByTimestamp(timestamp);
    }

    /** 单击快速切换当前卡片的预览项组（在当前组与最近使用的组之间）。 */
    void quickSwitchGroup(int position) {
        HistoryPOJO history = mCardAdapter.getItem(position);
        if (history != null) {
            mCardAdapter.quickSwitchGroup(history, position);
        }
    }

    /** 长按打开当前卡片的预览项组选择对话框。 */
    void showSwitchGroupDialog(int position) {
        HistoryPOJO history = mCardAdapter.getItem(position);
        if (history != null) {
            mCardAdapter.showSwitchGroupDialog(history, position);
        }
    }

    /** 打开当前卡片的「指定语言」对话框。 */
    void showLanguageDialog(int position) {
        HistoryPOJO history = mCardAdapter.getItem(position);
        if (history != null) {
            mCardAdapter.showLanguageDialog(history, position);
        }
    }
}
