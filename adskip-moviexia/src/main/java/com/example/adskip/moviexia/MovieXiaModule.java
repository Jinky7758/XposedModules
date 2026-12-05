package com.example.adskip.moviexia;

import android.app.Activity;
import android.view.MotionEvent;

import com.example.adskip.xposed.BaseModule;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedInterface.Chain;
import io.github.libxposed.api.XposedInterface.Hooker;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;

/**
 * 电影侠插播广告拦截模块（libxposed API 102）。
 *
 * <p>广告机制（运行时调用栈实测）：本 App 加了壳，真实代码在 so 脱壳后的 dex 里，
 * 广告由 VodDetailActivity.Emv() 启动，并由触摸事件（dispatchTouchEvent）触发。
 * onPackageLoaded 时加固类尚未加载，因此先 hook framework 层的 dispatchTouchEvent，
 * 在首次进入播放页（类已加载）时动态 hook Emv 并拦截执行。</p>
 */
public final class MovieXiaModule extends BaseModule {

    private final AtomicBoolean emvHooked = new AtomicBoolean(false);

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
        try {
            // 关键：hook Activity.onResume，在播放页 resume 时【立即】装好所有广告拦截。
            // 调用栈实测：30秒广告在 onResume:189 触发；15秒广告由 XuVodDanmakuView.XW2 触发。
            // 必须在 proceed() 之前装好 hook，否则来不及。
            Method onResume = Activity.class.getDeclaredMethod("onResume");
            hookMethod(onResume).intercept(new Hooker() {
                @Override
                public Object intercept(Chain chain) throws Throwable {
                    Object act = chain.getThisObject();
                    if (act != null && act.getClass().getName().contains("VodDetailActivity")) {
                        installAdHooks(chain, act.getClass());
                    }
                    return chain.proceed();
                }
            });

            // 兜底：触摸路径（首次进播放页若 onResume 没抓到，触摸时补装）
            Method dispatchTouch = Activity.class.getDeclaredMethod("dispatchTouchEvent", MotionEvent.class);
            hookMethod(dispatchTouch).intercept(new Hooker() {
                @Override
                public Object intercept(Chain chain) throws Throwable {
                    Object act = chain.getThisObject();
                    if (act != null && act.getClass().getName().contains("VodDetailActivity")) {
                        installAdHooks(chain, act.getClass());
                    }
                    return chain.proceed();
                }
            });
            // 诊断：抓 xDan life pause 的调用栈，定位 15 秒视频广告的启动方法
            // 广告组件可能用 Log.e 的任一重载，三个都 hook
            hookLogForStack("e", String.class, String.class);
            hookLogForStack("e", String.class, String.class, Throwable.class);
            hookLogForStack("println", int.class, String.class, String.class);

            info("广告拦截 Hook 注册完成");
        } catch (Throwable t) {
            error("Hook 注册失败", t);
        }
    }

    private void hookLogForStack(String methodName, Class<?>... paramTypes) {
        try {
            Method m = android.util.Log.class.getDeclaredMethod(methodName, paramTypes);
            final boolean isPrintln = "println".equals(methodName);
            hookMethod(m).intercept(new Hooker() {
                @Override
                public Object intercept(Chain chain) throws Throwable {
                    java.util.List<Object> args = chain.getArgs();
                    int tagIdx = isPrintln ? 1 : 0;
                    int msgIdx = isPrintln ? 2 : 1;
                    String tag = args.size() > tagIdx && args.get(tagIdx) != null
                            ? String.valueOf(args.get(tagIdx)) : "";
                    String msg = args.size() > msgIdx && args.get(msgIdx) != null
                            ? String.valueOf(args.get(msgIdx)) : "";
                    if ("TTTT".equals(tag) && msg.contains("prepare")) {
                        StringBuilder sb = new StringBuilder();
                        for (StackTraceElement e : new Throwable().getStackTrace()) {
                            String cn = e.getClassName();
                            if (cn.contains("dyxia") || cn.contains("salmon") || cn.contains("XuAd")
                                    || cn.contains("doikki")) {
                                sb.append(cn).append(".").append(e.getMethodName())
                                  .append(":").append(e.getLineNumber()).append(" <- ");
                            }
                        }
                        info("[xDan栈:" + msg + "] " + sb);
                    }
                    return chain.proceed();
                }
            });
        } catch (Throwable t) {
            error("Log hook 失败: " + t.getMessage(), t);
        }
    }

    /** 首次进入播放页时安装所有广告拦截（此时加固 dex 已释放这些类） */
    private void installAdHooks(Chain chain, Class<?> vodCls) {
        if (!emvHooked.compareAndSet(false, true)) return;
        // 1. 30秒广告：VodDetailActivity.Emv()
        try {
            int n = 0;
            for (final Method m : vodCls.getDeclaredMethods()) {
                if ("Emv".equals(m.getName())) {
                    hookMethod(m).intercept(new Hooker() {
                        @Override
                        public Object intercept(Chain c) throws Throwable {
                            return defaultValue(m.getReturnType());
                        }
                    });
                    n++;
                }
            }
            info("Emv(30秒广告) hook 数: " + n);
        } catch (Throwable t) {
            error("Emv hook 失败: " + t.getMessage(), t);
        }

        // 2. 15秒广告：XuVodDanmakuView.XW2()（藏在弹幕组件里，DKPlayer 播放状态回调触发）
        try {
            ClassLoader cl = vodCls.getClassLoader();
            Class<?> danmakuCls = Class.forName(
                    "com.salmon.film.video.widget.component.XuVodDanmakuView", false, cl);
            int n = 0;
            for (final Method m : danmakuCls.getDeclaredMethods()) {
                if ("XW2".equals(m.getName())) {
                    hookMethod(m).intercept(new Hooker() {
                        @Override
                        public Object intercept(Chain c) throws Throwable {
                            return defaultValue(m.getReturnType());
                        }
                    });
                    n++;
                    info("XW2签名: " + m);
                }
            }
            info("XW2(15秒广告) hook 数: " + n);
        } catch (Throwable t) {
            error("XW2 hook 失败: " + t.getMessage(), t);
        }
    }

    /** 基本类型返回默认值，避免拦截后调用方拆箱 NPE */
    private static Object defaultValue(Class<?> t) {
        if (!t.isPrimitive()) return null;
        if (t == boolean.class) return false;
        if (t == char.class) return (char) 0;
        if (t == byte.class) return (byte) 0;
        if (t == short.class) return (short) 0;
        if (t == int.class) return 0;
        if (t == long.class) return 0L;
        if (t == float.class) return 0f;
        if (t == double.class) return 0d;
        return null;
    }
}
