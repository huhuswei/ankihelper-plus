package com.mmjang.ankihelper.data.database;

/**
 * 视频词典的一条命中：某个单词出现在某条字幕轨的某一句里。
 * 时间与 bvid/cid 一起构成可定位的播放链接。
 */
public class SubtitleWordHit {
    private final String word;
    private final String sentence;
    private final String bvid;
    private final long cid;
    private final long fromMs;
    private final long toMs;
    private final String trackTitle;
    private final String trackKind;

    public SubtitleWordHit(String word, String sentence, String bvid, long cid,
                           long fromMs, long toMs, String trackTitle, String trackKind) {
        this.word = word == null ? "" : word;
        this.sentence = sentence == null ? "" : sentence;
        this.bvid = bvid == null ? "" : bvid;
        this.cid = cid;
        this.fromMs = fromMs;
        this.toMs = toMs;
        this.trackTitle = trackTitle == null ? "" : trackTitle;
        this.trackKind = trackKind == null ? "" : trackKind;
    }

    public String getWord() {
        return word;
    }

    public String getSentence() {
        return sentence;
    }

    public String getBvid() {
        return bvid;
    }

    public long getCid() {
        return cid;
    }

    public long getFromMs() {
        return fromMs;
    }

    public long getToMs() {
        return toMs;
    }

    public String getTrackTitle() {
        return trackTitle;
    }

    public String getTrackKind() {
        return trackKind;
    }
}
