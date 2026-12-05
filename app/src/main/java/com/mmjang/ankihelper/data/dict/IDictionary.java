package com.mmjang.ankihelper.data.dict;

import android.content.Context;
import android.widget.ListAdapter;

import java.util.List;
import java.util.function.Consumer;

/**
 * Created by liao on 2017/4/13.
 */

public interface IDictionary {
    String getDictionaryName();

    int getLanguageType();

    String getAudioUrl();
    boolean isExistAudioUrl();
    boolean setAudioUrl(String audioUrl);

    String getIntroduction();

    String[] getExportElementsList();

    List<Definition> wordLookup(String key);

    default void wordLookupStream(String key, Consumer<Definition> onResult, Runnable onComplete) {
        List<Definition> all = wordLookup(key);
        for (Definition def : all) {
            onResult.accept(def);
        }
        onComplete.run();
    }

    ListAdapter getAutoCompleteAdapter(Context context, int layout);
}
