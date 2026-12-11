# DateTime Pattern Inferrer

Infer a Java date or timestamp pattern by feeding in samples from the same column or stream. The first value, `2026-05-12`, could mean May 12 or December 5. When the next value is `2026-07-26`, only the year-month-day order survives. The library targets Java 8 and has no runtime dependencies.

## Offline web tool

Download [index.html](./index.html) using GitHub’s **Download raw file** button, then open the saved file in your browser. The page includes all JavaScript, styles, fonts and time-zone data and works offline. Enter one date per line and click **Infer patterns** to see candidate Java patterns. Blank lines are skipped. If a line conflicts with earlier samples, the page shows its line number and keeps the candidates for the accepted rows above it.

## Quick start

```java
import io.github.chrislee0.datetime.DateTimePatternInferrer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;

DateTimePatternInferrer inferrer = new DateTimePatternInferrer();
inferrer.accept("2026-05-12");
System.out.println(inferrer.isDetermined());        // false
System.out.println(inferrer.getCandidatePatterns()); // [uuuu-MM-dd, uuuu-dd-MM]

inferrer.accept("2026-07-26");
if (inferrer.isDetermined()) {
    String pattern = inferrer.getPattern();                 // uuuu-MM-dd
    String legacy = inferrer.getSimpleDateFormatPattern();  // yyyy-MM-dd

    DateTimeFormatter formatter = DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.STRICT);
    LocalDate date = LocalDate.parse("2026-07-26", formatter);
}
```

For a CSV column, feed one value at a time. When all values stay ambiguous, report the remaining candidates so the caller can choose the date order.

```java
DateTimePatternInferrer inferrer = new DateTimePatternInferrer();
for (String value : columnSamples) {
    inferrer.accept(value);
    // Later rows can reveal a different fractional width, even after the date order is known.
}
```

## Timestamps and legacy parsing

```java
import java.text.SimpleDateFormat;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Locale;

String value = "2026-07-26T13:05:06.123+05:30";
DateTimePatternInferrer inferrer = new DateTimePatternInferrer();
inferrer.accept(value);

DateTimeFormatter modern = DateTimeFormatter.ofPattern(inferrer.getPattern(), Locale.ENGLISH);
OffsetDateTime timestamp = OffsetDateTime.parse(value, modern);

SimpleDateFormat legacy = new SimpleDateFormat(inferrer.getSimpleDateFormatPattern(), Locale.ENGLISH);
legacy.setLenient(false);
Date instant = legacy.parse(value); // Handle or declare ParseException.
```

## Optional fractional seconds

If timestamps with the same layout contain different fractional widths from zero to three, the inferrer accepts the entire 0–3 range. Zero means the decimal separator is absent. Both dot and comma decimals are supported; a column must use one separator consistently. Uniform samples retain their fixed pattern. Widths from four through nine still require a consistent precision.

```java
DateTimePatternInferrer inferrer = new DateTimePatternInferrer();
inferrer.accept("2026-07-26 14:30:05");
inferrer.accept("2026-07-26 14:30:05.12");

String readingPattern = inferrer.getPattern(); // uuuu-MM-dd HH:mm:ss[.SSS][.SS][.S]
DateTimeFormatter formatter = inferrer.getFormatter();
LocalDateTime value = LocalDateTime.parse("2026-07-26 14:30:05.12", formatter);
LocalDateTime wholeSeconds = value.withNano(0); // Discard the 120 milliseconds if desired.
```

For mixed widths, `getPattern()` returns consecutive optional groups for reading valid timestamps. Constructing a formatter directly from that string can print several fractions or accept repeated groups with matching values. Use `getFormatter()` to strictly parse a single optional fraction and format it once. The returned formatter is immutable and reflects the samples accepted up to that call. A single `SimpleDateFormat` pattern cannot express this layout.

## Formats and examples

| Sample or successive samples | Java 8 pattern |
| --- | --- |
| `06/07/2026` then `26/07/2026` | `dd/MM/uuuu` |
| `06/07/2026` then `07/26/2026` | `MM/dd/uuuu` |
| `20260726` | `uuuuMMdd` |
| `2026年7月2日` | `uuuu年M月d日` |
| `May 12, 2026` then `Jan 26, 2026` | `MMM dd, uuuu` |
| `May 12, 2026` then `January 26, 2026` | `MMMM dd, uuuu` |
| `Tue, 05/12/2026 14:30:00 GMT` | `EEE, MM/dd/uuuu HH:mm:ss z` |
| `26 Jul 2026 1:05 PM` | `dd MMM uuuu h:mm a` |
| `2026-07-26T13:05Z` | `uuuu-MM-dd'T'HH:mmXXX` |
| `2026-07-26T13:05:06.123+0530` | `uuuu-MM-dd'T'HH:mm:ss.SSSXX` |
| `2026-07-26T13:05:06+08:00[Asia/Shanghai]` | `uuuu-MM-dd'T'HH:mm:ssXXX'['VV']'` |

Supported dates use positive four-digit years, year-first or year-last separated dates, year-first eight-digit compact dates, or Chinese year/month/day markers. English text uses the spellings and capitalization of `Locale.ENGLISH`. A weekday prefix can supply evidence about the order. Time can follow a space or a literal `T`, with minutes, optional seconds, and fractional seconds after a dot or comma. Zones include `Z`, numeric offsets (`+05`, `+0530`, `+05:30`), recognized short names, and region IDs such as `Europe/Warsaw`. A short name such as `CST` can identify the pattern while leaving the geographic zone ambiguous.

## What “determined” means

- `isDetermined()` becomes true when one supported field layout remains. The determined-layout getters throw `IllegalStateException` before that point. `getCandidatePatterns()` returns an empty list before the first sample and an immutable snapshot thereafter.
- For numeric months, days and hours, two observed digits yield a two-letter pattern. A later single digit widens the field so the pattern can still parse every accepted sample. For offsets, `Z` alone defaults to `XXX`. A later numeric offset establishes its spelling. Feed the whole sample set if these details matter.
- A stream uses one structural layout, including separators, time components and the fractional-width rules above. A null, empty, invalid or conflicting sample throws `IllegalArgumentException` and preserves the previous candidates. Skip missing CSV cells in the caller if they are allowed. Two-digit years and time-only inputs are outside the supported grammar.
- `getPattern()` uses `uuuu` for strict ISO calendar resolution. `getSimpleDateFormatPattern()` uses `yyyy`. For fractions the legacy getter supports exactly three digits (`SSS`), because the legacy field counts milliseconds. Region IDs (`VV`) and other fractional precisions cause `UnsupportedOperationException`. The Java 8 pattern remains available.
- Use one inferrer per stream and access it from one thread. Previous sample strings are not retained.

## Build

Use JDK 8 or later and Maven 3.6.3 or later. From the repository root, run:

```sh
mvn clean verify
```

The JAR is written to `target/datetime-pattern-inferrer-1.0.0-SNAPSHOT.jar`. To use it from another local Maven project, run `mvn install` here and add this dependency there:

```xml
<dependency>
    <groupId>io.github.chrislee0</groupId>
    <artifactId>datetime-pattern-inferrer</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```
