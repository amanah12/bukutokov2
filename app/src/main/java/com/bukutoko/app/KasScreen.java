package com.bukutoko.app;

import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class KasScreen extends Screen {
    private String selJenis = "in", selLaci = "";
    private int page;

    private static final String[] HEAD = {"Tgl", "Ket", "Masuk", "Keluar", "Sisa", ""};
    private static final float[] W = {52, 150, 92, 92, 100, 44};
    private static final boolean[] RIGHT = {false, false, true, true, true, false};

    public KasScreen(MainActivity a) {
        super(a);
    }

    private void tight(TextView t) {
        ui.mar(t, 0, 0, 0, 6);
    }

    @Override
    public void build(LinearLayout into) {
        if (selLaci.isEmpty() || !st.hasLaci(selLaci)) selLaci = st.firstLaci();

        Ui.Card f = ui.card(into, Ui.NORMAL);
        LinearLayout r = ui.row(f);
        LinearLayout c1 = ui.col(r);
        ui.wt(c1, 1);
        tight(ui.label(c1, "Jenis"));
        final Ui.Select jenis = ui.select(c1);
        jenis.options(new String[]{"Masuk", "Keluar / kulak", "Pribadi (jajan cilok dll)"},
                new String[]{"in", "out", "jajan"}).set(selJenis);
        jenis.onChange = () -> selJenis = jenis.value();
        LinearLayout c2 = ui.col(r);
        ui.wt(c2, 1);
        ui.mar(c2, 10, 0, 0, 0);
        tight(ui.label(c2, "Nominal"));
        final EditText nom = ui.input(c2, "0", Ui.INK_NUM);

        ui.mt(ui.label(f, "Laci"), 14);
        final Ui.Select laci = ui.select(f);
        List<String> ids = new ArrayList<>(), nms = new ArrayList<>();
        for (JSONObject L : Store.list(st.lacis())) {
            ids.add(Store.str(L, "id"));
            nms.add(Store.str(L, "nama"));
        }
        laci.options(nms.toArray(new String[0]), ids.toArray(new String[0])).set(selLaci);
        laci.onChange = () -> selLaci = laci.value();

        ui.mt(ui.label(f, "Keterangan"), 14);
        final EditText ket = ui.input(f, "mis. kulak telur, cilok", Ui.INK_TEXT);

        Ui.Btn sv = ui.btn(f, "Simpan", Ui.P, v -> {
            long n = Ui.numOf(nom);
            if (n <= 0) {
                ui.toast("Isi nominal");
                return;
            }
            String j = jenis.value(), k = ket.getText().toString().trim(), lc = laci.value();
            if (j.equals("in")) st.addLog(k.isEmpty() ? "Pemasukan" : k, n, 0, 0, lc);
            else if (j.equals("out")) st.addLog(k.isEmpty() ? "Pengeluaran" : k, 0, n, 0, lc);
            else st.addLog("Jajan: " + (k.isEmpty() ? "pribadi" : k), 0, n, 0, lc);
            page = 0;
            a.refresh();
        });
        ui.mt(sv, 16);
        Ui.Btn mb = ui.btn(f, "Atur laci dan modal", Ui.W, v -> a.show("cfg"));
        ui.mt(mb, 8);
        mb.setLayoutParams(Ui.lpOf(mb));

        // ---- tabel catatan harian (pagination: hanya satu halaman yang dibangun jadi view,
        // data besar tidak lagi membuat pindah ke menu Kas menunggu)
        Ui.Card tc = ui.card(into, Ui.NORMAL, true);
        ui.mt(tc, 14);
        LinearLayout hr = ui.row(tc);
        TextView h = ui.h2(hr, "Catatan harian");
        ui.wt(h, 1);
        ui.small(hr, "Baris/hal.");
        final Ui.Select per = ui.select(hr);
        ui.size(per, 88, -2);
        ui.mar(per, 8, 0, 0, 0);
        int perPage = st.set().optInt("kasPerPage", 50);
        if (perPage != 25 && perPage != 50 && perPage != 100 && perPage != 200) perPage = 50;
        per.options(new String[]{"25", "50", "100", "200"}, new String[]{"25", "50", "100", "200"})
                .set(String.valueOf(perPage));
        per.onChange = () -> {
            Store.put(st.set(), "kasPerPage", Integer.parseInt(per.value()));
            st.save();
            page = 0;
            a.refresh();
        };
        ui.mar(hr, 0, 0, 0, 8);
        LinearLayout hs = ui.hscroll(tc, true);
        LinearLayout tbl = ui.col(hs);
        head(tbl, HEAD, W, RIGHT);

        double run = st.MT(), tin = 0, tout = 0;
        List<JSONObject> ls = Store.list(st.log());
        // log biasanya sudah urut tanggal (append); urutkan hanya kalau memang acak
        boolean sorted = true;
        for (int i = 1; i < ls.size(); i++) {
            if (Store.str(ls.get(i - 1), "d").compareTo(Store.str(ls.get(i), "d")) > 0) {
                sorted = false;
                break;
            }
        }
        if (!sorted) Collections.sort(ls, (x, y) -> Store.str(x, "d").compareTo(Store.str(y, "d")));
        int total = ls.size();
        int pages = Math.max(1, (total + perPage - 1) / perPage);
        if (page >= pages) page = pages - 1;
        if (page < 0) page = 0;
        // halaman 0 = catatan terbaru; sisa berjalan dihitung dari awal, view hanya sehalaman
        int hi = total - page * perPage;          // indeks eksklusif dari ujung terbaru
        int lo = Math.max(0, hi - perPage);
        double[] sisa = new double[Math.max(0, hi - lo)];
        for (int k = 0; k < total; k++) {
            JSONObject e = ls.get(k);
            double i = Store.num(e, "i"), o = Store.num(e, "o");
            tin += i;
            tout += o;
            run += i - o;
            if (k >= lo && k < hi) sisa[k - lo] = run;
        }
        for (int k = hi - 1; k >= lo; k--) {
            final JSONObject e = ls.get(k);
            final String id = Store.str(e, "id");
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            if ((hi - 1 - k) % 2 == 1) row.setBackgroundColor(Th.alpha(ui.th.ink, 0x08));
            tbl.addView(row, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
            double i = Store.num(e, "i"), o = Store.num(e, "o");
            tc(row, Store.dm(Store.str(e, "d")), W[0], false, 0);
            String lcn = st.lcE(e).equals(st.firstLaci()) ? "" : " (" + st.lcNm(st.lcE(e)) + ")";
            tc(row, Store.str(e, "ket") + lcn, W[1], false, 0);
            tc(row, i != 0 ? Store.rp(i) : "", W[2], true, 1);
            tc(row, o != 0 ? Store.rp(o) : "", W[3], true, -1);
            tc(row, Store.rp(sisa[k - lo]), W[4], true, 0);
            Ui.Btn del = ui.btn(row, "✕", Ui.R, v -> {
                JSONObject en = Store.find(st.log(), id);
                if (en == null) return;
                String adj = st.itemOfLog(en);
                ui.confirm("Hapus catatan ini?" + (adj != null ? "\n(Stok " + adj + " dikembalikan)" : "\n(Stok tidak berubah)"), () -> {
                    st.deleteLog(id);
                    a.refresh();
                });
            });
            ui.size(del, W[5], -2);
            ui.sep(tbl);
        }
        if (total == 0) {
            TextView em = ui.note(tbl, "Belum ada catatan.");
            em.setPadding(ui.dp(6), ui.dp(10), ui.dp(6), ui.dp(10));
        }
        LinearLayout ft = new LinearLayout(a);
        ft.setOrientation(LinearLayout.HORIZONTAL);
        tbl.addView(ft, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
        tc(ft, "", W[0], false, 0);
        tc(ft, "Jumlah", W[1], false, 0);
        tc(ft, Store.rp(tin), W[2], true, 1);
        tc(ft, Store.rp(tout), W[3], true, -1);
        tc(ft, Store.rp(st.MT() + tin - tout), W[4], true, 0);
        tc(ft, "", W[5], false, 0);

        // navigasi halaman
        LinearLayout nav = ui.row(tc);
        ui.mt(nav, 12);
        Ui.Btn prev = ui.btn(nav, "◀ Sebelumnya", Ui.W, v -> {
            if (page > 0) {
                page--;
                a.refresh();
            }
        });
        prev.padding(10, 8);
        prev.setEnabled(page > 0);
        TextView info = ui.small(nav, total == 0 ? "0 catatan"
                : (page * perPage + 1) + "–" + Math.min(total, (page + 1) * perPage) + " dari " + total
                + " · hal. " + (page + 1) + "/" + pages);
        info.setGravity(android.view.Gravity.CENTER);
        ui.wt(info, 1);
        Ui.Btn next = ui.btn(nav, "Berikutnya ▶", Ui.W, v -> {
            if (page < pages - 1) {
                page++;
                a.refresh();
            }
        });
        next.padding(10, 8);
        next.setEnabled(page < pages - 1);
    }
}
