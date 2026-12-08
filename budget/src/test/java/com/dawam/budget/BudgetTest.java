package com.dawam.budget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.YearMonth;

public class BudgetTest {
    private static final double E = 0.001;

    @Test
    public void cycleRunsFromPaydayToDayBeforeNext() {
        Cycle c = Cycle.containing(LocalDate.of(2026, 12, 8), 13);
        assertEquals(YearMonth.of(2026, 11), c.month);
        assertEquals(LocalDate.of(2026, 11, 13), c.start);
        assertEquals(LocalDate.of(2026, 12, 12), c.end);
        Cycle d = Cycle.containing(LocalDate.of(2026, 12, 13), 13);
        assertEquals(YearMonth.of(2026, 12), d.month);
        assertEquals(LocalDate.of(2027, 1, 12), d.end);
        assertEquals(31, d.length());
        assertEquals(5, c.daysLeft(LocalDate.of(2026, 12, 8)));
        assertEquals(1, c.daysLeft(LocalDate.of(2026, 12, 12)));
        // يوم الراتب 31 في فبراير يصبح 28
        Cycle f = Cycle.of(YearMonth.of(2027, 2), 31);
        assertEquals(LocalDate.of(2027, 2, 28), f.start);
        assertEquals(LocalDate.of(2027, 3, 30), f.end);
        // موعد قسط يوم 5 داخل دورة تبدأ 13: يقع في الشهر التالي
        assertEquals(LocalDate.of(2027, 1, 5), d.dateOfDay(5));
        assertEquals(LocalDate.of(2026, 12, 20), d.dateOfDay(20));
    }

    @Test
    public void novemberOvertimeIsPaidWithJanuarySalary() {
        Settings s = new Settings();
        assertEquals(2, s.overtimeDelay);
        assertEquals(YearMonth.of(2026, 11), s.overtimeWorkMonth(YearMonth.of(2027, 1)));
        assertEquals(YearMonth.of(2027, 1), s.overtimePaidWith(YearMonth.of(2026, 11)));

        Data d = Data.fresh();
        d.settings.salary = 9000;
        d.overtimeCache.put(YearMonth.of(2026, 11), 1200.0);
        d.overtimeCache.put(YearMonth.of(2026, 12), 700.0);
        assertEquals(1200, d.budget(d.cycle(YearMonth.of(2027, 1))).overtime, E);
        assertEquals(700, d.budget(d.cycle(YearMonth.of(2027, 2))).overtime, E);
        assertEquals(0, d.budget(d.cycle(YearMonth.of(2026, 12))).overtime, E);
        // الإدخال اليدوي يتقدم على التلقائي
        d.settings.overtimeManual.put(YearMonth.of(2026, 11), 1000.0);
        assertEquals(1000, d.budget(d.cycle(YearMonth.of(2027, 1))).overtime, E);
        // إيقاف القراءة التلقائية
        d.settings.overtimeAuto = false;
        assertEquals(0, d.budget(d.cycle(YearMonth.of(2027, 2))).overtime, E);
    }

    @Test
    public void remainingAndDailyAllowance() {
        Data d = Data.fresh();
        d.settings.salary = 10000;
        Commitment rent = new Commitment();
        rent.id = 1;
        rent.name = "إيجار";
        rent.amount = 2500;
        rent.day = 1;
        rent.category = Category.HOME;
        d.commitments.add(rent);
        Commitment phone = new Commitment();
        phone.id = 2;
        phone.name = "جوال";
        phone.amount = 200;
        phone.day = 20;
        d.commitments.add(phone);

        LocalDate today = LocalDate.of(2026, 12, 22);
        d.add(new Txn(300, Txn.EXPENSE, Category.FOOD, "", Txn.millis(LocalDate.of(2026, 12, 14))));
        d.add(new Txn(500, Txn.EXPENSE, Category.GROCERY, "", Txn.millis(today)));
        d.add(new Txn(400, Txn.INCOME, Category.INCOME, "بيع", Txn.millis(today)));
        // خارج الدورة: لا يُحسب
        d.add(new Txn(999, Txn.EXPENSE, Category.FOOD, "", Txn.millis(LocalDate.of(2026, 12, 12))));
        Goal g = new Goal();
        g.id = 3;
        g.name = "سفر";
        g.target = 6000;
        d.goals.add(g);
        d.deposit(g, 1000, today);

        Budget b = d.budget(d.cycle(today));
        assertEquals(10400, b.income(), E);
        assertEquals(800, b.spent, E);
        assertEquals(1000, b.saved, E);
        assertEquals(2700, b.reserved, E);
        assertEquals(10400 - 800 - 1000 - 2700, b.remaining(), E);
        // من 22 ديسمبر حتى 12 يناير = 22 يوماً
        assertEquals(22, b.cycle.daysLeft(today));
        assertEquals(5900 / 22.0, b.dailyAllowance(today), E);
        assertEquals(1000, d.savedIn(g), E);

        // الجوال (يوم 20) حلّ موعده: يُسجَّل تلقائياً، الإيجار (1 يناير) لم يحل
        assertEquals(1, d.autoPayDue(today));
        Budget b2 = d.budget(d.cycle(today));
        assertEquals(1000, b2.spent, E);
        assertEquals(2500, b2.reserved, E);
        assertEquals(b.remaining(), b2.remaining(), E);
        assertEquals(0, d.autoPayDue(today));
        assertEquals(1, d.autoPayDue(LocalDate.of(2027, 1, 2)));
    }

