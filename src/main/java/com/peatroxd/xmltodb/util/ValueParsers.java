package com.peatroxd.xmltodb.util;

import java.util.Locale;

/**
 * Small, testable parsing helpers for values coming from XML.
 * Returns null when value is blank or not recognized (to avoid silent data corruption).
 */
public final class ValueParsers {

    private ValueParsers() {}

    public static Boolean parseBooleanNullable(String s) {
        if (s == null) return null;
        String x = s.trim().toLowerCase(Locale.ROOT);
        if (x.isEmpty()) return null;

        // numeric forms
        if (x.equals("1")) return Boolean.TRUE;
        if (x.equals("0")) return Boolean.FALSE;

        // common textual forms
        if (x.equals("true") || x.equals("t") || x.equals("yes") || x.equals("y")) return Boolean.TRUE;
        if (x.equals("false") || x.equals("f") || x.equals("no") || x.equals("n")) return Boolean.FALSE;

        return null;
    }
}
