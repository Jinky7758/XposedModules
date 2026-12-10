package com.example.adskip.v2vpn;

import android.app.Activity;
import android.app.Service;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.TextView;

import com.example.adskip.xposed.BaseModule;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.FindField;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.enums.MatchType;
import org.luckypray.dexkit.query.enums.StringMatchType;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.FieldMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import io.github.libxposed.api.XposedInterface.Chain;
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam;

/**
 * V2VPN 优化增强模块（libxposed API 102）。
 *
 * <p>功能与参考项目 VXVPN 保持一致：去广告、无限高速流量、精简界面、优化文本、
 * 应用列表加载状态、白名单仅断开可设、启用/禁用较少的一方置顶。</p>
 *
 * <p>目标 App 大部分业务类被 R8 混淆，因此用 DexKit 按字符串/字段/签名定位；
 * DexKit 不可用时回退到已验证的混淆类名（对应 V2VPN 26.11.30）。</p>
 */
public class V2vpnEnhanceModule extends BaseModule {

    private static final String TARGET = "com.wrongchao.v2vpn";
    private static final String TAG = "V2vpnEnhance";

    private ClassLoader cl;
    private Resources res;
    private Activity mainActivity;
    private Service vpnService;
    private int appCount;
    private DexKitBridge bridge;
    private boolean dexkitReady;

    // 防止 setChecked 在 onCheckedChanged 内递归触发
    private final ThreadLocal<Boolean> revertingSwitch = ThreadLocal.withInitial(() -> false);

