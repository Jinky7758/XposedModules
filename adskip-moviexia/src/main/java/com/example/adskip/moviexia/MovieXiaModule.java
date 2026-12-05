package com.example.adskip.moviexia;

import android.app.Activity;

import com.example.adskip.adcore.AdSession;
import com.example.adskip.common.Poller;
import com.example.adskip.xposed.BaseModule;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface.Chain;
import io.github.libxposed.api.XposedInterface.Hooker;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;

/**
 * 电影侠插播广告跳过模块入口（libxposed API 102）。
 * 业务逻辑全部委托给公共框架，本类只负责接线。
 */
public final class MovieXiaModule extends BaseModule {

    private final Poller poller = new Poller()
            .interval(MovieXiaConfig.INSTANCE.pollIntervalMs());

    @Override
    protected String getTargetPackage() {
        return MovieXiaConfig.INSTANCE.targetPackage();
    }

    @Override
    protected String getLogTag() {
        return "AdSkipMovieXia";
    }

    @Override
    protected void onTargetPackage(PackageLoadedParam param) {
        ClassLoader loader = param.getDefaultClassLoader();
        try {
            Method onResume = Activity.class.getDeclaredMethod("onResume");
            Method onPause = Activity.class.getDeclaredMethod("onPause");
            onResume.setAccessible(true);
            onPause.setAccessible(true);

            hookMethod(onResume).intercept(new Hooker() {
                @Override
                public Object intercept(Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    onActivityResume(chain.getThisObject());
                    return result;
                }
            });

            hookMethod(onPause).intercept(new Hooker() {
                @Override
                public Object intercept(Chain chain) throws Throwable {
                    poller.stop();
                    return chain.proceed();
                }
            });

            info("Hook 注册完成");
        } catch (Throwable t) {
            error("Hook 注册失败", t);
        }
    }

    /** 视频播放页进入时启动轮询，其他页面停止 */
    private void onActivityResume(Object activityObj) {
        if (!(activityObj instanceof Activity)) return;
        String name = activityObj.getClass().getName();
        boolean isPlayerPage = name.contains("VodDetail") || name.contains("VodPlayer")
                || name.contains("PlayActivity") || name.contains("player");
        if (!isPlayerPage) {
            poller.stop();
            return;
        }
        final AdSession session = new AdSession(MovieXiaConfig.INSTANCE, (Activity) activityObj);
        poller.task(() -> {
            if (session.checkAndSkip()) debug("已跳过一次插播广告");
        }).start();
        info("检测到播放页，启动广告检测: " + name);
    }
}
