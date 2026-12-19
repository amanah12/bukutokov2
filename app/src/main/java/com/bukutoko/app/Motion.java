package com.bukutoko.app;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Gerak kartu pada isi layar:
 * - reveal: tiap kartu muncul satu per satu (masuk dari bawah) saat layar dibuka dan saat digulir ke bawah
 * - tilt: kartu di tepi atas/bawah layar sedikit miring seperti lembaran
 * - sway: kartu bergoyang mengikuti hembusan angin
 */
public class Motion {
    private final SmoothScroll sv;
    private final ViewGroup content;
    private final float dn;
    private final List<View> pending = new ArrayList<>();
    private boolean tiltOn;

    public Motion(SmoothScroll sv, ViewGroup content, float dn) {
        this.sv = sv;
        this.content = content;
        this.dn = dn;
    }

    // ------------------------------------------------------------------ posisi
    private int topIn(View v) {
        int y = 0;
        View c = v;
        while (c != null && c != sv) {
            y += c.getTop();
            ViewParent p = c.getParent();
            c = p instanceof View ? (View) p : null;
        }
        return y;
    }

    private void normal(View v) {
        v.animate().cancel();
        v.setAlpha(1f);
        v.setTranslationY(0f);
        v.setScaleX(1f);
        v.setScaleY(1f);
    }

    private void hide(View v) {
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationY(30f * dn);
        v.setScaleX(0.95f);
        v.setScaleY(0.95f);
    }

    private void play(View v, long delay) {
        v.animate().cancel();
        v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setStartDelay(delay).setDuration(240)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    // ------------------------------------------------------------------ muncul satu per satu
    /** Lupakan kartu yang menunggu (dipanggil sebelum isi dibangun ulang). */
    public void clear() {
        pending.clear();
    }

    /** Tampilkan semua kartu seperti biasa. */
    public void showAll() {
        pending.clear();
        for (int i = 0; i < content.getChildCount(); i++) normal(content.getChildAt(i));
    }

    /** Dipanggil setelah isi layar selesai dibangun. */
    public void reveal(boolean on) {
        pending.clear();
        showAll();
        if (!on) return;
        final ViewTreeObserver vo = content.getViewTreeObserver();
        vo.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                ViewTreeObserver o = content.getViewTreeObserver();
                if (o.isAlive()) o.removeOnPreDrawListener(this);
                arm();
                return true;
            }
        });
    }

    private void arm() {
        int vb = sv.getScrollY() + sv.getHeight();
        int k = 0;
        for (int i = 0; i < content.getChildCount(); i++) {
            View c = content.getChildAt(i);
            if (c.getVisibility() == View.GONE) continue;
            hide(c);
            if (topIn(c) < vb) {
                play(c, 20L + 25L * Math.min(k, 8));
                k++;
            } else pending.add(c);
        }
    }

    /** Dipanggil saat digulir atau tata letak berubah: munculkan kartu yang sudah masuk layar. */
    public void check() {
        if (pending.isEmpty()) return;
        int vb = sv.getScrollY() + sv.getHeight() - Math.round(18 * dn);
        int k = 0;
        Iterator<View> it = pending.iterator();
        while (it.hasNext()) {
            View v = it.next();
            if (v.getParent() != content) {
                it.remove();
                continue;
            }
            if (topIn(v) < vb) {
                play(v, 25L * Math.min(k, 6));
                k++;
                it.remove();
            }
        }
    }

    // ------------------------------------------------------------------ miring di tepi layar
    private final java.util.WeakHashMap<View, Boolean> camSet = new java.util.WeakHashMap<>();

    private void untilt(View c) {
        if (c.getRotationX() != 0f) c.setRotationX(0f);
        if (c.getLayerType() == View.LAYER_TYPE_HARDWARE) c.setLayerType(View.LAYER_TYPE_NONE, null);
    }

    /**
     * Miring di tepi layar. Hanya menyentuh kartu yang memang berubah: setCameraDistance selalu
     * membuat tampilan digambar ulang, jadi dipasang sekali saja. Kartu yang sedang miring
     * dijadikan layer GPU supaya gulir tinggal memutar tekstur.
     */
    public void tilt(boolean on) {
        tiltOn = on;
        int vh = sv.getHeight();
        int sy = sv.getScrollY();
        // offset konten dihitung sekali; anak konten tinggal ditambah getTop()-nya
        int base = topIn(content);
        for (int i = 0; i < content.getChildCount(); i++) {
            View c = content.getChildAt(i);
            // kartu yang lebih tinggi dari layar (riwayat panjang) tidak dimiringkan: miringnya
            // membuat bagian bawah mengecil karena perspektif
            if (!on || vh <= 0 || c.getHeight() <= 0 || c.getHeight() > vh * 0.75f) {
                untilt(c);
                continue;
            }
            float center = base + c.getTop() + c.getHeight() / 2f - sy;
            float rel = (center - vh / 2f) / (vh / 2f);
            float e = (Math.abs(rel) - 0.5f) / 0.5f;
            // kartu jauh di luar layar tidak disentuh sama sekali (dulu semua kartu
            // dapat layer GPU + rotasi, itu yang bikin gulir berat)
            if (e <= 0f || e > 1.1f) {
                untilt(c);
                continue;
            }
            float rot = (rel < 0 ? 1f : -1f) * e * 7f;
            if (camSet.put(c, Boolean.TRUE) == null) c.setCameraDistance(9000f * dn);
            float pv = rel < 0 ? c.getHeight() : 0f;
            if (c.getPivotY() != pv) c.setPivotY(pv);
            // tanpa LAYER_TYPE_HARDWARE per kartu: rotasi render-node sudah di GPU,
            // layer paksa hanya menambah tekstur offscreen per kartu
            if (Math.abs(c.getRotationX() - rot) > 0.05f) c.setRotationX(rot);
        }
    }

    // ------------------------------------------------------------------ bergoyang karena angin
    public void sway(float wind, boolean on) {
        int vh = sv.getHeight(), sy = sv.getScrollY(), base = topIn(content);
        for (int i = 0; i < content.getChildCount(); i++) {
            View c = content.getChildAt(i);
            int top = base + c.getTop();
            if (on && vh > 0 && (top + c.getHeight() < sy || top > sy + vh)) {
                if (c.getTranslationX() != 0f) c.setTranslationX(0f);
                if (c.getRotation() != 0f) c.setRotation(0f);
                continue;
            }
            if (!on) {
                if (c.getTranslationX() != 0f) c.setTranslationX(0f);
                if (c.getRotation() != 0f) c.setRotation(0f);
                continue;
            }
            float k = 1f - 0.07f * Math.min(i, 8);
            c.setTranslationX(wind * 7f * dn * k);
            c.setRotation(wind * 0.7f * k);
        }
    }
}
