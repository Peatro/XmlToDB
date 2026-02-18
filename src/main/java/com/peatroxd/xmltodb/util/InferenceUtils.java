package com.peatroxd.xmltodb.util;

import com.peatroxd.xmltodb.Enum.SqlType;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Extracted type inference logic so it can be unit-tested independently from DB and networking.
 */
public final class InferenceUtils {

    private InferenceUtils() {}

    public static SqlType inferSqlType(String column, List<Map<String, Object>> rows, String paramsJsonColumnName) {
        if (column == null) return SqlType.TEXT;
        if (column.equals(paramsJsonColumnName)) return SqlType.JSONB;

        boolean seenDecimal = false;
        boolean seenInt = false;
        boolean seenBool = false;

        for (Map<String, Object> r : rows) {
            if (r == null) continue;
            Object v = r.get(column);
            if (v == null) continue;
            String s = v.toString().trim();
            if (s.isBlank()) continue;

            if (looksBool(s)) seenBool = true;
            else if (looksInt(s)) seenInt = true;
            else if (looksDecimal(s)) seenDecimal = true;
            else return SqlType.TEXT;
        }

        if (seenBool && !(seenInt || seenDecimal)) return SqlType.BOOLEAN;
        if (seenDecimal) return SqlType.NUMERIC;
        if (seenInt) return SqlType.INTEGER;
        return SqlType.TEXT;
    }

    public static boolean looksBool(String s) {
        if (s == null) return false;
        String x = s.trim().toLowerCase(Locale.ROOT);
        return x.equals("true") || x.equals("false") || x.equals("1") || x.equals("0")
                || x.equals("yes") || x.equals("no") || x.equals("y") || x.equals("n")
                || x.equals("t") || x.equals("f");
    }

    public static boolean looksInt(String s) {
        if (s == null) return false;
        String x = s.trim().replace(',', '.');
        if (x.isBlank()) return false;
        // no decimals allowed
        if (x.contains(".")) return false;
        try {
            // allow leading +/-
            Integer.parseInt(x);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean looksDecimal(String s) {
        if (s == null) return false;
        String x = s.trim().replace(',', '.');
        if (x.isBlank()) return false;
        // must have decimal point or be too large for int; easiest: parse BigDecimal
        try {
            new BigDecimal(x);
            return x.contains("."); // treat as decimal only if contains point/comma originally
        } catch (Exception e) {
            return false;
        }
    }
}
