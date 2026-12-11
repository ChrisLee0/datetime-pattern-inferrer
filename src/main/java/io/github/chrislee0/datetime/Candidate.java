package io.github.chrislee0.datetime;

import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One field order, with the numeric widths and offset spelling observed so far. */
final class Candidate {
    static final String OFFSET = "{offset}";
    static final String FRACTION = "{fraction}";
    private static final int VARIABLE_WIDTH = -1;
    private static final Pattern NUMERIC_FIELDS = Pattern.compile("M+|d+|H+|h+");
    final String template;
    private final String shortFields;
    private final String offset;
    private final String decimal;
    private final int fractionWidth;
    private DateTimeFormatter formatter;

    Candidate(String template, String shortFields, String offset, String decimal, int fractionWidth) {
        this.decimal = decimal;
        this.fractionWidth = fractionWidth;
        this.template = template;
        this.shortFields = shortFields;
        this.offset = offset;
    }

    Candidate withDate(String date, String dateShortFields) {
        return new Candidate(date + template, dateShortFields + shortFields, offset, decimal, fractionWidth);
    }

    Candidate merge(Candidate other) {
        if (offset != null && other.offset != null && !offset.equals(other.offset)) {
            return null;
        }
        if (!decimal.isEmpty() && !other.decimal.isEmpty() && !decimal.equals(other.decimal)) {
            return null;
        }
        int width = fractionWidth;
        if (width != other.fractionWidth) {
            if (width > 3 || other.fractionWidth > 3) {
                return null;
            }
            width = VARIABLE_WIDTH;
        }
        String separator = decimal.isEmpty() ? other.decimal : decimal;
        String fields = shortFields;
        for (char field : other.shortFields.toCharArray()) {
            if (fields.indexOf(field) < 0) {
                fields += field;
            }
        }
        String mergedOffset = offset == null ? other.offset : offset;
        if (fields.equals(shortFields) && Objects.equals(mergedOffset, offset) && width == fractionWidth) {
            return this;
        }
        return new Candidate(template, fields, mergedOffset, separator, width);
    }

    private String basePattern() {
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

    String pattern() {
        String fraction;
        if (fractionWidth == VARIABLE_WIDTH) {
            fraction = "[" + decimal + "SSS][" + decimal + "SS][" + decimal + "S]";
        } else {
            fraction = decimal + "SSSSSSSSS".substring(0, fractionWidth);
        }
        return basePattern().replace(FRACTION, fraction);
    }

    DateTimeFormatter formatter() {
        if (formatter == null) {
            DateTimeFormatterBuilder builder = new DateTimeFormatterBuilder();
            if (fractionWidth == VARIABLE_WIDTH) {
                String base = basePattern();
                int pos = base.indexOf(FRACTION);
                builder.appendPattern(base.substring(0, pos))
                        .optionalStart()
                        .appendLiteral(decimal)
                        .appendFraction(ChronoField.NANO_OF_SECOND, 1, 3, false)
                        .optionalEnd()
                        .appendPattern(base.substring(pos + FRACTION.length()));
            } else {
                builder.appendPattern(pattern());
            }
            formatter = builder.toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
        }
        return formatter;
    }

    void validate(String sample) {
        formatter().parse(sample);
    }

    String legacyPattern() {
        if (fractionWidth != 0 && fractionWidth != 3) {
            throw new UnsupportedOperationException("SimpleDateFormat requires a fixed millisecond field (SSS)");
        }
        String pattern = pattern();
        if (pattern.contains("VV")) {
            throw new UnsupportedOperationException("SimpleDateFormat has no region-ID pattern (VV)");
        }
        return pattern.replace("uuuu", "yyyy");
    }
}
