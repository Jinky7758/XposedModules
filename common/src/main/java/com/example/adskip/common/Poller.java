package com.example.adskip.common;

import android.os.Handler;
import android.os.Looper;

/**
 * 主线程定时轮询器：进入页面开始、离开页面停止，带防抖。
 * 广告检测等"需要持续观察 UI 状态"的场景通用。
 */
public final class Poller {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable task;
    private long intervalMs = 500;
    private boolean running = false;

    public Poller interval(long ms) {
        this.intervalMs = ms;
        return this;
    }

    public Poller task(Runnable r) {
        this.task = r;
        return this;
    }

    /** 开始轮询（重复调用不会叠加任务） */
    public synchronized void start() {
        stop();
        if (task == null) return;
        running = true;
        handler.post(new Runnable() {
            @Override public void run() {
                if (!running) return;
                try { task.run(); } catch (Throwable ignored) {}
                handler.postDelayed(this, intervalMs);
            }
        });
    }

    /** 停止轮询 */
    public synchronized void stop() {
        running = false;
        handler.removeCallbacksAndMessages(null);
    }

    public boolean isRunning() {
        return running;
    }
}
