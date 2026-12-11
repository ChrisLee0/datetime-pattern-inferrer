package io.github.chrislee0.datetime;

import org.junit.Test;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import static org.junit.Assert.*;

public class DateTimePatternInferrerTest {
    private static DateTimePatternInferrer feed(String... samples) {
        DateTimePatternInferrer inferrer = new DateTimePatternInferrer();
        for (String sample : samples) {
            inferrer.accept(sample);
        }
        return inferrer;
    }

    private static DateTimeFormatter modern(String pattern) {
        return DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    }

    private static Date legacyParse(String pattern, String sample) {
        SimpleDateFormat legacy = new SimpleDateFormat(pattern, Locale.ENGLISH);
        legacy.setLenient(false);
        legacy.setTimeZone(TimeZone.getTimeZone("UTC"));
        ParsePosition pos = new ParsePosition(0);
        Date result = legacy.parse(sample, pos);
        assertNotNull(sample, result);
        assertEquals(sample, sample.length(), pos.getIndex());
        return result;
    }

    @Test public void incrementalDecision() {
        DateTimePatternInferrer i = feed();
        assertFalse(i.isDetermined());
        assertTrue(i.getCandidatePatterns().isEmpty());
        assertThrows(IllegalStateException.class, i::getPattern);
        assertThrows(IllegalStateException.class, i::getFormatter);
        i.accept("2026-05-12");
        assertFalse(i.isDetermined());
        assertEquals(Arrays.asList("uuuu-MM-dd", "uuuu-dd-MM"), i.getCandidatePatterns());
        assertThrows(IllegalStateException.class, i::getSimpleDateFormatPattern);
        i.accept("2026-07-26");
        assertTrue(i.isDetermined());
        assertEquals("uuuu-MM-dd", i.getPattern());
        assertEquals("yyyy-MM-dd", i.getSimpleDateFormatPattern());
        assertEquals(LocalDate.of(2026, 5, 12), LocalDate.parse("2026-05-12", modern(i.getPattern())));
    }

    @Test public void numericLayouts() {
        String[][] cases = {
            {"2026-26-07", "uuuu-dd-MM"}, {"26/07/2026", "dd/MM/uuuu"},
            {"07/26/2026", "MM/dd/uuuu"}, {"26.7.2026", "dd.M.uuuu"},
            {"20260726", "uuuuMMdd"}, {"20262607", "uuuuddMM"},
            {"2026年7月2日", "uuuu年M月d日"}
        };
        for (String[] c : cases) {
            DateTimePatternInferrer i = feed(c[0]);
            assertEquals(c[0], c[1], i.getPattern());
            legacyParse(i.getSimpleDateFormatPattern(), c[0]);
        }
    }

    @Test public void shortAndFullMonthNames() {
        DateTimePatternInferrer i = feed("May 12, 2026");
        assertFalse(i.isDetermined());
        i.accept("Jan 26, 2026");
        assertEquals("MMM dd, uuuu", i.getPattern());
        assertEquals("MMMM dd, uuuu", feed("May 12, 2026", "January 26, 2026").getPattern());
        assertEquals("uuuu-dd-MMM'T'HH:mm", feed("2026-26-JanT14:30").getPattern());
        assertEquals("d MMM uuuu", feed("2 Jan 2026").getPattern());
        assertEquals("uuuu-MMMM-dd", feed("2026-January-26").getPattern());
    }

    @Test public void weekdayContributesEvidence() {
        String s = "Tue, 05/12/2026 14:30:00 GMT";
        DateTimePatternInferrer i = feed(s);
        assertEquals("EEE, MM/dd/uuuu HH:mm:ss z", i.getPattern());
        assertEquals(Instant.parse("2026-05-12T14:30:00Z"), legacyParse(i.getSimpleDateFormatPattern(), s).toInstant());
        assertThrows(IllegalArgumentException.class, () -> i.accept("Mon, 05/12/2026 14:30:00 GMT"));
        assertEquals("EEEE, dd MMMM uuuu", feed("Monday, 26 January 2026").getPattern());
    }

    @Test public void offsetsAndMillisecondsAgreeBetweenApis() {
        String[][] cases = {
            {"Z", "XXX", "13:05:06"}, {"+05", "X", "08:05:06"},
            {"+0530", "XX", "07:35:06"}, {"+05:30", "XXX", "07:35:06"},
            {"-03:30", "XXX", "16:35:06"}
        };
        for (String[] c : cases) {
            String sample = "2026-07-26T13:05:06.123" + c[0];
            DateTimePatternInferrer i = feed(sample);
            assertEquals("uuuu-MM-dd'T'HH:mm:ss.SSS" + c[1], i.getPattern());
            Instant expected = Instant.parse("2026-07-26T" + c[2] + ".123Z");
            assertEquals(expected, Instant.from(modern(i.getPattern()).parse(sample)));
            assertEquals(expected, legacyParse(i.getSimpleDateFormatPattern(), sample).toInstant());
        }
    }

    @Test public void zeroOffsetAccommodatesLaterOffsetEvidence() {
        String z = "2026-07-26T13:00Z";
        String compact = "2026-07-26T13:00+0530";
        String pattern = feed(z, compact).getPattern();
        assertEquals("uuuu-MM-dd'T'HH:mmXX", pattern);
        assertEquals(pattern, feed(compact, z).getPattern());
        assertEquals("uuuu-MM-dd'T'HH:mmXXX", feed(z).getPattern());
    }

