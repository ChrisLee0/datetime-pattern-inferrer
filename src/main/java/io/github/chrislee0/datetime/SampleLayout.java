package io.github.chrislee0.datetime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads separators and token widths before testing the possible calendar field orders. */
final class SampleLayout {
    private static final Pattern WEEKDAY = Pattern.compile(
            "(Mon(?:day)?|Tue(?:sday)?|Wed(?:nesday)?|Thu(?:rsday)?|Fri(?:day)?|Sat(?:urday)?|Sun(?:day)?)(,? )");
    private static final String MONTH = "Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?"
            + "|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?";
    private static final String TOKEN = "([0-9]{1,4}|" + MONTH + ")";
    private static final String SEP = "([-/. ]|, )";
    private static final Pattern SEPARATED = Pattern.compile(TOKEN + SEP + TOKEN + SEP + TOKEN);
    private static final Pattern COMPACT = Pattern.compile("([0-9]{4})([0-9]{2})([0-9]{2})");
    private static final Pattern CHINESE = Pattern.compile("([0-9]{4})年([0-9]{1,2})月([0-9]{1,2})日");
    private static final String REGION = "[A-Za-z][A-Za-z0-9._+-]*(?:/[A-Za-z0-9._+-]+)+";
    private static final Pattern CLOCK = Pattern.compile(
            "(?<join>[T ])(?<hour>[0-9]{1,2}):[0-9]{2}(?<seconds>:[0-9]{2}(?<fraction>[.,][0-9]{1,9})?)?"
            + "(?<ampm> (?:AM|PM))?(?:(?<space> ?)(?<zone>Z|[+-][0-9]{2}(?::?[0-9]{2})?|"
            + REGION + "|UTC|GMT|[A-Z]{2,5}))?(?<bracket>\\[" + REGION + "\\])?");
    private static final String[] ORDERS = {"YMD", "YDM", "DMY", "MDY"};

    static List<Candidate> candidates(String sample) {
        Matcher weekday = WEEKDAY.matcher(sample);
        String prefix = "";
        int start = 0;
        if (weekday.lookingAt()) {
            prefix = (weekday.group(1).length() == 3 ? "EEE" : "EEEE") + weekday.group(2);
            start = weekday.end();
        }
        Matcher date = CHINESE.matcher(sample).region(start, sample.length());
        if (date.lookingAt()) {
            return layouts(prefix, date.group(1), "年", date.group(2), "月", date.group(3),
                    "日", new String[]{"YMD"}, sample.substring(date.end()));
        }
        date = COMPACT.matcher(sample).region(start, sample.length());
        if (date.lookingAt()) {
            return layouts(prefix, date.group(1), "", date.group(2), "", date.group(3),
                    "", new String[]{"YMD", "YDM"}, sample.substring(date.end()));
        }
        date = SEPARATED.matcher(sample).region(start, sample.length());
        if (!date.lookingAt()) {
            return Collections.emptyList();
        }
        return layouts(prefix, date.group(1), date.group(2), date.group(3), date.group(4),
                date.group(5), "", ORDERS, sample.substring(date.end()));
    }

    private static List<Candidate> layouts(String prefix, String first, String sep1, String second,
            String sep2, String third, String suffix, String[] orders, String remainder) {
        Candidate clock = clock(remainder);
        if (clock == null) {
            return Collections.emptyList();
        }
        List<Candidate> result = new ArrayList<>();
        String[] values = {first, second, third};
        String[] separators = {"", sep1, sep2};
        for (String order : orders) {
            String[] fields = {field(order.charAt(0), first), field(order.charAt(1), second),
                    field(order.charAt(2), third)};
            if (fields[0] == null || fields[1] == null || fields[2] == null) {
                continue;
            }
            StringBuilder pattern = new StringBuilder(prefix);
            StringBuilder shortFields = new StringBuilder();
            for (int i = 0; i < fields.length; i++) {
                pattern.append(separators[i]).append(fields[i]);
                if (values[i].length() == 1) {
                    shortFields.append(fields[i].charAt(0));
                }
            }
            String date = pattern.append(suffix).toString();
            String widths = shortFields.toString();
            result.add(clock.withDate(date, widths));
            // Only May has identical short and full English spellings.
            if ("May".equals(values[order.indexOf('M')])) {
                result.add(clock.withDate(date.replace("MMM", "MMMM"), widths));
            }
        }
        return result;
    }

    private static String field(char role, String value) {
        if (Character.isDigit(value.charAt(0))) {
            if (role == 'Y') {
                return value.length() == 4 && !value.equals("0000") ? "uuuu" : null;
            }
            if (value.length() <= 2) {
                return role == 'M' ? "MM" : "dd";
            }
        } else if (role == 'M') {
            return value.length() == 3 ? "MMM" : "MMMM";
        }
        return null;
    }

    private static Candidate clock(String remainder) {
        if (remainder.isEmpty()) {
            return new Candidate("", "", null, "", 0);
        }
        Matcher m = CLOCK.matcher(remainder);
        if (!m.matches()) {
            return null;
        }
        String hour = m.group("ampm") == null ? "HH" : "hh";
        String shortFields = m.group("hour").length() == 1 ? hour.substring(0, 1) : "";
        StringBuilder pattern = new StringBuilder(m.group("join").equals("T") ? "'T'" : " ");
        pattern.append(hour).append(":mm");
        if (m.group("seconds") != null) {
            pattern.append(":ss").append(Candidate.FRACTION);
        }
        String fraction = m.group("fraction");
        String decimal = fraction == null ? "" : fraction.substring(0, 1);
        int fractionWidth = fraction == null ? 0 : fraction.length() - 1;
        if (m.group("ampm") != null) {
            pattern.append(" a");
        }
        String offset = null;
        String zone = m.group("zone");
        if (zone != null) {
            pattern.append(m.group("space"));
            if (zone.equals("Z") || zone.startsWith("+") || zone.startsWith("-")) {
                pattern.append(Candidate.OFFSET);
                if (!zone.equals("Z")) {
                    offset = zone.length() == 3 ? "X" : zone.contains(":") ? "XXX" : "XX";
                }
            } else {
                pattern.append(zone.contains("/") ? "VV" : "z");
            }
        }
        if (m.group("bracket") != null) {
            pattern.append("'['VV']'");
        }
        return new Candidate(pattern.toString(), shortFields, offset, decimal, fractionWidth);
    }

    private SampleLayout() {
    }
}