    @Test
    public void categoryBudgetLevels() {
        Data d = Data.fresh();
        d.settings.salary = 5000;
        d.category(Category.FOOD).budget = 1000;
        LocalDate day = LocalDate.of(2026, 12, 15);
        d.add(new Txn(750, Txn.EXPENSE, Category.FOOD, "", Txn.millis(day)));
        Budget.CatState s = d.budget(d.cycle(day)).categories.get(Category.FOOD);
        assertEquals(0, s.level(80));
        d.add(new Txn(100, Txn.EXPENSE, Category.FOOD, "", Txn.millis(day)));
        assertEquals(1, d.budget(d.cycle(day)).categories.get(Category.FOOD).level(80));
        d.add(new Txn(200, Txn.EXPENSE, Category.FOOD, "", Txn.millis(day)));
        assertEquals(2, d.budget(d.cycle(day)).categories.get(Category.FOOD).level(80));
        assertEquals(1.05, d.budget(d.cycle(day)).categories.get(Category.FOOD).ratio(), E);
    }

    @Test
    public void jamiyaContributionAndPayout() {
        Data d = Data.fresh();
        d.settings.salary = 8000;
        Commitment j = new Commitment();
        j.id = 7;
        j.kind = Commitment.JAMIYA;
        j.name = "جمعية العائلة";
        j.amount = 1000;
        j.members = 10;
        j.myTurn = 3;
        j.day = 15;
        j.start = YearMonth.of(2026, 11);
        d.commitments.add(j);
        assertEquals(YearMonth.of(2027, 1), j.payoutMonth());
        assertEquals(YearMonth.of(2027, 8), j.lastMonth());
        Budget dec = d.budget(d.cycle(YearMonth.of(2026, 12)));
        assertEquals(0, dec.jamiyaPayout, E);
        assertEquals(1000, dec.reserved, E);
        Budget jan = d.budget(d.cycle(YearMonth.of(2027, 1)));
        assertEquals(10000, jan.jamiyaPayout, E);
        assertEquals(18000, jan.income(), E);
        // بعد انتهاء الجمعية لا قسط
        assertEquals(0, d.budget(d.cycle(YearMonth.of(2027, 9))).reserved, E);
        assertEquals(0, d.budget(d.cycle(YearMonth.of(2026, 10))).reserved, E);
    }

    @Test
    public void debtsAndGoals() {
        Data d = Data.fresh();
        Debt owe = new Debt();
        owe.id = 1;
        owe.person = "أبو فهد";
        owe.amount = 3000;
        d.debts.add(owe);
        Debt lent = new Debt();
        lent.id = 2;
        lent.person = "سالم";
        lent.amount = 500;
        lent.direction = Debt.OWED_TO_ME;
        d.debts.add(lent);
        LocalDate day = LocalDate.of(2026, 12, 20);
        d.payDebt(owe, 1000, day, true);
        d.payDebt(lent, 800, day, true); // لا يتجاوز الباقي
        assertEquals(2000, owe.rest(), E);
        assertTrue(lent.settled());
        assertEquals(2000, d.debtsTotal(Debt.I_OWE), E);
        assertEquals(0, d.debtsTotal(Debt.OWED_TO_ME), E);
        Budget b = d.budget(d.cycle(day));
        assertEquals(1000, b.spent, E);
        assertEquals(500, b.extraIncome, E);

        Goal g = new Goal();
        g.id = 9;
        g.target = 12000;
        g.initial = 2000;
        g.deadline = YearMonth.of(2027, 4);
        d.goals.add(g);
        d.deposit(g, 2000, day);
        d.withdraw(g, 500, day);
        assertEquals(3500, d.savedIn(g), E);
        // من ديسمبر إلى أبريل = 5 أشهر
        assertEquals(8500 / 5.0, g.monthlyNeeded(3500, YearMonth.of(2026, 12)), E);
    }