    @Test public void twelveHourClockAndVariableWidths() {
        String s1 = "07/26/2026 09:05 AM";
        String s2 = "7/2/2026 1:12 PM";
        DateTimePatternInferrer i = feed(s1, s2);
        assertEquals("M/d/uuuu h:mm a", i.getPattern());
        assertEquals(i.getPattern(), feed(s2, s1).getPattern());
        assertEquals(Instant.parse("2026-07-02T13:12:00Z"), legacyParse(i.getSimpleDateFormatPattern(), s2).toInstant());
        modern(i.getPattern()).parse(s1);
        assertThrows(IllegalArgumentException.class, () -> i.accept("7/2/2026 13:12 PM"));
    }

    @Test public void regionAndFractionPrecision() {
        String s = "2026-07-26T13:05:06.123456789+08:00[Asia/Shanghai]";
        DateTimePatternInferrer i = feed(s);
        assertEquals("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSSXXX'['VV']'", i.getPattern());
        ZonedDateTime parsed = ZonedDateTime.parse(s, modern(i.getPattern()));
        assertEquals(123456789, parsed.getNano());
        assertEquals("Asia/Shanghai", parsed.getZone().getId());
        assertThrows(UnsupportedOperationException.class, i::getSimpleDateFormatPattern);
        assertEquals("uuuu-MM-dd HH:mm VV", feed("2026-07-26 13:05 Europe/Warsaw").getPattern());
        for (String f : Arrays.asList("1", "01", "0012", "123456", "123456789")) {
            DateTimePatternInferrer fraction = feed("2026-07-26T13:05:06." + f);
            assertThrows(UnsupportedOperationException.class, fraction::getSimpleDateFormatPattern);
        }
    }

    @Test public void strictValidationAndAtomicRejection() {
        DateTimePatternInferrer i = feed("2026-05-12");
        for (String bad : Arrays.asList(null, "", " ", "garbage", "2026-02-29", "2026-04-31",
                "2026-13-13", "2026/07/26", "2026-07-26junk")) {
            assertThrows(IllegalArgumentException.class, () -> i.accept(bad));
            assertEquals(2, i.getCandidatePatterns().size());
        }
        i.accept("2024-02-29");
        assertThrows(IllegalArgumentException.class, () -> i.accept("2026-26-07"));
        assertEquals("uuuu-MM-dd", i.getPattern());
        for (String bad : Arrays.asList("24:01", "14:60", "14:36:60", "14:36:00+19:00",
                "14:36:00[Unknown/Zone]")) {
            assertThrows(bad, IllegalArgumentException.class, () -> feed("2026-07-26T" + bad));
        }
    }

    @Test public void mixedMillisecondWidths() {
        String base = "2026-07-26 14:30:05";
        String[] fractions = {"", ".1", ".12", ".123"};
        int[] nanos = {0, 100000000, 120000000, 123000000};
        for (String first : fractions) {
            for (String second : fractions) {
                if (first.equals(second)) continue;
                DateTimePatternInferrer i = feed(base + first, base + second);
                assertEquals("uuuu-MM-dd HH:mm:ss[.SSS][.SS][.S]", i.getPattern());
                assertThrows(UnsupportedOperationException.class, i::getSimpleDateFormatPattern);
                for (int n = 0; n < fractions.length; n++) {
                    String sample = base + fractions[n];
                    i.accept(sample);
                    LocalDateTime parsed = LocalDateTime.parse(sample, i.getFormatter());
                    assertEquals(nanos[n], parsed.getNano());
                    assertEquals(parsed, LocalDateTime.parse(sample, modern(i.getPattern())));
                    assertEquals(parsed, LocalDateTime.parse(i.getFormatter().format(parsed), i.getFormatter()));
                }
                for (String bad : Arrays.asList(".", ".1234", ".120.12", "..12", ",12")) {
                    assertThrows(IllegalArgumentException.class, () -> i.accept(base + bad));
                    assertThrows(DateTimeParseException.class, () -> LocalDateTime.parse(base + bad, i.getFormatter()));
                }
            }
        }
    }

    @Test public void optionalFractionBeforeOffsetsAndAfterAnAmbiguousDate() {
        DateTimePatternInferrer i = feed("2026-05-12T14:30:05Z", "2026-06-07T14:30:05,12+0530");
        assertFalse(i.isDetermined());
        assertEquals(2, i.getCandidatePatterns().size());
        String sample = "2026-07-26T14:30:05,1+0530";
        i.accept(sample);
        assertEquals("uuuu-MM-dd'T'HH:mm:ss[,SSS][,SS][,S]XX", i.getPattern());
        assertEquals(Instant.parse("2026-07-26T09:00:05.1Z"), OffsetDateTime.parse(sample, i.getFormatter()).toInstant());
        assertThrows(IllegalArgumentException.class, () -> i.accept(sample.replace(',', '.')));
        assertThrows(IllegalArgumentException.class, () -> i.accept("2026-07-26T14:30+0530"));
    }

    @Test public void fixedPrecisionAndFormatterSnapshots() {
        String base = "2026-07-26 14:30:05";
        DateTimePatternInferrer i = feed(base + ".123", base + ".015");
        DateTimeFormatter fixed = i.getFormatter();
        assertEquals("yyyy-MM-dd HH:mm:ss.SSS", i.getSimpleDateFormatPattern());
        i.accept(base);
        assertThrows(DateTimeParseException.class, () -> fixed.parse(base));
        for (String first : Arrays.asList(".1234", ".123456789")) {
            DateTimePatternInferrer highPrecision = feed(base + first);
            for (String other : Arrays.asList("", ".1", ".12", ".123", ".12345")) {
                assertThrows(IllegalArgumentException.class, () -> highPrecision.accept(base + other));
            }
            assertEquals(base + first, highPrecision.getFormatter().format(LocalDateTime.parse(base + first, highPrecision.getFormatter())));
        }
    }
}
