package com.mmjang.ankihelper.data.database;

/** 一条字幕整理标记（已整理的字幕轨）。 */
public class SubtitleIndexMarkRow {
    private final String bvid;
    private final long cid;
    private final String trackId;
    private final int cueCount;
    private final long indexedAt;

    public SubtitleIndexMarkRow(String bvid, long cid, String trackId, int cueCount, long indexedAt) {
        this.bvid = bvid == null ? "" : bvid;
        this.cid = cid;
        this.trackId = trackId == null ? "" : trackId;
        this.cueCount = cueCount;
        this.indexedAt = indexedAt;
    }

    public String getBvid() {
        return bvid;
    }

    public long getCid() {
        return cid;
    }

    public String getTrackId() {
        return trackId;
    }

    public int getCueCount() {
        return cueCount;
    }

    public long getIndexedAt() {
        return indexedAt;
    }
}
