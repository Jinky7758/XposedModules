package com.example.adskip.xposed;

import android.util.Log;

import java.lang.reflect.Executable;
import java.util.Locale;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;

/**
 * 所有业务 Xposed 模块的公共基类（基于 libxposed API 102）。
 *
 * <p>封装：统一日志、按目标包名分发、Hook 辅助。
 * 业务模块只需继承本类，覆写 {@link #onTargetPackage(PackageLoadedParam)} 即可，
 * 无需关心框架版本差异与 Hook 注册细节。</p>
 */
public abstract class BaseModule extends XposedModule {

    protected abstract String getTargetPackage();
    protected abstract String getLogTag();

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        log(Log.INFO, getLogTag(), String.format(Locale.getDefault(),
                "模块加载: %s (框架 %s %s, API %d)",
                param.getProcessName(), getFrameworkName(), getFrameworkVersion(), getApiVersion()));
    }

    @Override
    public void onPackageLoaded(PackageLoadedParam param) {
        String pkg = param.getPackageName();
        if (getTargetPackage().equals(pkg)) {
            log(Log.INFO, getLogTag(), "目标包已加载: " + pkg);
            try {
                onTargetPackage(param);
            } catch (Throwable t) {
                log(Log.ERROR, getLogTag(), "onTargetPackage 失败", t);
            }
        }
    }

    /** 目标包加载时由子类实现具体 Hook 逻辑 */
    protected abstract void onTargetPackage(PackageLoadedParam param);

    /** 统一日志快捷方法（走 libxposed 的 log，能被框架正确收集） */
    protected void info(String msg) {
        log(Log.INFO, getLogTag(), msg);
    }

    protected void debug(String msg) {
        log(Log.DEBUG, getLogTag(), msg);
    }

    protected void error(String msg, Throwable t) {
        log(Log.ERROR, getLogTag(), msg, t);
    }

    /** Hook 一个方法（libxposed 102 风格），返回 Hooker 供链式调用 */
    protected XposedInterface.HookBuilder hookMethod(Executable method) {
        return hook(method);
    }
}
