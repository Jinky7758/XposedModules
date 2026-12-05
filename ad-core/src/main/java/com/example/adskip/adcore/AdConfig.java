package com.example.adskip.adcore;

/**
 * 广告跳过配置接口：业务模块实现它来描述"目标 App 的广告特征"。
 * 框架其余部分与具体 App 无关，可复用。
 */
public interface AdConfig {

    /** 目标包名 */
    String targetPackage();

    /** 插播广告 View 的完整类名（可见即判定为插播广告） */
    String adStartViewClass();

    /** 暂停广告 View 的完整类名（仅用于区分，不处理） */
    String adPauseViewClass();

    /** 播放器 View 的完整类名 */
    String playerViewClass();

    /** 跳过时长（毫秒） */
    default long skipDurationMs() {
        return 16000L;
    }

    /** 检测轮询间隔（毫秒） */
    default long pollIntervalMs() {
        return 500L;
    }

    /** 同一广告的跳过防抖时间（毫秒） */
    default long skipDebounceMs() {
        return 3000L;
    }
}