    @Override
    protected String getTargetPackage() {
        return TARGET;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    private void log(String msg) {
        Log.d(TAG, msg);
        System.out.println(TAG + ": " + msg);
    }

    private void logError(String msg, Throwable t) {
        Log.e(TAG, msg, t);
        log(msg + " " + Log.getStackTraceString(t));
    }

    // ------------------------------------------------------------------
    // Hook 封装：libxposed 102 只有 intercept，这里模拟 before/after/replace
    // ------------------------------------------------------------------

    @FunctionalInterface
    private interface Before {
        void call(Chain chain) throws Throwable;
    }

    @FunctionalInterface
    private interface After {
        void call(Chain chain) throws Throwable;
    }

    @FunctionalInterface
    private interface Replace {
        Object call(Chain chain) throws Throwable;
    }

    @FunctionalInterface
    private interface FallbackMethod {
        Method get() throws Exception;
    }

    @FunctionalInterface
    private interface FallbackClass {
        Class<?> get() throws Exception;
    }

    @FunctionalInterface
    private interface FallbackField {
        Field get() throws Exception;
    }

    private void before(Method m, Before cb) {
        try {
            hookMethod(m).intercept(chain -> {
                try {
                    cb.call(chain);
                } catch (Throwable t) {
                    logError("before 回调异常 " + m, t);
                }
                return chain.proceed();
            });
        } catch (Throwable t) {
            logError("注册 before hook 失败 " + m, t);
        }
    }

    private void after(Method m, After cb) {
        try {
            hookMethod(m).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    cb.call(chain);
                } catch (Throwable t) {
                    logError("after 回调异常 " + m, t);
                }
                return result;
            });
        } catch (Throwable t) {
            logError("注册 after hook 失败 " + m, t);
        }
    }

    private void replace(Method m, Replace cb) {
        try {
            hookMethod(m).intercept(chain -> {
                try {
                    return cb.call(chain);
                } catch (Throwable t) {
                    logError("replace 回调异常 " + m, t);
                    return null;
                }
            });
        } catch (Throwable t) {
            logError("注册 replace hook 失败 " + m, t);
        }
    }

    // ------------------------------------------------------------------
    // DexKit 匹配 + 混淆名回退
    // ------------------------------------------------------------------

    private void initDexKit(PackageLoadedParam param) {
        try {
            System.loadLibrary("dexkit");
            bridge = DexKitBridge.create(param.getApplicationInfo().sourceDir);
            dexkitReady = bridge != null;
            log("DexKit 初始化" + (dexkitReady ? "成功" : "失败，使用混淆名回退"));
        } catch (Throwable t) {
            dexkitReady = false;
            log("DexKit 初始化失败，使用混淆名回退: " + t);
        }
    }

    private Class<?> matchClass(Consumer<ClassMatcher> matcher, FallbackClass fallback) {
        if (dexkitReady) {
            try {
                ClassMatcher cm = ClassMatcher.create();
                matcher.accept(cm);
                Class<?> result = bridge.findClass(FindClass.create().matcher(cm)).single().getInstance(cl);
                log("DexKit 匹配类: " + result.getName());
                return result;
            } catch (Throwable t) {
                log("DexKit 匹配类失败，尝试回退: " + t);
            }
        }
        try {
            return fallback.get();
        } catch (Throwable t) {
            logError("类回退匹配失败", t);
            return null;
        }
    }

    private Method matchMethod(Consumer<MethodMatcher> matcher, FallbackMethod fallback) {
        if (dexkitReady) {
            try {
                MethodMatcher mm = MethodMatcher.create();
                matcher.accept(mm);
                Method result = bridge.findMethod(FindMethod.create().matcher(mm)).single().getMethodInstance(cl);
                log("DexKit 匹配方法: " + result);
                return result;
            } catch (Throwable t) {
                log("DexKit 匹配方法失败，尝试回退: " + t);
            }
        }
        try {
            return fallback.get();
        } catch (Throwable t) {
            logError("方法回退匹配失败", t);
            return null;
        }
    }

    private Field matchField(Consumer<FieldMatcher> matcher, FallbackField fallback) {
        if (dexkitReady) {
            try {
                FieldMatcher fm = FieldMatcher.create();
                matcher.accept(fm);
                Field result = bridge.findField(FindField.create().matcher(fm)).single().getFieldInstance(cl);
                log("DexKit 匹配字段: " + result);
                return result;
            } catch (Throwable t) {
                log("DexKit 匹配字段失败，尝试回退: " + t);
            }
        }
        try {
            return fallback.get();
        } catch (Throwable t) {
            logError("字段回退匹配失败", t);
            return null;
        }
    }

    private Method declaredMethod(Class<?> owner, String name, Class<?>... params) throws NoSuchMethodException {
        Method m = owner.getDeclaredMethod(name, params);
        m.setAccessible(true);
        return m;
    }

    private Method firstMethod(Class<?> owner, String name, int paramCount) throws NoSuchMethodException {
        for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == paramCount) {
                    m.setAccessible(true);
                    return m;
                }
            }
        }
        throw new NoSuchMethodException(owner.getName() + "." + name + "(" + paramCount + " params)");
    }

    private Class<?> optClass(String name) {
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable t) {
            return null;
        }
    }

    private Method optDeclaredMethod(Class<?> owner, String name, Class<?>... params) {
        try {
            return owner == null ? null : declaredMethod(owner, name, params);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 反射 / 资源工具
    // ------------------------------------------------------------------

    private int id(String name) {
        return id("id", name);
    }

    private int id(String type, String name) {
        if (res == null || mainActivity == null) return 0;
        return res.getIdentifier(name, type, TARGET);
    }

    private View view(String name) {
        int id = id(name);
        return id == 0 || mainActivity == null ? null : mainActivity.findViewById(id);
    }

    private void setText(String idName, String text) {
        View v = view(idName);
        if (v instanceof TextView) {
            ((TextView) v).setText(text);
        }
    }

    private String targetText(String name) {
        int id = id("string", name);
        if (id == 0) return "";
        try {
            return res.getString(id);
        } catch (Throwable t) {
            return "";
        }
    }

    /** 模块自己的替换文案，跟随系统语言 */
    private static String text(String key) {
        boolean zh = Locale.getDefault().getLanguage().startsWith("zh");
        switch (key) {
            case "remain_summary":
                return zh ? "高速节点\n无限流量" : "High-speed Node\nUnlimited traffic";
            case "free_tag":
                return zh ? "免费" : "Free";
            case "snackbar_disconnect_before_turn_switch":
                return zh ? "请先断开连接再设置名单" : "Disconnect and turn the switch again.";
            case "snackbar_connect_failure":
                return zh ? "连接失败" : "Connection failed.";
            case "menu_app_list":
                return zh ? "白名单" : "Apps using VPN";
            case "menu_tooltip":
                return zh ? "设置" : "Whitelist";
            case "header_switch":
                return zh ? "全体开关" : "Switch for all apps";
            case "header_loading":
                return zh ? "加载中…" : "Loading...";
            case "header_failed":
                return zh ? "加载失败，请检查是否已授予读取应用列表权限"
                        : "Failed to load apps. The permission to get installed apps needs to be granted.";
            default:
                return "";
        }
    }

    private static Object getField(Object target, Field field) {
        try {
            field.setAccessible(true);
            return field.get(target);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void setField(Object target, Field field, Object value) {
        try {
            field.setAccessible(true);
            field.set(target, value);
        } catch (Throwable ignored) {
        }
    }

    private static boolean getBool(Object target, Field field) {
        Object value = getField(target, field);
        return value instanceof Boolean && (Boolean) value;
    }

    private static Object invoke(Object target, Method method, Object... args) {
        try {
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object invokeStatic(Method method, Object... args) {
        return invoke(null, method, args);
    }

    // ------------------------------------------------------------------
    // 入口
    // ------------------------------------------------------------------

    @Override
    protected void onTargetPackage(PackageLoadedParam param) {
        cl = param.getDefaultClassLoader();
        log("onTargetPackage: " + param.getPackageName() + ", classLoader=" + cl);
        initDexKit(param);
        try {
            installHooks();
            log("V2VPN 增强功能已全部注册");
        } catch (Throwable t) {
            logError("安装 Hook 失败", t);
        } finally {
            if (bridge != null) {
                try {
                    bridge.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void installHooks() throws Exception {
        final Class<?> homeFrag = Class.forName("com.wrongchao.v2vpn.ui.home.HomeFragment", false, cl);
        final Class<?> blackListFrag = Class.forName("com.wrongchao.v2vpn.ui.appblacklist.AppBlackListFragment", false, cl);

        // ===== 1. 去广告：把广告开关方法直接置为 false =====
        Method adGate = matchMethod(
                m -> m.addUsingString("consentInformation").returnType(boolean.class),
                () -> declaredMethod(Class.forName("i6", false, cl), "a"));
        if (adGate != null) {
            replace(adGate, chain -> false);
            log("去广告 Hook 已注册: " + adGate);
        }

        // ===== 2. 无限高速流量：剩余流量 getter 返回 -1 =====
        Method trafficGetter = matchMethod(
                m -> m.addUsingField(FieldMatcher.create().name("remainTrafficBytes_")).returnType(long.class),
                () -> declaredMethod(Class.forName("ji3", false, cl), "v"));
        if (trafficGetter != null) {
            replace(trafficGetter, chain -> -1L);
            log("无限流量 Hook 已注册: " + trafficGetter);
        }

        // ===== 3. 精简界面 + MainActivity 初始化 =====
        Class<?> mainAct = Class.forName(TARGET + ".MainActivity", false, cl);
        Method onCreate = declaredMethod(mainAct, "onCreate", Bundle.class);
        after(onCreate, chain -> {
            mainActivity = (Activity) chain.getThisObject();
            res = mainActivity.getResources();
            View drawer = view("drawer_layout");
            if (drawer != null) {
                invoke(drawer, firstMethod(drawer.getClass(), "setDrawerLockMode", 1), 1);
            }
            log("MainActivity.onCreate: 抽屉已锁定");
        });

        // 主页流量区域文案
        Method updateTraffic = matchMethod(
                m -> m.declaredClass(homeFrag).addUsingString("updateRemainTrafficView", StringMatchType.Equals),
                () -> firstMethod(homeFrag, "U", 1));
        if (updateTraffic != null) {
            after(updateTraffic, chain -> {
                setText("remain_traffic", "∞");
                setText("remain_summary", text("remain_summary"));
                View adsText = view("ads_text");
                if (adsText != null) adsText.setVisibility(View.GONE);
                View freeTag = view("free_tag");
                if (freeTag != null) freeTag.post(() -> setText("free_tag", text("free_tag")));
            });
            log("主页文案 Hook 已注册: " + updateTraffic);
        }

        // 菜单点击：把“流量/商店”入口改为白名单
        Class<?> menuListener = matchClass(
                c -> c.addMethod(MethodMatcher.create().name("onMenuItemClick"))
                        .addField(FieldMatcher.create().type(homeFrag)),
                () -> Class.forName("pa1", false, cl));
        Field fragField = matchField(
                f -> f.declaredClass(menuListener).type(homeFrag),
                () -> menuListener.getDeclaredField("b"));
        Class<?> baseFragment = matchClass(
                c -> c.addMethod(MethodMatcher.create().name("onCreateContextMenu")),
                () -> Class.forName("p11", false, cl));
        Class<?> navController = matchClass(
                c -> c.addUsingString("destination found"),
                () -> Class.forName("f62", false, cl));
        Class<?> navOptions = matchClass(
                c -> c.addUsingString("restoreState"),
                () -> Class.forName("i62", false, cl));
        Method getNavController = matchMethod(
                m -> m.paramTypes(baseFragment).returnType(navController),
                () -> declaredMethod(Class.forName("mk4", false, cl), "l", baseFragment));
        Method navigate = matchMethod(
                m -> m.declaredClass(navController).paramTypes(int.class, navOptions),
                () -> firstMethod(navController, "c", 2));
        Method onMenuItemClick = optDeclaredMethod(menuListener, "onMenuItemClick", MenuItem.class);
        if (onMenuItemClick != null && fragField != null && getNavController != null && navigate != null) {
            replace(onMenuItemClick, chain -> {
                Object fragment = getField(chain.getThisObject(), fragField);
                Object controller = invokeStatic(getNavController, fragment);
                int destId = id("nav_app_blacklist");
                if (destId != 0) invoke(controller, navigate, destId, null);
                return true;
            });
            log("白名单入口 Hook 已注册");
        }

        // Toolbar：去掉返回箭头、精简菜单、改标题、拦截“评价我们”
        // 本模块不依赖 appcompat，按类名反射获取目标 App 使用的 Toolbar
        Class<?> toolbarCls = optClass("androidx.appcompat.widget.Toolbar");
        Method setNavigationIcon = optDeclaredMethod(toolbarCls, "setNavigationIcon", Drawable.class);
        if (setNavigationIcon != null) {
            replace(setNavigationIcon, chain -> null);
        }
        Method setTitle = optDeclaredMethod(toolbarCls, "setTitle", CharSequence.class);
        if (setTitle != null) {
            hookMethod(setTitle).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                if (args.length > 0 && args[0] != null
                        && args[0].toString().equals(targetText("menu_app_list"))) {
                    args[0] = text("menu_app_list");
                }
                return chain.proceed(args);
            });
        }
        Method onCreateOptionsMenu = matchMethod(
                m -> m.declaredClass(homeFrag).paramTypes(Menu.class, MenuInflater.class),
                () -> declaredMethod(homeFrag, "onCreateOptionsMenu", Menu.class, MenuInflater.class));
        if (onCreateOptionsMenu != null) {
            after(onCreateOptionsMenu, chain -> {
                Menu menu = (Menu) chain.getArg(0);
                if (menu == null) return;
                MenuItem store = menu.findItem(id("menu_store"));
                if (store != null) {
                    int iconId = id("drawable", "ic_menu_manage");
                    if (iconId != 0) {
                        store.setIcon(iconId);
                        if (store.getIcon() != null) store.getIcon().mutate().setTint(Color.WHITE);
                    }
                    store.setTooltipText(text("menu_tooltip"));
                }
                MenuItem share = menu.findItem(id("menu_share"));
                if (share != null) share.setVisible(false);
            });
            log("菜单精简 Hook 已注册");
        }
        if (navigate != null) {
            hookMethod(navigate).intercept(chain -> {
                int rateId = id("nav_rate_us");
                if (rateId != 0 && !chain.getArgs().isEmpty()
                        && chain.getArg(0) instanceof Integer && (Integer) chain.getArg(0) == rateId) {
                    return null;
                }
                return chain.proceed();
            });
        }

        // ===== 4. 文本优化 + 5. 白名单断连限制 =====
        Class<?> service = Class.forName("com.wrongchao.v2vpn.service.SeTunnelVpnService", false, cl);
        Class<?> snackbar = matchClass(
                c -> c.addUsingString("suitable parent"),
                () -> Class.forName("v43", false, cl));
        Field connectStatus = matchField(
                f -> f.declaredClass(service).type(boolean.class),
                () -> service.getDeclaredField("d"));
        Method makeSnackbar = matchMethod(
                m -> m.declaredClass(snackbar).returnType(snackbar),
                () -> declaredMethod(snackbar, "f", View.class, CharSequence.class));
        Method showSnackbar = matchMethod(
                m -> m.declaredClass(snackbar).paramCount(0)
                        .modifiers(Modifier.PUBLIC | Modifier.FINAL, MatchType.Equals),
                () -> declaredMethod(snackbar, "g"));

        Method serviceOnCreate = optDeclaredMethod(service, "onCreate");
        if (serviceOnCreate != null) {
            after(serviceOnCreate, chain -> vpnService = (Service) chain.getThisObject());
        }

        if (dexkitReady) {
            try {
                bridge.findMethod(FindMethod.create()
                                .matcher(MethodMatcher.create().name("onCheckedChanged")))
                        .forEach(data -> {
                            try {
                                installSwitchGuard(data.getMethodInstance(cl), connectStatus, makeSnackbar, showSnackbar);
                            } catch (Throwable t) {
                                log("跳过 onCheckedChanged: " + t);
                            }
                        });
            } catch (Throwable t) {
                log("DexKit 枚举 onCheckedChanged 失败: " + t);
            }
        }
        if (!dexkitReady) {
            for (String name : new String[]{"ed", "id"}) {
                Class<?> c = optClass(name);
                Method m = optDeclaredMethod(c, "onCheckedChanged", CompoundButton.class, boolean.class);
                if (m != null) installSwitchGuard(m, connectStatus, makeSnackbar, showSnackbar);
            }
        }

        // Snackbar 文案替换
        if (makeSnackbar != null) {
            hookMethod(makeSnackbar).intercept(chain -> {
                Object[] args = chain.getArgs().toArray();
                if (args.length > 1 && args[1] != null
                        && args[1].toString().equals(targetText("snackbar_tarffic_overflow"))) {
                    args[1] = text("snackbar_connect_failure");
                }
                return chain.proceed(args);
            });
        }

        // ===== 6. 启用/禁用较少的一方置顶 =====
        Class<?> appItem = matchClass(c -> c.addUsingString("AppItem"), () -> Class.forName("fd", false, cl));
        FieldMatcher enabledFieldMatcher = FieldMatcher.create()
                .declaredClass(appItem).type(boolean.class)
                .modifiers(Modifier.PUBLIC, MatchType.Equals);
        Field enabledField = matchField(
                f -> f.declaredClass(appItem).type(boolean.class)
                        .modifiers(Modifier.PUBLIC, MatchType.Equals),
                () -> appItem.getDeclaredField("d"));
        Class<?> appListAdapter = matchClass(
                c -> c.addMethod(MethodMatcher.create().addUsingField(enabledFieldMatcher))
                        .addMethod(MethodMatcher.create().paramTypes(List.class)),
                () -> Class.forName("hd", false, cl));
        Field shownList = matchField(
                f -> f.declaredClass(appListAdapter)
                        .addReadMethod(MethodMatcher.create().declaredClass(appListAdapter)
                                .paramCount(0).returnType(int.class))
                        .addWriteMethod(MethodMatcher.create().declaredClass(appListAdapter)
                                .paramTypes(List.class)),
                () -> appListAdapter.getDeclaredField("d"));
        Method submitList = matchMethod(
                m -> m.declaredClass(appListAdapter).paramTypes(List.class),
                () -> firstMethod(appListAdapter, "h", 1));
        if (submitList != null && shownList != null && enabledField != null) {
            after(submitList, chain -> {
                Object adapter = chain.getThisObject();
                List<?> orig = (List<?>) getField(adapter, shownList);
                if (orig == null) return;
                appCount = orig.size();
                if (appCount <= 1) return;
                int enabled = 0;
                for (Object item : orig) if (getBool(item, enabledField)) enabled++;
                int disabled = appCount - enabled;
                boolean pinEnabled = enabled < disabled;
                List<Object> reordered = new ArrayList<>(appCount);
                for (Object item : orig) if (getBool(item, enabledField) == pinEnabled) reordered.add(item);
                for (Object item : orig) if (getBool(item, enabledField) != pinEnabled) reordered.add(item);
                setField(adapter, shownList, reordered);
            });
            log("应用排序 Hook 已注册");
        }

        // ===== 7. 应用列表加载状态 =====
        Method baseCreateView = matchMethod(
                m -> m.declaredClass(baseFragment).paramCount(0).returnType(View.class),
                () -> firstMethod(baseFragment, "O", 0));
        if (baseCreateView != null) {
            after(baseCreateView, chain -> updateHeader(text("header_loading")));
        }
        Method blackListLoaded = matchMethod(
                m -> m.declaredClass(ClassMatcher.create().addFieldForType(blackListFrag))
                        .not(MethodMatcher.create().name("<init>")).paramCount(1),
                () -> firstMethod(Class.forName("jd", false, cl), "b", 1));
        if (blackListLoaded != null) {
            after(blackListLoaded, chain -> updateHeader(text("header_failed")));
        }
    }

    private void installSwitchGuard(Method method, Field connectStatus,
                                    Method makeSnackbar, Method showSnackbar) {
        hookMethod(method).intercept(chain -> {
            try {
                // 程序化回弹触发的第二次回调：直接跳过，避免递归和误改名单
                if (revertingSwitch.get()) return null;
                boolean connected = vpnService != null && getBool(vpnService, connectStatus);
                if (!connected || chain.getArgs().size() < 2
                        || !(chain.getArg(0) instanceof CompoundButton)) {
                    return chain.proceed();
                }
                CompoundButton button = (CompoundButton) chain.getArg(0);
                boolean desired = (Boolean) chain.getArg(1);
                revertingSwitch.set(true);
                try {
                    button.setChecked(!desired);
                    Object snackbar = invokeStatic(makeSnackbar, button,
                            text("snackbar_disconnect_before_turn_switch"));
                    if (snackbar != null) invoke(snackbar, showSnackbar);
                } finally {
                    revertingSwitch.remove();
                }
                return null; // 跳过原 onCheckedChanged
            } catch (Throwable t) {
                logError("白名单断连限制回调异常: " + method, t);
                return chain.proceed();
            }
        });
        log("白名单断连限制 Hook 已注册: " + method);
    }

    private void updateHeader(String emptyText) {
        View header = view("headet_text");
        View switchView = view("switch_view");
        if (appCount > 0) {
            setText("headet_text", text("header_switch"));
            if (switchView != null) switchView.setVisibility(View.VISIBLE);
        } else {
            if (header instanceof TextView) ((TextView) header).setText(emptyText);
            if (switchView != null) switchView.setVisibility(View.INVISIBLE);
        }
    }
}
