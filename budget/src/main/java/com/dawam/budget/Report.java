package com.dawam.budget;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** تقرير Excel: ملخص الدورات، الصرف حسب الفئة، كل الحركات، الالتزامات والأهداف والديون */
public final class Report {
    private Report() {
    }

    /** الدورات من أقدم حركة حتى الدورة الحالية (الأحدث أولاً) */
    public static List<Cycle> cycles(Data d, LocalDate today) {
        Cycle cur = d.cycle(today);
        Cycle first = cur;
        for (Txn t : d.txns) {
            Cycle c = d.cycle(t.date());
            if (c.month.isBefore(first.month)) first = c;
        }
        List<Cycle> l = new ArrayList<>();
        for (Cycle c = cur; !c.month.isBefore(first.month); c = c.prev(d.settings.payday)) l.add(c);
        return l;
    }

    public static byte[] xlsx(Data d, LocalDate today) {
        Xlsx x = new Xlsx();
        List<Cycle> cycles = cycles(d, today);
        Cycle current = d.cycle(today);

        Xlsx.Sheet s = x.sheet("الملخص", new int[]{20, 24, 12, 12, 12, 12, 12, 12, 12, 13}, 3);
        s.row().text("ميزانيتي — ملخص دورات الراتب", Xlsx.TITLE);
        s.row().text("الدورة تبدأ يوم " + d.settings.payday + " من كل شهر، والأوفر تايم يُصرف بعد "
                + Ar.months(d.settings.overtimeDelay) + " من شهر العمل", Xlsx.TEXT);
        s.header("الدورة", "الفترة", "الراتب", "الأوفر تايم", "دخل آخر", "الالتزامات", "المصاريف", "الادخار",
                "المتبقي", "نسبة الصرف");
        for (Cycle c : cycles) {
            Budget b = d.budget(c);
            double other = b.extraIncome + b.jamiyaPayout;
            s.row().text(c.label() + (c.equals(current) ? " (الحالية)" : ""), Xlsx.TEXT).text(c.range(), Xlsx.TEXT)
                    .money(b.salary, Xlsx.MONEY).money(b.overtime, Xlsx.MONEY).money(other, Xlsx.MONEY)
                    .money(b.commitments, Xlsx.MONEY).money(b.spent, Xlsx.MONEY).money(b.saved, Xlsx.MONEY)
                    .money(b.remaining(), b.remaining() < 0 ? Xlsx.RED_MONEY : Xlsx.GREEN_MONEY)
                    .ratio(b.income() > 0 ? (b.spent + b.saved) / b.income() : 0);
        }

        // الفئات: صف لكل فئة وعمود لكل دورة (آخر 12 دورة)
        List<Cycle> recent = cycles.subList(0, Math.min(12, cycles.size()));
        int[] w = new int[recent.size() + 2];
        w[0] = 18;
        for (int i = 1; i < w.length; i++) w[i] = 14;
        Xlsx.Sheet cs = x.sheet("حسب الفئة", w, 1);
        Xlsx.Row h = cs.row().text("الفئة", Xlsx.HEADER).text("الميزانية", Xlsx.HEADER);
        List<Budget> budgets = new ArrayList<>();
        for (Cycle c : recent) {
            h.text(c.label(), Xlsx.HEADER);
            budgets.add(d.budget(c));
        }
        // عرض العمود الأخير الإضافي لا يلزم
        for (Category cat : d.categories) {
            Xlsx.Row r = cs.row().text(cat.name, Xlsx.TEXT);
            if (cat.budget > 0) r.money(cat.budget, Xlsx.MONEY); else r.blank(Xlsx.TEXT);
            for (Budget b : budgets) {
                Budget.CatState st = b.categories.get(cat.id);
                double v = st == null ? 0 : st.spent;
                r.money(v, cat.budget > 0 && v > cat.budget ? Xlsx.RED_MONEY : Xlsx.MONEY);
            }
        }
        Xlsx.Row tot = cs.row().text("المجموع", Xlsx.TOTAL_TEXT).blank(Xlsx.TOTAL_TEXT);
        for (Budget b : budgets) tot.money(b.spent, Xlsx.TOTAL_MONEY);

        // كل الحركات
        Xlsx.Sheet ts = x.sheet("الحركات", new int[]{12, 10, 8, 18, 12, 30, 12}, 1);
        ts.header("التاريخ", "الوقت", "النوع", "الفئة", "المبلغ", "الوصف", "المصدر");
        List<Txn> all = new ArrayList<>(d.txns);
        all.sort((a, b) -> Long.compare(b.time, a.time));
        for (Txn t : all) {
            String type = t.type == Txn.INCOME ? "دخل" : t.type == Txn.SAVING ? "ادخار" : "مصروف";
            String cat = t.type == Txn.EXPENSE ? d.category(t.category).name : t.type == Txn.SAVING ? "ادخار" : "دخل";
            ts.row().date(t.date(), Xlsx.DATE)
                    .text(String.format(java.util.Locale.US, "%02d:%02d", t.dateTime().getHour(), t.dateTime().getMinute()), Xlsx.TEXT)
                    .text(type, Xlsx.TEXT).text(cat, Xlsx.TEXT)
                    .money(t.amount, t.type == Txn.EXPENSE ? Xlsx.MONEY : Xlsx.GREEN_MONEY)
                    .text(t.note, Xlsx.TEXT).text(sourceName(t.source), Xlsx.TEXT);
        }

        // الالتزامات
        Xlsx.Sheet ms = x.sheet("الالتزامات", new int[]{22, 12, 10, 16, 12, 14, 20}, 1);
        ms.header("الالتزام", "المبلغ", "يوم الدفع", "الفئة", "النوع", "الحالة", "ملاحظة");
        for (Commitment c : d.commitments) {
            String note = "";
            if (c.kind == Commitment.JAMIYA && c.payoutMonth() != null) {
                note = "الاستلام: " + Ar.monthName(c.payoutMonth()) + " (" + Money.fmt(c.amount * c.members) + ")";
            } else if (c.lastMonth() != null) {
                note = "حتى " + Ar.monthName(c.lastMonth());
            }
            ms.row().text(c.name, Xlsx.TEXT).money(c.amount, Xlsx.MONEY).num(c.day, Xlsx.NUM)
                    .text(d.category(c.category).name, Xlsx.TEXT)
                    .text(c.kind == Commitment.JAMIYA ? "جمعية" : "التزام", Xlsx.TEXT)
                    .text(c.active ? "فعّال" : "متوقف", Xlsx.TEXT).text(note, Xlsx.TEXT);
        }

        // الأهداف والديون
        Xlsx.Sheet gs = x.sheet("الأهداف والديون", new int[]{22, 14, 14, 14, 12, 18}, 0);
        gs.header("هدف الادخار", "المستهدف", "المدّخر", "الباقي", "الإنجاز", "الموعد");
        for (Goal g : d.goals) {
            double saved = d.savedIn(g);
            gs.row().text(g.name, Xlsx.TEXT).money(g.target, Xlsx.MONEY).money(saved, Xlsx.GREEN_MONEY)
                    .money(Math.max(0, g.target - saved), Xlsx.MONEY).ratio(g.progress(saved))
                    .text(g.deadline == null ? "" : Ar.monthName(g.deadline), Xlsx.TEXT);
        }
        gs.row();
        gs.header("الشخص", "النوع", "المبلغ", "المسدد", "الباقي", "الاستحقاق");
        for (Debt db : d.debts) {
            gs.row().text(db.person, Xlsx.TEXT).text(db.direction == Debt.I_OWE ? "عليّ" : "لي", Xlsx.TEXT)
                    .money(db.amount, Xlsx.MONEY).money(db.paid, Xlsx.MONEY)
                    .money(db.rest(), db.direction == Debt.I_OWE ? Xlsx.RED_MONEY : Xlsx.GREEN_MONEY)
                    .text(db.due == null ? "" : Ar.shortDate(db.due) + " " + db.due.getYear(), Xlsx.TEXT);
        }
        return x.build();
    }

    static String sourceName(int s) {
        switch (s) {
            case Txn.SMS: return "رسالة البنك";
            case Txn.COMMITMENT: return "التزام";
            case Txn.GOAL: return "هدف";
            case Txn.DEBT: return "دين";
            default: return "يدوي";
        }
    }
}