    @Test
    public void backupRoundTrip() throws Exception {
        Data d = Data.fresh();
        d.settings.salary = 8280;
        d.settings.payday = 27;
        d.settings.overtimeManual.put(YearMonth.of(2026, 10), 450.5);
        d.overtimeCache.put(YearMonth.of(2026, 11), 1200.0);
        d.add(new Txn(45.5, Txn.EXPENSE, Category.FOOD, "قهوة \"مختصة\"", 1_700_000_000_000L));
        Commitment c = new Commitment();
        c.id = 5;
        c.name = "قسط";
        c.amount = 1500;
        c.end = YearMonth.of(2027, 6);
        d.commitments.add(c);
        d.seenSms.add("abc-1");
        Data r = Data.fromJson(d.toJsonString());
        assertEquals(8280, r.settings.salary, E);
        assertEquals(27, r.settings.payday);
        assertEquals(450.5, r.settings.overtimeManual.get(YearMonth.of(2026, 10)), E);
        assertEquals(1200, r.overtimeCache.get(YearMonth.of(2026, 11)), E);
        assertEquals(1, r.txns.size());
        assertEquals("قهوة \"مختصة\"", r.txns.get(0).note);
        assertEquals(YearMonth.of(2027, 6), r.commitments.get(0).end);
        assertEquals(11, r.categories.size());
        assertTrue(r.seenSms.contains("abc-1"));
        assertTrue(r.nextId() > d.txns.get(0).id);
    }

    @Test(expected = org.json.JSONException.class)
    public void rejectsForeignBackup() throws Exception {
        Data.fromJson("{\"app\":\"Dawam\"}");
    }

    @Test
    public void moneyParsingAndFormatting() {
        assertEquals(1250.5, Money.parse("١٬٢٥٠٫٥", 0), E);
        assertEquals(1250.5, Money.parse("1,250.50", 0), E);
        assertEquals(12.5, Money.parse("12,5", 0), E);
        assertEquals(1250, Money.parse("1,250", 0), E);
        assertEquals(-1, Money.parse("abc", -1), E);
        assertEquals("1,250", Money.fmt(1250));
        assertEquals("45.50", Money.fmt(45.5));
        assertEquals("3 أيام", Ar.days(3));
        assertEquals("شهران", Ar.months(2));
        assertEquals("بعد يومين", Ar.afterDays(2));
        assertEquals("عملية واحدة", Ar.ops(1));
        assertEquals("5 عمليات", Ar.ops(5));
    }

    @Test
    public void reportBuildsValidZip() throws Exception {
        Data d = Data.fresh();
        d.settings.salary = 9000;
        d.add(new Txn(45, Txn.EXPENSE, Category.FOOD, "A & B <C>", Txn.millis(LocalDate.of(2026, 10, 20))));
        d.add(new Txn(100, Txn.EXPENSE, Category.FUEL, "", Txn.millis(LocalDate.of(2026, 12, 1))));
        byte[] x = Report.xlsx(d, LocalDate.of(2026, 12, 8));
        assertEquals(2, Report.cycles(d, LocalDate.of(2026, 12, 8)).size());
        java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(x));
        int n = 0;
        java.util.zip.ZipEntry e;
        while ((e = z.getNextEntry()) != null) {
            byte[] content = z.readAllBytes();
            if (e.getName().endsWith(".xml")) {
                javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
                        .parse(new java.io.ByteArrayInputStream(content));
            }
            n++;
        }
        assertEquals(10, n);
    }

    @Test
    public void smsDedupe() {
        Data d = Data.fresh();
        SmsParser.Result r = SmsParser.parse("شراء\nمبلغ: SAR 45.50\nلدى: STARBUCKS");
        assertNotNull(r);
        String key = SmsParser.key("شراء\nمبلغ: SAR 45.50\nلدى: STARBUCKS");
        assertNotNull(d.addSms(r, key, 1_700_000_000_000L));
        assertNull(d.addSms(r, key, 1_700_000_000_000L));
        // نفس العملية من إشعار تطبيق البنك بنص مختلف خلال دقيقتين: لا تتكرر
        SmsParser.Result app = SmsParser.parse("عملية شراء بمبلغ 45.50 ر.س لدى STARBUCKS");
        assertNull(d.addSms(app, SmsParser.key("عملية شراء بمبلغ 45.50 ر.س لدى STARBUCKS"), 1_700_000_120_000L));
        // نفس المبلغ بعد ساعة: عملية جديدة
        assertNotNull(d.addSms(app, SmsParser.key("x"), 1_700_003_600_000L));
        assertEquals(2, d.txns.size());
        assertEquals("STARBUCKS", d.txns.get(0).note);
        assertEquals(Category.FOOD, d.txns.get(0).category);
    }
}
