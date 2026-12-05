package com.example.adskip.common;

import android.view.View;
import android.view.ViewGroup;

/** View 树遍历工具：按类名递归查找 View（含可见性判断） */
public final class Views {

    private Views() {}

    /** 按完整类名查找第一个匹配的 View */
    public static View findByClass(View root, String className) {
        if (root == null) return null;
        if (className.equals(root.getClass().getName())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByClass(group.getChildAt(i), className);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** 判断 View 是否可见（VISIBLE） */
    public static boolean isVisible(View v) {
        return v != null && v.getVisibility() == View.VISIBLE;
    }

    /** 递归统计 View 数量（调试用） */
    public static int count(View root) {
        if (root == null) return 0;
        int n = 1;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) n += count(g.getChildAt(i));
        }
        return n;
    }
}
