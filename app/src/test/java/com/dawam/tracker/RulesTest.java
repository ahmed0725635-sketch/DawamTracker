package com.dawam.tracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;

public class RulesTest {
    // 2026-12-06 الأحد (يوم دوام)، 2026-12-11 الجمعة (عطلة)
    private static final LocalDate SUNDAY = LocalDate.of(2026, 12, 6);
    private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 11);

    private static int t(int h, int m) {
        return h * 60 + m;
    }

    private static Record rec(LocalDate d, int in, int out) {
        Record r = new Record(d);
        r.in = in;
        r.out = out;
        return r;
    }

    @Test
    public void defaultsMatchReadme() {
        Config c = new Config();
        assertEquals(t(9, 0), c.workMinutes);
        assertEquals(t(5, 30), c.inStart);
        assertEquals(t(9, 0), c.inEnd);
        assertEquals(t(15, 20), c.outStart);
        assertEquals(t(23, 0), c.outEnd);
        assertEquals(60, c.graceMinutes);
        assertEquals(t(8, 0), c.reminderAt);
        assertEquals(t(23, 50), c.resetAt);
        assertTrue(c.isWorkDay(SUNDAY));
        assertFalse(c.isWorkDay(FRIDAY));
        assertFalse(c.isWorkDay(LocalDate.of(2026, 12, 12))); // السبت
    }

    @Test
    public void overtimeIsStayMinusOfficialHours() {
        Config c = new Config();
        Record r = rec(SUNDAY, t(7, 0), t(17, 30));
        assertEquals(t(10, 30), r.stay());
        assertEquals(t(1, 30), r.overtime(c));
        assertEquals(0, r.shortage(c));

        Record shortDay = rec(SUNDAY, t(7, 0), t(15, 0));
        assertEquals(0, shortDay.overtime(c));
        assertEquals(t(1, 0), shortDay.shortage(c));
    }

    @Test
    public void weekendWorkIsAllOvertime() {
        Config c = new Config();
        Record r = rec(FRIDAY, t(9, 0), t(13, 0));
        assertEquals(t(4, 0), r.overtime(c));
        assertEquals(0, r.shortage(c));
    }

    @Test
    public void openRecordHasNoOvertime() {
        Record r = rec(SUNDAY, t(7, 0), Calc.NONE);
        assertTrue(r.isOpen());
        assertEquals(Calc.NONE, r.stay());
        assertEquals(0, r.overtime(new Config()));
    }

    @Test
    public void autoCheckInOnlyInsideWindowOnWorkDays() {
        Config c = new Config();
        assertTrue(Rules.shouldAutoCheckIn(c, SUNDAY, t(5, 30), null));
        assertTrue(Rules.shouldAutoCheckIn(c, SUNDAY, t(9, 0), null));
        assertFalse(Rules.shouldAutoCheckIn(c, SUNDAY, t(5, 29), null));
        assertFalse(Rules.shouldAutoCheckIn(c, SUNDAY, t(9, 1), null));
        assertFalse(Rules.shouldAutoCheckIn(c, FRIDAY, t(7, 0), null));
        assertFalse("already checked in",
                Rules.shouldAutoCheckIn(c, SUNDAY, t(7, 0), rec(SUNDAY, t(6, 50), Calc.NONE)));
        c.autoEnabled = false;
        assertFalse(Rules.shouldAutoCheckIn(c, SUNDAY, t(7, 0), null));
    }

    @Test
    public void graceStartsOnlyInsideCheckOutWindowForOpenRecord() {
        Config c = new Config();
        Record open = rec(SUNDAY, t(7, 0), Calc.NONE);
        assertTrue(Rules.shouldStartGrace(c, t(16, 0), open, 0));
        assertFalse("before window", Rules.shouldStartGrace(c, t(13, 0), open, 0));
        assertFalse("after window", Rules.shouldStartGrace(c, t(23, 30), open, 0));
        assertFalse("already pending", Rules.shouldStartGrace(c, t(16, 0), open, 123));
        assertFalse("closed", Rules.shouldStartGrace(c, t(16, 0), rec(SUNDAY, t(7, 0), t(16, 0)), 0));
        assertFalse("no record", Rules.shouldStartGrace(c, t(16, 0), null, 0));
    }

    @Test
    public void graceExpiresAfterConfiguredMinutes() {
        Config c = new Config();
        long start = Calc.toMillis(SUNDAY, t(16, 0));
        assertFalse(Rules.graceExpired(c, start, start + 59 * 60_000L));
        assertTrue(Rules.graceExpired(c, start, start + 60 * 60_000L));
        assertFalse(Rules.graceExpired(c, 0, start));
    }

    @Test
    public void estimatedCheckoutUsesLastDisconnectSameDay() {
        Record open = rec(SUNDAY, t(7, 0), Calc.NONE);
        long disc = Calc.toMillis(SUNDAY, t(14, 10));
        assertEquals(t(14, 10), Rules.estimatedCheckout(open, false, disc));
        assertEquals(Calc.NONE, Rules.estimatedCheckout(open, true, disc));
        assertEquals(Calc.NONE, Rules.estimatedCheckout(open, false, 0));
        assertEquals(Calc.NONE, Rules.estimatedCheckout(open, false, Calc.toMillis(SUNDAY.minusDays(1), t(20, 0))));
        assertEquals(Calc.NONE, Rules.estimatedCheckout(open, false, Calc.toMillis(SUNDAY, t(6, 0))));
    }

    @Test
    public void ssidMatching() {
        Config c = new Config();
        c.ssid = "Office-5G, Office";
        assertTrue(c.matchesSsid("\"Office\""));
        assertTrue(c.matchesSsid("office-5g"));
        assertFalse(c.matchesSsid("Home"));
        assertFalse(c.matchesSsid("<unknown ssid>"));
        c.ssid = "";
        assertFalse(c.matchesSsid(""));
    }

    @Test
    public void windowsAcrossMidnight() {
        assertTrue(Config.inWindow(t(23, 30), t(22, 0), t(2, 0)));
        assertTrue(Config.inWindow(t(1, 0), t(22, 0), t(2, 0)));
        assertFalse(Config.inWindow(t(12, 0), t(22, 0), t(2, 0)));
    }

    @Test
    public void formatting() {
        assertEquals("07:05", Calc.time(t(7, 5)));
        assertEquals("--:--", Calc.time(Calc.NONE));
        assertEquals("10:05", Calc.dur(t(10, 5)));
        assertEquals("0:00", Calc.dur(0));
        assertEquals(t(8, 30), Calc.hoursToMinutes("8.5", -1));
        assertEquals(-1, Calc.hoursToMinutes("abc", -1));
        assertEquals("9", Calc.minutesToHours(540));
        assertEquals("8.5", Calc.minutesToHours(510));
        assertEquals(t(9, 0), Calc.stay(t(22, 0), t(7, 0)));
    }

    @Test
    public void reportHasMonthlyTotalOnlyForFinishedMonths() {
        Config c = new Config();
        Record nov1 = rec(LocalDate.of(2026, 11, 1), t(7, 0), t(17, 0));  // الأحد: +1:00
        Record nov2 = rec(LocalDate.of(2026, 11, 2), t(7, 0), t(15, 30)); // الاثنين: نقص 0:30
        nov2.note = "موعد, طبيب";
        nov2.outSrc = Record.MANUAL;
        Record dec6 = rec(SUNDAY, t(6, 0), t(17, 0));                     // +2:00

        String csv = ReportBuilder.build(Arrays.asList(nov1, nov2, dec6), c, YearMonth.of(2026, 12));
        assertTrue(csv.startsWith(ReportBuilder.BOM + ReportBuilder.HEADER));
        assertTrue(csv.contains("2026-11-01,الأحد,07:00,17:00,10:00,1:00,0:00,"));
        assertTrue(csv.contains("\"انصراف يدوي - موعد, طبيب\""));
        assertTrue(csv.contains("مجموع نوفمبر 2026,أيام الحضور: 2,,,18:30,1:00,0:30,"));
        assertTrue(csv.contains("2026-12-06,الأحد,06:00,17:00,11:00,2:00,0:00,"));
        assertFalse("current month total is written when the next month starts",
                csv.contains("مجموع ديسمبر"));

        String next = ReportBuilder.build(Arrays.asList(nov1, nov2, dec6), c, YearMonth.of(2027, 1));
        assertTrue(next.contains("مجموع ديسمبر 2026,أيام الحضور: 1,,,11:00,2:00,0:00,"));
    }

    @Test
    public void summaryCountsOpenDaysButNotTheirHours() {
        Config c = new Config();
        ReportBuilder.Summary s = ReportBuilder.summarize(Arrays.asList(
                rec(SUNDAY, t(7, 0), t(17, 0)),
                rec(SUNDAY.plusDays(1), t(7, 0), Calc.NONE)), c);
        assertEquals(2, s.days);
        assertEquals(t(10, 0), s.stay);
        assertEquals(t(1, 0), s.overtime);
    }
}
