package io.github.chrislee0.datetime;

import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One field order, with the numeric widths and offset spelling observed so far. */
final class Candidate {
    static final String OFFSET = "{offset}";
    private static final Pattern NUMERIC_FIELDS = Pattern.compile("M+|d+|H+|h+");
    final String template;
    private final String shortFields;
    private final String offset;
    private DateTimeFormatter formatter;

    Candidate(String template, String shortFields, String offset) {
        this.template = template;
        this.shortFields = shortFields;
        this.offset = offset;
    }

    Candidate withDate(String date, String dateShortFields) {
        return new Candidate(date + template, dateShortFields + shortFields, offset);
    }

    Candidate merge(Candidate other) {
        if (offset != null && other.offset != null && !offset.equals(other.offset)) {
            return null;
        }
        String fields = shortFields;
        for (char field : other.shortFields.toCharArray()) {
            if (fields.indexOf(field) < 0) {
                fields += field;
            }
        }
        String mergedOffset = offset == null ? other.offset : offset;
        if (fields.equals(shortFields) && Objects.equals(mergedOffset, offset)) {
            return this;
        }
        return new Candidate(template, fields, mergedOffset);
    }

    String pattern() {
        StringBuffer result = new StringBuffer();
        Matcher matcher = NUMERIC_FIELDS.matcher(template);
        while (matcher.find()) {
            String field = matcher.group();
            if (field.length() == 2 && shortFields.indexOf(field.charAt(0)) >= 0) {
                matcher.appendReplacement(result, field.substring(0, 1));
            }
        }
        return matcher.appendTail(result).toString().replace(OFFSET, offset == null ? "XXX" : offset);
    }

    void validate(String sample) {
        if (formatter == null) {
            formatter = DateTimeFormatter.ofPattern(pattern(), Locale.ENGLISH)
                    .withResolverStyle(ResolverStyle.STRICT);
        }
        formatter.parse(sample);
    }

    String legacyPattern() {
        String pattern = pattern();
        if (pattern.contains("VV")) {
            throw new UnsupportedOperationException("SimpleDateFormat has no region-ID pattern (VV)");
        }
        int first = pattern.indexOf('S');
        if (first >= 0 && pattern.lastIndexOf('S') - first + 1 != 3) {
            throw new UnsupportedOperationException("SimpleDateFormat supports millisecond fractions (SSS) only");
        }
        return pattern.replace("uuuu", "yyyy");
    }
}
