package com.example.adskip.common;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 通用反射工具：屏蔽字段/方法查找失败，统一不抛异常。
 * 纯 Java，无 Android / Xposed 依赖，任何模块可复用。
 */
public final class Reflects {

    private Reflects() {}

    /** 读字段（含父类），找不到或失败返回 null */
    public static Object field(Object obj, String name) {
        if (obj == null) return null;
        try {
            Class<?> cls = obj.getClass();
            while (cls != null && cls != Object.class) {
                try {
                    Field f = cls.getDeclaredField(name);
                    f.setAccessible(true);
                    return f.get(obj);
                } catch (NoSuchFieldException e) {
                    cls = cls.getSuperclass();
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * 调用方法（含父类），失败返回 null。
     * 自动处理 long/int/boolean 等基本类型的参数签名匹配。
     */
    public static Object call(Object obj, String name, Object... args) {
        if (obj == null) return null;
        try {
            Class<?>[] types = primitiveTypes(args);
            Class<?> cls = obj.getClass();
            while (cls != null && cls != Object.class) {
                try {
                    Method m = cls.getDeclaredMethod(name, types);
                    m.setAccessible(true);
                    return m.invoke(obj, args);
                } catch (NoSuchMethodException e) {
                    try {
                        Method m = cls.getDeclaredMethod(name, refTypes(args));
                        m.setAccessible(true);
                        return m.invoke(obj, args);
                    } catch (NoSuchMethodException ignored) {
                        cls = cls.getSuperclass();
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** 构造一个基本类型优先的参数类型数组 */
    private static Class<?>[] primitiveTypes(Object[] args) {
        Class<?>[] types = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            Object a = args[i];
            if (a == null) { types[i] = Object.class; continue; }
            Class<?> c = a.getClass();
            if (c == Long.class) types[i] = long.class;
            else if (c == Integer.class) types[i] = int.class;
            else if (c == Boolean.class) types[i] = boolean.class;
            else if (c == Float.class) types[i] = float.class;
            else if (c == Double.class) types[i] = double.class;
            else types[i] = c;
        }
        return types;
    }

    /** dump 对象的全部字段（含父类链）：字段名=声明类型{值类型} */
    public static String dumpFields(Object obj) {
        if (obj == null) return "(null)";
        StringBuilder sb = new StringBuilder();
        Class<?> cls = obj.getClass();
        int depth = 0;
        while (cls != null && cls != Object.class && depth < 6) {
            sb.append("[").append(cls.getSimpleName()).append("] ");
            for (Field f : cls.getDeclaredFields()) {
                try {
                    f.setAccessible(true);
                    Object val = f.get(obj);
                    String vt = val == null ? "null" : val.getClass().getSimpleName();
                    sb.append(f.getName()).append(":").append(f.getType().getSimpleName())
                      .append("{").append(vt).append("} ");
                } catch (Throwable t) {
                    sb.append(f.getName()).append(":<?> ");
                }
            }
            cls = cls.getSuperclass();
            depth++;
        }
        return sb.toString();
    }

    private static Class<?>[] refTypes(Object[] args) {
        Class<?>[] types = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            types[i] = args[i] == null ? Object.class : args[i].getClass();
        }
        return types;
    }
}
