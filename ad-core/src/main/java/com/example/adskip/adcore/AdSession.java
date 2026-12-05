package com.example.adskip.adcore;

import android.app.Activity;
import android.view.View;

import com.example.adskip.common.Reflects;
import com.example.adskip.common.Views;

/**
 * 一次广告检测/跳过的会话：绑定当前 Activity，负责识别广告与执行跳过。
 * 具体 App 的差异全部通过 AdConfig 注入，本类逻辑通用。
 */
public final class AdSession {

    private final AdConfig config;
    private final Activity activity;
    private View lastAdView;
    private long lastSkipTime;

    public AdSession(AdConfig config, Activity activity) {
        this.config = config;
        this.activity = activity;
    }

    /**
     * 检测并跳过插播广告。
     * @return true 表示本次确实执行了跳过动作
     */
    public boolean checkAndSkip() {
        View decor = activity.getWindow().getDecorView();

        // 1. 定位插播广告 View
        View adView = Views.findByClass(decor, config.adStartViewClass());
        if (!Views.isVisible(adView)) {
            if (lastAdView != null) lastAdView = null;
            return false;
        }

        // 2. 防抖
        long now = System.currentTimeMillis();
        if (adView == lastAdView && now - lastSkipTime < config.skipDebounceMs()) return false;
        lastAdView = adView;
        lastSkipTime = now;

        // 3. 隐藏广告 View
        try { adView.setVisibility(View.GONE); } catch (Throwable ignored) {}

        // 4. 找播放器并 seekTo
        skipPlayer(decor);
        return true;
    }

    /** 在 View 树里定位播放器并 seekTo 跳过 */
    private void skipPlayer(View decor) {
        View playerView = Views.findByClass(decor, config.playerViewClass());
        if (playerView == null) return;

        // 播放器实例可能在 View 的某个混淆字段里，遍历常见候选字段名
        String[] candidates = {"Ejd", "jZd", "NfS", "Of6", "Qjq", "Drb",
                "player", "mPlayer", "videoPlayer", "exoPlayer"};
        Object player = null;
        for (String name : candidates) {
            Object p = Reflects.field(playerView, name);
            if (p == null) continue;
            String cn = p.getClass().getName().toLowerCase();
            if (cn.contains("player") || cn.contains("exo") || cn.contains("ijk") || cn.contains("dkplayer")) {
                player = p;
                break;
            }
        }
        if (player == null) player = playerView; // 退而求其次：直接操作 View 本身

        Object pos = Reflects.call(player, "getCurrentPosition");
        if (pos instanceof Number) {
            long cur = ((Number) pos).longValue();
            Reflects.call(player, "seekTo", cur + config.skipDurationMs());
        }
    }
}
