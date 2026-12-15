package com.dawam.budget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
        assertEquals(12, r.categories.size());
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

    /* ---------------- منع التكرار بين رسائل البنك والالتزامات والإيداعات والديون ---------------- */

    private static Data salaryData() {
        Data d = Data.fresh();
        d.settings.salary = 10000;
        d.settings.payday = 13;
        return d;
    }

    private static long at(int y, int m, int day, int h) {
        return Txn.millis(java.time.LocalDateTime.of(y, m, day, h, 0));
    }

    private static SmsParser.Result sms(double amount, String merchant) {
        SmsParser.Result r = SmsParser.parse("شراء\nمبلغ: SAR " + amount + "\nلدى: " + merchant);
        assertNotNull(r);
        return r;
    }

    @Test
    public void bankTextForCommitmentIsLinkedNotCountedTwice() {
        Data d = salaryData();
        Commitment car = new Commitment();
        car.id = 50;
        car.name = "قسط السيارة";
        car.amount = 1500;
        car.day = 27;
        car.category = Category.CAR;
        d.commitments.add(car);
        // البنك يخصم القسط قبل موعده بيومين
        Data.Capture c = d.capture(sms(1500, "ALRAJHI FINANCE"), "k1", at(2026, 12, 25, 9));
        assertEquals(Data.Capture.LINKED, c.status);
        Budget b = d.budget(d.cycle(LocalDate.of(2026, 12, 25)));
        assertEquals(1500, b.spent, E);
        assertEquals(0, b.reserved, E);
        assertEquals(1, d.txns.size());
        // يوم الاستحقاق لا يُسجَّل مرة ثانية
        assertEquals(0, d.autoPayDue(LocalDate.of(2026, 12, 27)));
        assertEquals(1, d.txns.size());
        // التزام سُجّل تلقائياً ثم وصلت رسالته بعد يوم: تُربط به
        Commitment net = new Commitment();
        net.id = 51;
        net.name = "إنترنت";
        net.amount = 100;
        net.day = 20;
        d.commitments.add(net);
        assertEquals(1, d.autoPayDue(LocalDate.of(2026, 12, 20)));
        assertEquals(Data.Capture.LINKED, d.capture(sms(100, "STC"), "k2", at(2026, 12, 21, 10)).status);
        assertEquals(2, d.txns.size());
        // مشتريات بمبلغ آخر تُسجَّل عادية
        assertEquals(Data.Capture.ADDED, d.capture(sms(99, "STC"), "k3", at(2026, 12, 21, 12)).status);
    }

    @Test
    public void smsRecordedBeforeCommitmentIsConvertedOnDueDay() {
        Data d = salaryData();
        Txn t = new Txn(1500, Txn.EXPENSE, Category.OTHER, "TRANSFER", at(2026, 12, 25, 9));
        t.source = Txn.SMS;
        t.smsKey = "x";
        d.add(t);
        Commitment fam = new Commitment();
        fam.id = 60;
        fam.name = "مصاريف العائلة";
        fam.amount = 1500;
        fam.day = 26;
        fam.category = Category.FAMILY;
        d.commitments.add(fam);
        assertEquals(1, d.autoPayDue(LocalDate.of(2026, 12, 26)));
        assertEquals(1, d.txns.size());
        assertEquals(Txn.COMMITMENT, d.txns.get(0).source);
        assertEquals(Category.FAMILY, d.txns.get(0).category);
        assertEquals(1500, d.budget(d.cycle(LocalDate.of(2026, 12, 26))).spent, E);
    }

    @Test
    public void goalDepositAndDebtPaymentAbsorbBankText() {
        Data d = salaryData();
        Goal wedding = new Goal();
        wedding.id = 70;
        wedding.name = "العرس";
        wedding.target = 20000;
        d.goals.add(wedding);
        // الحوالة سُجّلت من رسالة البنك أولاً ثم أودعها المستخدم في الهدف
        assertEquals(Data.Capture.ADDED, d.capture(sms(2250, "TRANSFER"), "t1", at(2026, 12, 13, 10)).status);
        Txn dep = d.deposit(wedding, 2250, LocalDate.of(2026, 12, 13));
        assertEquals("t1", dep.smsKey);
        Budget b = d.budget(d.cycle(LocalDate.of(2026, 12, 13)));
        assertEquals(0, b.spent, E);
        assertEquals(2250, b.saved, E);
        // الإيداع أولاً ثم الرسالة
        Goal em = new Goal();
        em.id = 71;
        em.name = "طوارئ";
        em.target = 17000;
        d.goals.add(em);
        d.deposit(em, 950, LocalDate.of(2026, 12, 13));
        assertEquals(Data.Capture.LINKED, d.capture(sms(950, "TRANSFER"), "t2", at(2026, 12, 13, 11)).status);
        // سداد دين
        Debt debt = new Debt();
        debt.id = 72;
        debt.person = "عبدوش";
        debt.amount = 800;
        d.debts.add(debt);
        assertEquals(Data.Capture.ADDED, d.capture(sms(800, "TRANSFER"), "t3", at(2026, 12, 15, 10)).status);
        d.payDebt(debt, 800, LocalDate.of(2026, 12, 15), true);
        b = d.budget(d.cycle(LocalDate.of(2026, 12, 15)));
        assertEquals(800, b.spent, E);
        assertEquals(3200, b.saved, E);
        assertEquals(3, d.txns.size());
        // التراجع عن ربط خاطئ يسجّلها مصروفاً مستقلاً مرة واحدة
        Txn linked = null;
        for (Txn t : d.txns) if (t.smsKey.equals("t2")) linked = t;
        assertNotNull(d.unlinkSms(linked.id, 950, "TRANSFER", Category.OTHER, at(2026, 12, 13, 11)));
        assertNull(d.unlinkSms(linked.id, 950, "TRANSFER", Category.OTHER, at(2026, 12, 13, 11)));
        assertEquals(1750, d.budget(d.cycle(LocalDate.of(2026, 12, 15))).spent, E);
    }

    @Test
    public void remembersMerchantCategory() {
        Data d = salaryData();
        d.learnMerchant("Al Baik 123", Category.FOOD);
        Data.Capture c = d.capture(sms(32, "AL BAIK 0456"), "m1", at(2026, 12, 20, 13));
        assertEquals(Category.FOOD, c.txn.category);
    }

    @Test
    public void cashWithdrawalIsCountedOnce() {
        Data d = salaryData();
        SmsParser.Result atm = SmsParser.parse("سحب صراف آلي\nمبلغ: SAR 500\nبطاقة: 1234");
        assertEquals(Category.CASH, atm.category);
        d.capture(atm, "a1", at(2026, 12, 20, 18));
        Txn food = new Txn(50, Txn.EXPENSE, Category.FOOD, "بقالة الحي", at(2026, 12, 21, 20));
        food.cash = true;
        d.add(food);
        assertEquals(450, d.cashBalance(), E);
        Budget b = d.budget(d.cycle(LocalDate.of(2026, 12, 21)));
        assertEquals(500, b.spent, E);
        assertEquals(50, b.categories.get(Category.FOOD).spent, E);
        assertEquals(450, b.categories.get(Category.CASH).spent, E);
        assertEquals(0, Budget.spentOn(d.txns, LocalDate.of(2026, 12, 21)), E);
    }

    @Test
    public void paydayPlanIncludesOvertimeAndCapsAtTarget() {
        Data d = salaryData();
        d.overtimeCache.put(YearMonth.of(2026, 11), 1500.0);
        Goal w = new Goal();
        w.id = 80;
        w.name = "العرس";
        w.target = 20000;
        w.monthly = 2250;
        Goal e = new Goal();
        e.id = 81;
        e.name = "طوارئ";
        e.target = 17000;
        e.initial = 16000;
        e.monthly = 1750;
        d.goals.add(w);
        d.goals.add(e);
        d.settings.overtimeGoal = e.id;
        Cycle jan = d.cycle(YearMonth.of(2027, 1));
        java.util.List<Data.PlanLine> plan = d.plan(jan);
        assertEquals(2, plan.size());
        assertEquals(2250, plan.get(0).planned, E);
        assertEquals(1000, plan.get(1).planned, E); // لا يتجاوز الباقي للهدف
        assertEquals(3250, Data.planRest(plan), E);
        assertEquals(3250, d.depositPlan(jan, jan.start), E);
        assertEquals(0, Data.planRest(d.plan(jan)), E);
        assertEquals(17000, d.savedIn(e), E);
    }

    @Test
    public void yearlyCommitmentIsFundedMonthly() {
        Data d = salaryData();
        Commitment reg = new Commitment();
        reg.id = 90;
        reg.name = "تجديد الاستمارة";
        reg.amount = 1200;
        reg.day = 1;
        reg.yearly = true;
        reg.dueMonth = 3;
        reg.category = Category.CAR;
        d.commitments.add(reg);
        d.syncYearlyFund();
        Goal fund = d.yearlyFund(false);
        assertNotNull(fund);
        assertEquals(1200, fund.target, E);
        assertEquals(100, d.monthlyOf(fund), E);
        // يُستحق فقط في الدورة التي فيها 1 مارس (دورة فبراير لأن الراتب يوم 13)
        assertEquals(0, d.budget(d.cycle(YearMonth.of(2027, 1))).commitments, E);
        assertEquals(1200, d.budget(d.cycle(YearMonth.of(2027, 2))).commitments, E);
        assertEquals(0, d.budget(d.cycle(YearMonth.of(2027, 3))).commitments, E);
        assertEquals(LocalDate.of(2027, 3, 1), reg.nextYearlyDue(LocalDate.of(2026, 12, 9)));
        d.deposit(fund, 300, LocalDate.of(2026, 12, 20));
        d.payCommitment(reg, LocalDate.of(2027, 3, 1));
        assertEquals(0, d.savedIn(fund), E);
        Budget feb = d.budget(d.cycle(YearMonth.of(2027, 2)));
        assertEquals(1200, feb.spent, E);
        assertEquals(300, feb.extraIncome, E); // ما سُحب من الصندوق يغطي جزءاً من الاستمارة
        reg.active = false;
        d.syncYearlyFund();
        assertEquals(0, fund.target, E);
    }

    @Test
    public void loanRemainingTotal() {
        Commitment c = new Commitment();
        c.amount = 1500;
        c.end = YearMonth.of(2027, 6);
        assertEquals(1500 * 7, c.remainingTotal(YearMonth.of(2026, 12)), E);
        c.end = null;
        assertEquals(-1, c.remainingTotal(YearMonth.of(2026, 12)), E);
    }

    @Test
    public void zakatAfterOneHijriYearAboveNisab() {
        Data d = salaryData();
        d.settings.goldGram = 300; // النصاب 25,500
        Goal g = new Goal();
        g.id = 100;
        g.target = 40000;
        g.initial = 30000;
        d.goals.add(g);
        LocalDate start = LocalDate.of(2026, 12, 9);
        assertFalse(d.zakatDue(start));
        assertEquals(start, d.settings.zakatStart);
        LocalDate end = Data.hawlEnd(start);
        long days = java.time.temporal.ChronoUnit.DAYS.between(start, end);
        assertTrue(days >= 354 && days <= 355);
        assertFalse(d.zakatDue(end.minusDays(1)));
        assertTrue(d.zakatDue(end));
        assertEquals(750, d.zakatAmount(), E);
        d.payZakat(750, end);
        assertEquals(end, d.settings.zakatStart);
        // نقصت المدخرات عن النصاب: يُلغى الحول
        g.initial = 1000;
        assertFalse(d.zakatDue(end.plusDays(1)));
        assertNull(d.settings.zakatStart);
    }

    @Test
    public void balanceAdjustment() {
        Data d = salaryData();
        LocalDate today = LocalDate.now();
        Budget b = d.budget(d.cycle(today));
        double expected = b.remaining() + b.reserved;
        Txn t = d.adjustTo(expected - 2300, today);
        assertNotNull(t);
        assertEquals(Txn.ADJUST, t.source);
        assertEquals(2300, t.amount, E);
        assertNull(d.adjustTo(expected - 2300, today));
        // التسوية لا تدخل في ميزانية «أخرى» ولا في «صرفت اليوم»
        d.category(Category.OTHER).budget = 700;
        b = d.budget(d.cycle(today));
        assertEquals(2300, b.spent, E);
        assertEquals(2300, b.adjusted, E);
        assertEquals(0, b.categories.get(Category.OTHER).spent, E);
        assertEquals(0, Budget.spentOn(d.txns, today), E);
    }

    @Test
    public void detectsMonthlySubscriptions() {
        Data d = salaryData();
        for (int m = 10; m <= 12; m++) {
            Txn t = new Txn(29.99, Txn.EXPENSE, Category.BILLS, "SHAHID VIP", at(2026, m, 15, 9));
            t.source = Txn.SMS;
            d.add(t);
        }
        // المقهى يتكرر عدة مرات في الدورة: ليس اشتراكاً
        for (int day = 14; day <= 20; day++) {
            Txn t = new Txn(18, Txn.EXPENSE, Category.FOOD, "STARBUCKS", at(2026, 11, day, 8));
            t.source = Txn.SMS;
            d.add(t);
            Txn u = new Txn(18, Txn.EXPENSE, Category.FOOD, "STARBUCKS", at(2026, 12, day, 8));
            u.source = Txn.SMS;
            d.add(u);
        }
        java.util.List<Data.Subscription> subs = d.subscriptions(LocalDate.of(2026, 12, 20));
        assertEquals(1, subs.size());
        assertEquals("SHAHID VIP", subs.get(0).name);
        d.dismissedSubs.add(Data.merchantKey("SHAHID VIP"));
        assertTrue(d.subscriptions(LocalDate.of(2026, 12, 20)).isEmpty());
    }

    @Test
    public void newFieldsSurviveBackup() throws Exception {
        Data d = salaryData();
        d.settings.goldGram = 310;
        d.settings.zakatStart = LocalDate.of(2026, 12, 1);
        d.settings.overtimeGoal = 5;
        d.settings.requireKey = true;
        String key = d.settings.bankKey();
        Goal g = new Goal();
        g.id = 5;
        g.name = "العرس";
        g.target = 20000;
        g.monthly = 2250;
        Goal.Item it = new Goal.Item();
        it.name = "القاعة";
        it.estimate = 6000;
        it.paid = 1000;
        g.items.add(it);
        d.goals.add(g);
        Commitment c = new Commitment();
        c.id = 6;
        c.yearly = true;
        c.dueMonth = 7;
        d.commitments.add(c);
        Txn t = new Txn(20, Txn.EXPENSE, Category.FOOD, "x", at(2026, 12, 20, 9));
        t.cash = true;
        d.add(t);
        d.learnMerchant("SASCO Station", Category.FUEL);
        d.dismissedSubs.add("shahid");
        Data r = Data.fromJson(d.toJsonString());
        assertEquals(310, r.settings.goldGram, E);
        assertEquals(LocalDate.of(2026, 12, 1), r.settings.zakatStart);
        assertEquals(5, r.settings.overtimeGoal);
        assertTrue(r.settings.requireKey);
        assertEquals(key, r.settings.bankKey());
        assertEquals(2250, r.goals.get(0).monthly, E);
        assertEquals("القاعة", r.goals.get(0).items.get(0).name);
        assertEquals(1000, r.goals.get(0).itemsPaid(), E);
        assertTrue(r.commitments.get(0).yearly);
        assertEquals(7, r.commitments.get(0).dueMonth);
        assertTrue(r.txns.get(0).cash);
        assertEquals(Long.valueOf(Category.FUEL), r.merchantCats.get(Data.merchantKey("SASCO Station")));
        assertTrue(r.dismissedSubs.contains("shahid"));
    }

    @Test
    public void oldBackupGetsCashCategory() throws Exception {
        Data d = salaryData();
        d.categories.removeIf(c -> c.id == Category.CASH);
        Data r = Data.fromJson(d.toJsonString());
        assertEquals(Category.CASH, r.category(Category.CASH).id);
    }

    /* ---------------- الراتب المبكر، الاسترداد، الدفع من هدف، التقسيم، المسموح ---------------- */

    @Test
    public void earlySalaryStartsTheNewCycle() {
        Data d = salaryData();
        assertEquals(YearMonth.of(2026, 11), d.cycle(LocalDate.of(2026, 12, 10)).month);
        // نزل الراتب يوم 10 بدلاً من 13 وبمبلغ مختلف
        assertEquals(YearMonth.of(2026, 12), d.salaryArrived(10250, LocalDate.of(2026, 12, 10)));
        Cycle dec = d.cycle(LocalDate.of(2026, 12, 10));
        assertEquals(YearMonth.of(2026, 12), dec.month);
        assertEquals(LocalDate.of(2026, 12, 10), dec.start);
        assertEquals(LocalDate.of(2027, 1, 12), dec.end);
        Cycle nov = d.cycle(YearMonth.of(2026, 11));
        assertEquals(LocalDate.of(2026, 12, 9), nov.end);
        assertEquals(nov, dec.prev(13));
        assertEquals(10250, d.budget(dec).salary, E);
        // راتب في موعده لا يغيّر شيئاً، وبعيداً عن الموعد يُتجاهل
        assertEquals(YearMonth.of(2027, 1), d.salaryArrived(10000, LocalDate.of(2027, 1, 13)));
        assertEquals(LocalDate.of(2027, 1, 13), d.cycle(YearMonth.of(2027, 1)).start);
        assertEquals(10000, d.budget(d.cycle(YearMonth.of(2027, 1))).salary, E);
        assertNull(d.salaryArrived(10000, LocalDate.of(2027, 1, 28)));
        Data r = roundTrip(d);
        assertEquals(LocalDate.of(2026, 12, 10), r.cycle(YearMonth.of(2026, 12)).start);
        assertEquals(10250, r.budget(r.cycle(YearMonth.of(2026, 12))).salary, E);
    }

    /* ---------------- طريقة الدفع: تحويل مسجل أو كاش، دون احتساب مرتين ---------------- */

    @Test
    public void debtPaidByTransferOfDifferentAmountIsCountedOnce() {
        Data d = salaryData();
        Debt debt = new Debt();
        debt.id = 80;
        debt.person = "عبدوش";
        debt.amount = 800;
        d.debts.add(debt);
        // حوّل 700 فقط، فسُجّلت الحوالة مصروفاً من رسالة البنك
        assertEquals(Data.Capture.ADDED, d.capture(sms(700, "TRANSFER"), "d1", at(2026, 12, 14, 10)).status);
        java.util.List<Txn> banks = d.unlinkedBank(LocalDate.of(2026, 12, 14), 10);
        assertEquals(1, banks.size());
        d.payDebtWith(debt, 800, LocalDate.of(2026, 12, 14), Data.PAY_BANK_TXN, banks.get(0));
        Budget b = d.budget(d.cycle(LocalDate.of(2026, 12, 14)));
        assertEquals(700, b.spent, E);
        assertEquals(1, d.txns.size());
        assertEquals(Category.DEBTS, d.txns.get(0).category);
        assertEquals(700, debt.paid, E);
        assertEquals(100, debt.rest(), E);
        assertTrue(d.unlinkedBank(LocalDate.of(2026, 12, 14), 10).isEmpty());
        // الباقي سُجّل سابقاً يدوياً: لا يُسجَّل مرة ثانية
        d.payDebtWith(debt, 100, LocalDate.of(2026, 12, 14), Data.PAY_NONE, null);
        assertEquals(0, debt.rest(), E);
        assertEquals(1, d.txns.size());
    }

    @Test
    public void commitmentPaidFromWithdrawnCashIsCountedOnce() {
        Data d = salaryData();
        Commitment fam = new Commitment();
        fam.id = 60;
        fam.name = "مصاريف العائلة";
        fam.amount = 1500;
        fam.day = 20;
        fam.category = Category.FAMILY;
        d.commitments.add(fam);
        LocalDate day = LocalDate.of(2026, 12, 16);
        Cycle cy = d.cycle(day);
        // سحب 1500 من الصراف ثم دفعها للعائلة نقداً
        Txn atm = new Txn(1500, Txn.EXPENSE, Category.CASH, "صراف", at(2026, 12, 16, 9));
        d.add(atm);
        Budget b = d.budget(cy);
        assertEquals(1500, b.reserved, E);
        assertEquals(3000, b.spent + b.reserved, E);
        d.payCommitmentWith(fam, cy, day, Data.PAY_CASH, null);
        b = d.budget(cy);
        assertEquals(1500, b.spent, E);
        assertEquals(0, b.reserved, E);
        assertEquals(0, d.cashBalance(), E);
        // يوم الاستحقاق لا يُسجَّل مرة ثانية
        assertEquals(0, d.autoPayDue(LocalDate.of(2026, 12, 20)));
        // إلغاء «دُفع» يحذف الدفعة النقدية ويعيد الحجز
        d.unpayCommitment(fam, cy);
        b = d.budget(cy);
        assertEquals(1500, b.reserved, E);
        assertEquals(1500, d.cashBalance(), E);
    }

    @Test
    public void commitmentPaidByRecordedTransferAndAutoPaidMarkedCash() {
        Data d = salaryData();
        Commitment fam = new Commitment();
        fam.id = 61;
        fam.name = "مصاريف العائلة";
        fam.amount = 1500;
        fam.day = 20;
        fam.category = Category.FAMILY;
        d.commitments.add(fam);
        LocalDate day = LocalDate.of(2026, 12, 14);
        Cycle cy = d.cycle(day);
        // حوّل للعائلة 1400 بدل 1500 قبل الموعد بأيام
        assertEquals(Data.Capture.ADDED, d.capture(sms(1400, "TRANSFER"), "f1", at(2026, 12, 14, 10)).status);
        Txn bank = d.unlinkedBank(day, 10).get(0);
        d.payCommitmentWith(fam, cy, day, Data.PAY_BANK_TXN, bank);
        Budget b = d.budget(cy);
        assertEquals(1400, b.spent, E);
        assertEquals(0, b.reserved, E);
        assertEquals(1, d.txns.size());
        assertEquals(0, d.autoPayDue(LocalDate.of(2026, 12, 20)));
        // التراجع يعيد رسالة البنك مصروفاً عادياً
        d.unpayCommitment(fam, cy);
        assertEquals(1, d.txns.size());
        assertEquals(Txn.SMS, d.txns.get(0).source);
        assertEquals(1400, d.budget(cy).spent, E);
        assertEquals(1500, d.budget(cy).reserved, E);
        // التزام سُجّل تلقائياً ثم تبيّن أنه دُفع من كاش مسحوب
        d.removeTxn(d.txns.get(0).id);
        d.add(new Txn(1500, Txn.EXPENSE, Category.CASH, "صراف", at(2026, 12, 19, 9)));
        java.util.List<Txn> made = d.autoPay(LocalDate.of(2026, 12, 20));
        assertEquals(1, made.size());
        assertEquals(3000, d.budget(cy).spent, E);
        assertEquals(1, d.markCash(new long[]{made.get(0).id}));
        b = d.budget(cy);
        assertEquals(1500, b.spent, E);
        assertEquals(0, b.reserved, E);
        assertTrue(roundTrip(d).txn(made.get(0).id).cash);
    }

    /* ---------------- صندوق المراجعة، التحويل الداخلي، التقسيط، العملات، الراتب المتأخر ---------------- */

    private static SmsParser.Result parse(String text) {
        SmsParser.Result r = SmsParser.parse(text);
        assertNotNull(text, r);
        return r;
    }

    @Test
    public void transferNeedsReviewAndOwnTransferIsNotSpending() {
        Data d = salaryData();
        LocalDate day = LocalDate.of(2026, 12, 15);
        SmsParser.Result r = parse("حوالة صادرة\nمبلغ: SAR 2000\nإلى: AHMED SAVINGS\nالرصيد: 5,400.50");
        assertTrue(r.transfer);
        assertEquals(5400.5, r.balance, E);
        Data.Capture c = d.capture(r, "x1", at(2026, 12, 15, 9));
        assertEquals(Data.Capture.ADDED, c.status);
        assertTrue(c.txn.review);
        assertEquals(1, d.reviewQueue().size());
        assertEquals(5400.5, d.settings.bankBalance, E);
        assertEquals(2000, d.budget(d.cycle(day)).spent, E);
        d.markTransfer(c.txn);
        assertTrue(d.reviewQueue().isEmpty());
        assertEquals(0, d.budget(d.cycle(day)).spent, E);
        // الحوالة القادمة لنفس الحساب تُعرف تلقائياً
        Data.Capture c2 = d.capture(parse("حوالة صادرة\nمبلغ: SAR 500\nإلى: AHMED SAVINGS"), "x2", at(2026, 12, 20, 9));
        assertEquals(Txn.TRANSFER, c2.txn.type);
        assertFalse(c2.txn.review);
        assertEquals(0, d.budget(d.cycle(day)).spent, E);
        Data rt = roundTrip(d);
        assertEquals(Txn.TRANSFER, rt.txn(c2.txn.id).type);
        // مشتريات عادية وسحب الصراف لا تحتاج مراجعة، والمبالغ الكبيرة تحتاج
        assertFalse(d.capture(sms(45, "STARBUCKS"), "x3", at(2026, 12, 20, 10)).txn.review);
        assertFalse(d.capture(parse("سحب نقدي\nمبلغ: SAR 1500\nصراف"), "x4", at(2026, 12, 20, 11)).txn.review);
        assertTrue(d.capture(sms(1800, "EXTRA STORES"), "x5", at(2026, 12, 20, 12)).txn.review);
        d.settings.reviewOn = false;
        assertFalse(d.capture(parse("حوالة صادرة\nمبلغ: SAR 300\nإلى: خالد"), "x6", at(2026, 12, 20, 13)).txn.review);
    }

    @Test
    public void reviewResolvesToDebtCommitmentOrGoal() {
        Data d = salaryData();
        Debt debt = new Debt();
        debt.id = 90;
        debt.person = "عبدوش";
        debt.amount = 800;
        d.debts.add(debt);
        Commitment fam = new Commitment();
        fam.id = 91;
        fam.name = "العائلة";
        fam.amount = 1500;
        fam.day = 25;
        fam.category = Category.FAMILY;
        d.commitments.add(fam);
        Goal g = new Goal();
        g.id = 92;
        g.name = "طوارئ";
        g.target = 17000;
        d.goals.add(g);
        LocalDate day = LocalDate.of(2026, 12, 15);
        Txn a = d.capture(parse("حوالة صادرة\nمبلغ: SAR 700\nإلى: عبدالله"), "r1", at(2026, 12, 15, 9)).txn;
        Txn b2 = d.capture(parse("حوالة صادرة\nمبلغ: SAR 1400\nإلى: الوالد"), "r2", at(2026, 12, 15, 10)).txn;
        Txn c = d.capture(parse("حوالة صادرة\nمبلغ: SAR 1750\nإلى: حساب الادخار"), "r3", at(2026, 12, 15, 11)).txn;
        assertEquals(3, d.reviewQueue().size());
        d.resolveDebt(a, debt);
        d.resolveCommitment(b2, fam);
        d.resolveGoal(c, g);
        assertTrue(d.reviewQueue().isEmpty());
        Budget b = d.budget(d.cycle(day));
        assertEquals(2100, b.spent, E);
        assertEquals(0, b.reserved, E);
        assertEquals(1750, b.saved, E);
        assertEquals(100, debt.rest(), E);
        assertEquals(1750, d.savedIn(g), E);
        assertEquals(3, d.txns.size());
    }

    @Test
    public void installmentBecomesCommitment() {
        Data d = salaryData();
        SmsParser.Result r = parse("شراء عبر الإنترنت\nمبلغ: SAR 250\nلدى: TABBY*NOON");
        assertTrue(r.bnpl);
        Txn t = d.capture(r, "b1", at(2026, 12, 16, 9)).txn;
        assertTrue(t.review);
        Commitment c = d.installment(t, 3, "");
        assertFalse(t.review);
        assertEquals(Txn.COMMITMENT, t.source);
        assertEquals(java.time.YearMonth.of(2026, 12), c.start);
        assertEquals(java.time.YearMonth.of(2027, 3), c.end);
        Cycle dec = d.cycle(LocalDate.of(2026, 12, 16));
        Budget b = d.budget(dec);
        assertEquals(250, b.spent, E);
        assertEquals(0, b.reserved, E);
        assertEquals(250, d.budget(dec.next(13)).reserved, E);
        assertEquals(0, d.budget(d.cycle(java.time.YearMonth.of(2027, 4))).reserved, E);
    }

    @Test
    public void foreignCurrencyPurchase() {
        SmsParser.Result r = parse("شراء عبر الإنترنت\nمبلغ: USD 20\nلدى: NETFLIX");
        assertEquals(75, r.amount, E);
        assertEquals("USD 20", r.fx);
        Data d = salaryData();
        Txn t = d.capture(r, "f1", at(2026, 12, 16, 9)).txn;
        assertTrue(t.review);
        assertTrue(t.note.contains("USD 20"));
        // إذا ذُكر المبلغ بالريال يُعتمد
        assertEquals(76.4, parse("شراء\nمبلغ: SAR 76.40\nبقيمة USD 20\nلدى: NETFLIX").amount, E);
    }

    @Test
    public void lateSalaryKeepsCycleOpen() {
        Data d = salaryData();
        assertNull(d.waitingSalary(LocalDate.of(2026, 12, 13))); // لم تصل رسالة راتب من قبل
        d.salaryArrived(10000, LocalDate.of(2026, 11, 13));
        d.bindStarts(LocalDate.of(2026, 12, 13));
        assertEquals(java.time.YearMonth.of(2026, 12), d.waitingSalary(LocalDate.of(2026, 12, 13)));
        assertEquals(java.time.YearMonth.of(2026, 11), d.cycle(LocalDate.of(2026, 12, 13)).month);
        d.bindStarts(LocalDate.of(2026, 12, 14));
        assertEquals(java.time.YearMonth.of(2026, 11), d.cycle(LocalDate.of(2026, 12, 14)).month);
        // وصل يوم 15
        assertEquals(java.time.YearMonth.of(2026, 12), d.salaryArrived(10000, LocalDate.of(2026, 12, 15)));
        assertNull(d.waitingSalary(LocalDate.of(2026, 12, 15)));
        Cycle dec = d.cycle(LocalDate.of(2026, 12, 15));
        assertEquals(java.time.YearMonth.of(2026, 12), dec.month);
        assertEquals(LocalDate.of(2026, 12, 15), dec.start);
        assertEquals(LocalDate.of(2026, 12, 14), d.cycle(java.time.YearMonth.of(2026, 11)).end);
        // بعد أسبوع من الموعد تبدأ الدورة على أي حال
        d.bindStarts(LocalDate.of(2027, 1, 20));
        assertNull(d.waitingSalary(LocalDate.of(2027, 1, 20)));
        d.settings.waitSalary = false;
        assertNull(d.waitingSalary(LocalDate.of(2027, 1, 13)));
        d.bindStarts(LocalDate.of(2026, 12, 14));
    }

    @Test
    public void undoDeleteAndTomorrowAllowance() {
        Data d = salaryData();
        Txn t = d.add(new Txn(300, Txn.EXPENSE, Category.FOOD, "عشاء", at(2026, 12, 14, 20)));
        assertTrue(d.deleteTxn(t.id, 1000));
        assertNull(d.txn(t.id));
        assertNotNull(d.undoDelete());
        assertNotNull(d.txn(t.id));
        assertNull(d.undoDelete());
        Budget b = d.budget(d.cycle(LocalDate.of(2026, 12, 14)));
        int days = b.cycle.daysLeft(LocalDate.of(2026, 12, 14));
        assertEquals(b.remaining() / (days - 1), b.tomorrow(LocalDate.of(2026, 12, 14)), E);
        assertEquals(-1, b.tomorrow(b.cycle.end), E);
        assertEquals(b.remaining() + b.reserved, d.expectedBalance(LocalDate.of(2026, 12, 14)), E);
    }

    @Test
    public void fixingMerchantCategoryFixesEarlierPurchases() {
        Data d = salaryData();
        Txn a = d.capture(sms(30, "ABU ZAID HOUSE"), "m1", at(2026, 12, 14, 13)).txn;
        Txn b2 = d.capture(sms(42, "ABU ZAID HOUSE"), "m2", at(2026, 12, 15, 13)).txn;
        Txn other = d.capture(sms(10, "SOMETHING ELSE"), "m3", at(2026, 12, 15, 14)).txn;
        assertEquals(Category.OTHER, a.category);
        d.recategorize(b2, Category.FOOD);
        assertEquals(Category.FOOD, a.category);
        assertEquals(Category.OTHER, other.category);
        Budget bud = d.budget(d.cycle(LocalDate.of(2026, 12, 15)));
        assertEquals(72, bud.categories.get(Category.FOOD).spent, E);
        // والقادمة تُعرف تلقائياً
        assertEquals(Category.FOOD, d.capture(sms(25, "ABU ZAID HOUSE"), "m4", at(2026, 12, 16, 13)).txn.category);
    }

    /* ---------------- نقل الميزانية والترحيل، التوقع، الوسوم، القواعد، تقسيم الفاتورة ---------------- */

    @Test
    public void moveBudgetBetweenCategoriesAndRollover() {
        Data d = salaryData();
        d.category(Category.FOOD).budget = 600;
        d.category(Category.OTHER).budget = 700;
        Cycle dec = d.cycle(LocalDate.of(2026, 12, 15));
        d.add(new Txn(700, Txn.EXPENSE, Category.FOOD, "مطاعم", at(2026, 12, 15, 13)));
        Budget b = d.budget(dec);
        assertEquals(2, b.categories.get(Category.FOOD).level(80));
        double remaining = b.remaining();
        d.moveBudget(dec, Category.OTHER, Category.FOOD, 100);
        b = d.budget(dec);
        assertEquals(700, b.categories.get(Category.FOOD).budget(), E);
        assertEquals(600, b.categories.get(Category.OTHER).budget(), E);
        assertEquals(1, b.categories.get(Category.FOOD).level(80));
        assertEquals(remaining, b.remaining(), E);
        // لا يؤثر على الدورة التالية
        Cycle jan = dec.next(13);
        assertEquals(600, d.budget(jan).categories.get(Category.FOOD).budget(), E);
        // الترحيل: بقي من «أخرى» 600 ولم يُصرف منها شيء
        d.category(Category.OTHER).rollover = true;
        assertEquals(1300, d.budget(jan).categories.get(Category.OTHER).budget(), E);
        assertEquals(0, d.budget(jan).categories.get(Category.OTHER).carried - 600, E);
        // دورة لم يُستخدم فيها التطبيق لا تُرحَّل
        assertEquals(0, d.budget(dec).categories.get(Category.OTHER).carried, E);
        Data r = roundTrip(d);
        assertEquals(1, r.moves.size());
        assertTrue(r.category(Category.OTHER).rollover);
        assertEquals(700, r.budget(r.cycle(LocalDate.of(2026, 12, 15))).categories.get(Category.FOOD).budget(), E);
    }

    @Test
    public void forecastFromSpendingPace() {
        Data d = salaryData();
        Cycle dec = d.cycle(LocalDate.of(2026, 12, 15));
        assertTrue(Double.isNaN(d.budget(dec).forecast(d.txns, LocalDate.of(2026, 12, 16), 1000)));
        // 5 أيام بمعدل 200 يومياً، ومشترى كبير لمرة واحدة لا يُحسب معدلاً
        for (int k = 13; k <= 17; k++) d.add(new Txn(200, Txn.EXPENSE, Category.FOOD, "", at(2026, 12, k, 12)));
        d.add(new Txn(3000, Txn.EXPENSE, Category.SHOPPING, "جوال", at(2026, 12, 14, 12)));
        Budget b = d.budget(dec);
        int future = dec.daysLeft(LocalDate.of(2026, 12, 17)) - 1;
        assertEquals(b.remaining() - 200.0 * future, b.forecast(d.txns, LocalDate.of(2026, 12, 17), 1000), E);
    }

    @Test
    public void tagsAndRules() {
        Data d = salaryData();
        Txn a = d.add(new Txn(1000, Txn.EXPENSE, Category.SHOPPING, "ذهب", at(2026, 12, 14, 12)));
        a.tag = "العرس";
        Txn b2 = d.add(new Txn(300, Txn.EXPENSE, Category.FOOD, "عشاء الخطوبة", at(2026, 12, 15, 21)));
        b2.tag = "العرس";
        assertEquals(java.util.Arrays.asList("العرس"), d.tags());
        assertEquals(1300, d.tagTotal("العرس"), E);
        Txn sas = d.capture(sms(18, "SASCO Dirab 18"), "s1", at(2026, 12, 15, 9)).txn;
        assertEquals(Category.FUEL, sas.category);
        Data.Rule r = new Data.Rule();
        r.match = "sasco";
        r.category = Category.CAR;
        r.rename = "ساسكو";
        d.rules.add(r);
        assertEquals(1, d.applyRule(r, d.cycle(LocalDate.of(2026, 12, 15))));
        assertEquals("ساسكو", sas.note);
        assertEquals(Category.CAR, sas.category);
        Txn next = d.capture(sms(50, "SASCO Station 4"), "s2", at(2026, 12, 16, 9)).txn;
        assertEquals("ساسكو", next.note);
        assertEquals(Category.CAR, next.category);
        Data rt = roundTrip(d);
        assertEquals("sasco", rt.rules.get(0).match);
        assertEquals("العرس", rt.txn(a.id).tag);
    }

    @Test
    public void splitBillWithFriends() {
        Data d = salaryData();
        Txn t = d.capture(sms(210, "AL ROMANSIAH REST"), "g1", at(2026, 12, 15, 13)).txn;
        java.util.List<Debt> made = d.splitWithFriends(t, 70, java.util.Arrays.asList("خالد", " فهد "));
        assertEquals(2, made.size());
        assertEquals(70, t.amount, E);
        assertEquals(70, made.get(0).amount, E);
        assertEquals("فهد", made.get(1).person);
        assertEquals(140, d.debtsTotal(Debt.OWED_TO_ME), E);
        Budget b = d.budget(d.cycle(LocalDate.of(2026, 12, 15)));
        assertEquals(210, b.spent, E); // خرج من الحساب 210
        assertEquals(70, b.categories.get(Category.FOOD).spent, E); // نصيبي فقط في المطاعم
        // خالد سدّد
        d.payDebt(made.get(0), 70, LocalDate.of(2026, 12, 16), true);
        assertEquals(70, d.budget(d.cycle(LocalDate.of(2026, 12, 16))).extraIncome, E);
        assertTrue(d.splitWithFriends(t, 70, java.util.Collections.emptyList()).isEmpty()); // لا باقي
    }

    private static Data roundTrip(Data d) {
        try {
            return Data.fromJson(d.toJsonString());
        } catch (org.json.JSONException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    public void refundReducesMerchantSpending() {
        Data d = salaryData();
        d.capture(sms(300, "AMAZON SA"), "p1", at(2026, 12, 15, 10));
        assertEquals(Category.SHOPPING, d.txns.get(0).category);
        SmsParser.Result r = SmsParser.refund("استرداد\nمبلغ: SAR 120\nلدى: AMAZON SA");
        Txn t = d.captureRefund(r, "p2", at(2026, 12, 18, 10));
        assertNotNull(t);
        assertNull(d.captureRefund(r, "p2", at(2026, 12, 18, 10)));
        assertEquals(Txn.REFUND, t.source);
        Budget b = d.budget(d.cycle(LocalDate.of(2026, 12, 18)));
        assertEquals(180, b.spent, E);
        assertEquals(180, b.categories.get(Category.SHOPPING).spent, E);
        assertEquals(0, b.extraIncome, E);
    }

    @Test
    public void expensePaidFromGoalIsOutsideMonthlyBudget() {
        Data d = salaryData();
        Goal w = new Goal();
        w.id = 200;
        w.name = "العرس";
        w.target = 20000;
        w.initial = 5000;
        Goal.Item hall = new Goal.Item();
        hall.name = "القاعة";
        hall.estimate = 6000;
        w.items.add(hall);
        d.goals.add(w);
        Txn t = new Txn(2000, Txn.EXPENSE, Category.OTHER, "عربون القاعة", at(2026, 12, 20, 12));
        t.goal = w.id;
        t.item = "القاعة";
        d.add(t);
        d.payItem(t, t.amount);
        assertEquals(3000, d.savedIn(w), E);
        assertEquals(2000, hall.paid, E);
        Budget b = d.budget(d.cycle(LocalDate.of(2026, 12, 20)));
        assertEquals(0, b.spent, E);
        assertEquals(2000, b.fromGoals, E);
        assertEquals(10000, b.remaining(), E);
        d.removeTxn(t.id);
        assertEquals(0, hall.paid, E);
        assertEquals(5000, d.savedIn(w), E);
    }

    @Test
    public void splitExpense() {
        Data d = salaryData();
        Txn t = d.add(new Txn(400, Txn.EXPENSE, Category.GROCERY, "CARREFOUR", at(2026, 12, 20, 18)));
        Txn part = d.split(t, 120, Category.HOME);
        assertNotNull(part);
        assertNull(d.split(t, 280, Category.HOME));
        Budget b = d.budget(d.cycle(LocalDate.of(2026, 12, 20)));
        assertEquals(400, b.spent, E);
        assertEquals(280, b.categories.get(Category.GROCERY).spent, E);
        assertEquals(120, b.categories.get(Category.HOME).spent, E);
    }

    @Test
    public void dayAndWeekAllowance() {
        Data d = salaryData();
        Commitment car = new Commitment();
        car.id = 300;
        car.amount = 1500;
        car.day = 20;
        d.commitments.add(car);
        LocalDate day = LocalDate.of(2026, 12, 20); // الأحد
        d.autoPayDue(day);
        Txn food = new Txn(100, Txn.EXPENSE, Category.FOOD, "غداء", at(2026, 12, 20, 13));
        d.add(food);
        Budget b = d.budget(d.cycle(day));
        // الالتزام محجوز من أول الدورة: لا يُحسب في «صرفت اليوم»
        assertEquals(100, Budget.spentOn(d.txns, day), E);
        int left = b.cycle.daysLeft(day); // 24 يوماً حتى 12 يناير
        assertEquals((8500 - 100 + 100) / (double) left, b.dayBudget(d.txns, day), E);
        assertEquals(8500.0 / left - 100, b.leftToday(d.txns, day), E);
        double[] wk = b.week(d.txns, day);
        assertEquals(100, wk[1], E);
        // الأسبوع من السبت 19 إلى الجمعة 25 = 7 أيام
        assertEquals(8500.0 / b.cycle.daysLeft(LocalDate.of(2026, 12, 19)) * 7, wk[0], E);
    }

    @Test
    public void surplusBeforePayday() {
        Data d = salaryData();
        d.add(new Txn(9000, Txn.EXPENSE, Category.OTHER, "x", at(2026, 12, 20, 9)));
        assertEquals(0, d.surplus(LocalDate.of(2026, 12, 20)), E);
        Goal e = new Goal();
        e.id = 400;
        e.target = 17000;
        d.goals.add(e);
        d.settings.overtimeGoal = e.id;
        // يوم 11 يناير: باقي يومان، المتبقي 1000، ويبقى مسموح اليوم 500
        assertEquals(500, d.surplus(LocalDate.of(2027, 1, 11)), E);
        assertEquals(e, d.surplusGoal());
    }

    @Test
    public void favoritesAndQuickCategories() {
        Data d = salaryData();
        Data.Favorite f = new Data.Favorite();
        f.name = "قهوة";
        f.amount = 15;
        f.category = Category.FOOD;
        d.favorites.add(f);
        Txn t = d.addFavorite(f, at(2026, 12, 20, 8));
        assertEquals(15, t.amount, E);
        assertEquals(Category.FOOD, t.category);
        Data r = roundTrip(d);
        assertEquals("قهوة 15", r.favorites.get(0).label());
        for (int i = 0; i < 3; i++) d.add(new Txn(50, Txn.EXPENSE, Category.FUEL, "SASCO", at(2026, 12, 21, 8 + i)));
        java.util.List<Long> top = d.topCategories(2, Category.GROCERY);
        assertEquals(2, top.size());
        assertEquals(Long.valueOf(Category.FUEL), top.get(0));
        assertFalse(top.contains(Category.GROCERY));
        Txn s = d.add(new Txn(18, Txn.EXPENSE, Category.GROCERY, "SASCO Dirab", at(2026, 12, 22, 8)));
        s.source = Txn.SMS;
        d.recategorize(s, Category.FUEL);
        assertEquals(Long.valueOf(Category.FUEL), d.merchantCats.get(Data.merchantKey("SASCO Dirab")));
    }
}
