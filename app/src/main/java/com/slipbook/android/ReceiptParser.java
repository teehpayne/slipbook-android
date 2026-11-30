package com.slipbook.android;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ReceiptParser {
    private static final String WHOLE_DOLLARS = "(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)";
    private static final String PRINTED_AMOUNT = WHOLE_DOLLARS + "\\.[0-9]{2}";
    private static final Pattern MONEY = Pattern.compile("(?<![0-9.,-])(" + PRINTED_AMOUNT + ")(?![0-9.,])");
    private static final Pattern AMOUNT_ONLY = Pattern.compile("^\\s*\\$?\\s*" + PRINTED_AMOUNT + "\\s*$");
    private static final Pattern TOTAL_LABEL = Pattern.compile(
            "^(?:(GRAND TOTAL|AMOUNT DUE|BALANCE DUE|TOTAL DUE|TOTAL PAID|TOTAL SALE)|TOTAL)"
                    + "(?=\\s|[:$]|$)[:\\s]*");
    private static final Pattern TOTAL_QUALIFIER = Pattern.compile(
            "^(?:TAX|SAVINGS?|DISCOUNTS?|ITEMS?|CHANGE|TIP|BEFORE|REFUNDS?)\\b");
    private static final Pattern NON_MERCHANT = Pattern.compile(
            "^(?:RECEIPT|TAX INVOICE|INVOICE|DATE|TIME|TEL|PHONE|WELCOME|THANK YOU|WWW|HTTPS"
                    + "|SUBTOTAL|TOTAL|AMOUNT DUE|BALANCE DUE|GRAND TOTAL)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ENTERED_AMOUNT = Pattern.compile(WHOLE_DOLLARS + "(?:\\.[0-9]{1,2})?");
    private static final long MAX_CENTS = 99_999_999;

    record Suggestion(String merchant, Long cents) {}

    private ReceiptParser() {}

    static Suggestion suggest(String text) {
        String[] lines = text.trim().split("\\R");
        String merchant = "";
        Long total = null;
        int bestPriority = 0;
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index].trim();
            if (merchant.isEmpty() && index < 6 && line.length() <= 80
                    && !line.isEmpty() && Character.isLetter(line.codePointAt(0))
                    && !NON_MERCHANT.matcher(line).find() && !MONEY.matcher(line).find()) {
                merchant = line;
            }
            Matcher label = TOTAL_LABEL.matcher(line.toUpperCase(Locale.ROOT));
            if (!label.find()) {
                continue;
            }
            String afterLabel = line.substring(label.end());
            if (TOTAL_QUALIFIER.matcher(afterLabel.toUpperCase(Locale.ROOT)).find()) {
                continue;
            }

            // Prefer "Amount due" or "Grand total" over a line that just says "Total".
            int priority = label.group(1) == null ? 1 : 2;
            if (priority < bestPriority) {
                continue;
            }
            Long candidate = firstAmount(afterLabel);
            if (candidate == null && afterLabel.trim().isEmpty() && index + 1 < lines.length) {
                // OCR can put the label and its amount on separate lines.
                String next = lines[index + 1];
                if (AMOUNT_ONLY.matcher(next).matches()) {
                    candidate = firstAmount(next);
                }
            }
            if (candidate != null) {
                bestPriority = priority;
                total = candidate;
            }
        }
        return new Suggestion(merchant, total);
    }

    private static Long firstAmount(String text) {
        if (text.trim().startsWith("-") || text.matches(".*[($]\\s*-.*")) return null;
        Matcher amount = MONEY.matcher(text);
        return amount.find() ? parseCents(amount.group(1)) : null;
    }

    static Long parseCents(String amount) {
        String value = amount.trim();
        if (value.length() > 12 || !ENTERED_AMOUNT.matcher(value).matches()) {
            return null;
        }
        try {
            long cents = new BigDecimal(value.replace(",", "")).movePointRight(2).longValueExact();
            return cents > 0 && cents <= MAX_CENTS ? cents : null;
        } catch (ArithmeticException exception) {
            return null;
        }
    }

    static String decimal(long cents) {
        return BigDecimal.valueOf(cents, 2).toPlainString();
    }
}
