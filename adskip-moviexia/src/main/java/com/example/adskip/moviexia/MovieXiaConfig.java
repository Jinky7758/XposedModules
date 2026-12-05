package com.example.adskip.moviexia;

import com.example.adskip.adcore.AdConfig;

/**
 * 电影侠的广告特征配置。
 * 新增其他 App 的模块时，只需照此实现一份 AdConfig，框架代码零改动。
 */
public final class MovieXiaConfig implements AdConfig {

    public static final MovieXiaConfig INSTANCE = new MovieXiaConfig();

    private MovieXiaConfig() {}

    @Override public String targetPackage() {
        return "com.dyxiaD14045261114.t190236";
    }

    @Override public String adStartViewClass() {
        return "com.salmon.film.video.widget.component.XuAdStartView";
    }

    @Override public String adPauseViewClass() {
        return "com.salmon.film.video.widget.component.XuAdPauseView";
    }

    @Override public String playerViewClass() {
        return "com.salmon.film.video.widget.player.VodVideoView";
    }

    @Override public long skipDurationMs() {
        return 16000L;
    }

    @Override public long pollIntervalMs() {
        return 500L;
    }
}
