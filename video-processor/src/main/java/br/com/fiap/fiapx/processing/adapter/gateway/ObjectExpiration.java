package br.com.fiap.fiapx.processing.adapter.gateway;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// O S3 real responde o PUT e o HEAD com
// Expiration: expiry-date="Mon, 14 Dec 2026 00:00:00 GMT", rule-id="expire-videos"
// e esta data e a unica correta: `Days: 7` nao e 168 h, a AWS arredonda para a meia-noite UTC
// seguinte, entao recalcular criado + Days erra em ate 24 h. O S3Mock nao anota nada, logo null
// aqui e o resultado normal no ambiente local.
final class ObjectExpiration {

    private static final Pattern EXPIRY_DATE = Pattern.compile("expiry-date=\"([^\"]+)\"");

    private ObjectExpiration() {}

    static Instant parse(String header) {
        if (header == null) {
            return null;
        }
        Matcher matcher = EXPIRY_DATE.matcher(header);
        if (!matcher.find()) {
            return null;
        }
        try {
            return ZonedDateTime.parse(matcher.group(1), DateTimeFormatter.RFC_1123_DATE_TIME)
                    .toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
