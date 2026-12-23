package com.dawam.tracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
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
        c.wholeHours = false;
        Record r = rec(SUNDAY, t(7, 0), t(17, 30));
        assertEquals(t(10, 30), r.stay());
        assertEquals(t(1, 30), r.overtime(c));
        assertEquals(0, r.shortage(c));

        Record shortDay = rec(SUNDAY, t(7, 0), t(15, 0));
        assertEquals(0, shortDay.overtime(c));
        assertEquals(t(1, 0), shortDay.shortage(c));
    }

    @Test
    public void overtimeCountsWholeHoursByDefault() {
        Config c = new Config();
        assertTrue(c.wholeHours);
        assertEquals(t(2, 0), rec(SUNDAY, t(7, 0), t(18, 5)).overtime(c));   // 2:05 → 2
        assertEquals(t(2, 0), rec(SUNDAY, t(7, 0), t(18, 8)).overtime(c));   // 2:08 → 2
        assertEquals(t(2, 0), rec(SUNDAY, t(7, 0), t(18, 59)).overtime(c));  // 2:59 → 2
        assertEquals(0, rec(SUNDAY, t(7, 0), t(16, 45)).overtime(c));        // 0:45 → 0
        assertEquals(t(3, 0), rec(FRIDAY, t(8, 0), t(11, 30)).overtime(c));  // عطلة 3:30 → 3
        // النقص لا يتأثر
        assertEquals(t(0, 15), rec(SUNDAY, t(7, 0), t(15, 45)).shortage(c));

        c.salaryDivisorDays = 30;
        c.salary = 5400;  // 20 للساعة
        ReportBuilder.Summary s = ReportBuilder.summarize(Arrays.asList(
                rec(SUNDAY, t(7, 0), t(18, 5)), rec(SUNDAY.plusDays(1), t(7, 0), t(17, 50))), c);
        assertEquals(t(3, 0), s.overtime);                    // 2 + 1 (وليس 2:05 + 1:50)
        assertEquals(3 * 20 * 1.5, s.overtimePay, 0.0001);

        c.wholeHours = false;
        assertEquals(t(2, 5), rec(SUNDAY, t(7, 0), t(18, 5)).overtime(c));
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
        c.lateCheckIn = false;
        assertFalse(Rules.shouldAutoCheckIn(c, SUNDAY, t(9, 1), null));
        c.lateCheckIn = true;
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
        // أرقام عربية وفاصلة عشرية عربية
        assertEquals(t(9, 0), Calc.hoursToMinutes("٩", -1));
        assertEquals(t(8, 30), Calc.hoursToMinutes("٨٫٥", -1));
        assertEquals(t(8, 30), Calc.hoursToMinutes("8,5", -1));
        assertEquals("8000.5", Calc.westernDigits(" ٨٠٠٠٫٥ "));
        assertEquals("9", Calc.minutesToHours(540));
        assertEquals("8.5", Calc.minutesToHours(510));
        assertEquals(t(9, 0), Calc.stay(t(22, 0), t(7, 0)));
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

    @Test
    public void lateCheckInUntilCheckOutWindow() {
        Config c = new Config();
        assertTrue(c.lateCheckIn);
        assertTrue(Rules.shouldAutoCheckIn(c, SUNDAY, t(9, 1), null));
        assertTrue(Rules.shouldAutoCheckIn(c, SUNDAY, t(15, 19), null));
        assertFalse(Rules.shouldAutoCheckIn(c, SUNDAY, t(15, 20), null));
        assertFalse(Rules.shouldAutoCheckIn(c, SUNDAY, t(20, 0), null));
        assertFalse(Rules.shouldAutoCheckIn(c, SUNDAY, t(4, 0), null));
    }

    @Test
    public void lateMinutes() {
        Config c = new Config();
        assertEquals(0, rec(SUNDAY, t(8, 59), Calc.NONE).late(c));
        assertEquals(25, rec(SUNDAY, t(9, 25), Calc.NONE).late(c));
        assertEquals("no lateness on days off", 0, rec(FRIDAY, t(11, 0), Calc.NONE).late(c));
    }

    @Test
    public void overtimePay() {
        Config c = new Config();
        c.wholeHours = false;
        assertEquals(0, c.hourlyRate(), 0.0001);
        c.salaryDivisorDays = 30;  // طريقة الأيام الثابتة
        c.salary = 5400;           // 5400 / 30 / 9 = 20 للساعة
        assertEquals(20, c.hourlyRate(), 0.0001);
        Record weekday = rec(SUNDAY, t(7, 0), t(18, 0));      // أوفر تايم ساعتان
        assertEquals(2 * 20 * 1.5, weekday.overtimePay(c), 0.0001);
        c.holidayRate = 2;
        Record friday = rec(FRIDAY, t(8, 0), t(11, 30));      // 3.5 ساعات في العطلة
        assertEquals(3.5 * 20 * 2, friday.overtimePay(c), 0.0001);

        ReportBuilder.Summary s = ReportBuilder.summarize(Arrays.asList(weekday, friday,
                rec(SUNDAY.plusDays(1), t(9, 30), t(18, 30))), c);
        assertEquals(60 + 140, s.overtimePay, 0.0001);
        assertEquals(1, s.lateDays);
        assertEquals(30, s.late);
    }

    @Test
    public void breakIsDeductedFromStay() {
        Config c = new Config();
        c.workMinutes = t(8, 0);    // 8 ساعات عمل
        c.breakMinutes = 60;        // دوام 8 ص – 5 م بساعة استراحة
        // 6 ص – 5 م: بقاء 11 ساعة، عمل 10، أوفر تايم ساعتان (وليس 3)
        Record early = rec(SUNDAY, t(6, 0), t(17, 0));
        assertEquals(t(11, 0), early.stay());
        assertEquals(t(10, 0), early.worked(c));
        assertEquals(t(2, 0), early.overtime(c));
        // 8 ص – 5 م: دوام كامل بلا أوفر تايم ولا نقص
        Record normal = rec(SUNDAY, t(8, 0), t(17, 0));
        assertEquals(0, normal.overtime(c));
        assertEquals(0, normal.shortage(c));
        // بقاء قصير (أقل من 5 ساعات) لا تُخصم منه استراحة
        assertEquals(t(3, 0), rec(FRIDAY, t(8, 0), t(11, 0)).worked(c));
        assertEquals(t(3, 0), rec(FRIDAY, t(8, 0), t(11, 0)).overtime(c));
        // الخصم تدريجي بعد الساعة الخامسة
        assertEquals(t(5, 0), c.workedMinutes(t(5, 30)));
        assertEquals(t(5, 0), c.workedMinutes(t(6, 0)));
        assertEquals(t(5, 30), c.workedMinutes(t(6, 30)));
        // وقت الانصراف المتوقع: 8 ساعات عمل تحتاج 9 ساعات بقاء
        assertEquals(t(9, 0), c.stayNeeded(c.workMinutes));
        // بدون استراحة لا يتغير شيء
        c.breakMinutes = 0;
        assertEquals(t(3, 0), early.overtime(c));
    }

    @Test
    public void autoPayDaysFollowsMonthAndWorkWeek() {
        Config c = new Config();     // الافتراضي: تلقائي، والدوام من الأحد إلى الخميس
        assertTrue(c.autoPayDays());
        assertEquals(23, c.workDaysInMonth(java.time.YearMonth.of(2026, 12)));
        assertEquals(20, c.workDaysInMonth(java.time.YearMonth.of(2026, 2)));
        c.salary = 8280;             // 8280 / 23 / 9 = 40 للساعة في ديسمبر 2026
        assertEquals(40, c.hourlyRate(java.time.YearMonth.of(2026, 12)), 0.0001);
        assertEquals(46, c.hourlyRate(java.time.YearMonth.of(2026, 2)), 0.0001);
        // يوم في ديسمبر يُحسب بأجر ديسمبر: ساعتا أوفر تايم × 40 × 1.5
        Record r = new Record(java.time.LocalDate.of(2026, 12, 6));
        r.in = t(7, 0);
        r.out = t(18, 0);
        assertEquals(2 * 40 * 1.5, r.overtimePay(c), 0.0001);
        // ستة أيام دوام في الأسبوع ترفع عدد الأيام وتخفض أجر الساعة
        c.workDaysMask |= Config.bit(java.time.DayOfWeek.SATURDAY);
        assertEquals(27, c.workDaysInMonth(java.time.YearMonth.of(2026, 12)));
    }

    @Test
    public void parseTypedTimes() {
        assertEquals(t(16, 30), Rules.parseTime("16:30"));
        assertEquals(t(4, 30), Rules.parseTime(" 4:30 "));
        assertEquals(t(16, 30), Rules.parseTime("1630"));
        assertEquals(t(9, 5), Rules.parseTime("905"));
        assertEquals(t(17, 0), Rules.parseTime("17"));
        assertEquals(t(16, 30), Rules.parseTime("١٦:٣٠"));
        assertEquals(t(16, 30), Rules.parseTime("16.30"));
        assertEquals(Calc.NONE, Rules.parseTime("25:00"));
        assertEquals(Calc.NONE, Rules.parseTime("abc"));
        assertEquals(Calc.NONE, Rules.parseTime(""));
    }

    @Test
    public void removeNote() {
        Record r = new Record(SUNDAY);
        r.appendNote("أ");
        r.appendNote("لم يُسجَّل الانصراف");
        r.removeNote("لم يُسجَّل الانصراف");
        assertEquals("أ", r.note);
    }

    @Test
    public void xlsxIsValidWorkbook() throws Exception {
        Config c = new Config();
        c.salary = 5400;
        c.employeeName = "أحمد & <فريق>";
        Record nov = rec(LocalDate.of(2026, 11, 1), t(7, 0), t(17, 0));
        nov.note = "موعد, \"طبيب\"";
        Record dec = rec(SUNDAY, t(6, 0), t(17, 0));
        Record open = rec(SUNDAY.plusDays(1), t(9, 15), Calc.NONE);
        byte[] xlsx = XlsxBuilder.build(Arrays.asList(nov, dec, open), c, java.time.YearMonth.of(2026, 12));

        java.util.Map<String, String> files = new java.util.HashMap<>();
        try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(xlsx))) {
            java.util.zip.ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                files.put(e.getName(), new String(zin.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        assertTrue(files.containsKey("[Content_Types].xml"));
        assertTrue(files.containsKey("xl/workbook.xml"));
        assertTrue(files.containsKey("xl/worksheets/sheet3.xml")); // الملخص + شهران
        javax.xml.parsers.DocumentBuilder db = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder();
        for (java.util.Map.Entry<String, String> f : files.entrySet()) {
            db.parse(new org.xml.sax.InputSource(new java.io.StringReader(f.getValue())));  // XML صالح
        }
        String wb = files.get("xl/workbook.xml");
        assertTrue(wb.contains("name=\"الملخص\""));
        assertTrue(wb.contains("name=\"ديسمبر 2026\""));
        String summary = files.get("xl/worksheets/sheet1.xml");
        assertTrue(summary.contains("أحمد &amp; &lt;فريق&gt;"));
        assertTrue(summary.contains("rightToLeft=\"1\""));
        String decSheet = files.get("xl/worksheets/sheet2.xml");
        assertTrue(decSheet.contains("المجموع حتى الآن"));
        assertTrue(files.get("xl/worksheets/sheet3.xml").contains("مجموع الشهر"));
        assertEquals("A", XlsxBuilder.colName(0));
        assertEquals("AA", XlsxBuilder.colName(26));
    }

    @Test
    public void backupRoundTrip() {
        Config c = new Config();
        c.ssid = "Office";
        c.salary = 7250.5;
        c.detectMode = Config.DETECT_EITHER;
        c.workLat = 24.7136;
        c.workLon = 46.6753;
        c.lateCheckIn = false;
        Record r = rec(SUNDAY, t(7, 0), t(16, 30));
        r.inSrc = Record.AUTO;
        r.note = "ملاحظة";
        c.wholeHours = false;
        String json = Backup.toJson(c, Arrays.asList(r, rec(FRIDAY, t(9, 0), Calc.NONE)));

        Backup.Data d = Backup.fromJson(json);
        assertEquals("Office", d.config.ssid);
        assertEquals(7250.5, d.config.salary, 0.0001);
        assertEquals(Config.DETECT_EITHER, d.config.detectMode);
        assertEquals(24.7136, d.config.workLat, 1e-9);
        assertFalse(d.config.lateCheckIn);
        assertFalse(d.config.wholeHours);
        assertEquals(2, d.records.size());
        assertEquals(SUNDAY, d.records.get(0).date);
        assertEquals(t(16, 30), d.records.get(0).out);
        assertEquals("ملاحظة", d.records.get(0).note);
        assertEquals(Calc.NONE, d.records.get(1).out);

        Config noLoc = Backup.fromJson(Backup.toJson(new Config(), Arrays.asList())).config;
        assertFalse(noLoc.hasWorkLocation());
        try {
            Backup.fromJson("{\"foo\":1}");
            org.junit.Assert.fail();
        } catch (IllegalArgumentException expected) {
            // ليس ملف نسخة احتياطية
        }
    }

    @Test
    public void detectionConfigured() {
        Config c = new Config();
        assertFalse(c.detectionConfigured());
        c.ssid = "Office";
        assertTrue(c.detectionConfigured());
        c.detectMode = Config.DETECT_LOCATION;
        assertFalse(c.detectionConfigured());
        c.workLat = 21.5;
        c.workLon = 39.2;
        assertTrue(c.detectionConfigured());
    }
}
