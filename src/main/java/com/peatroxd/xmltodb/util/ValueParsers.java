package com.peatroxd.xmltodb.util;

import java.util.Locale;

public final class ValueParsers {

    private ValueParsers() {}

    public static Boolean parseBooleanNullable(String s) {
        if (s == null) return null;
        String x = s.trim().toLowerCase(Locale.ROOT);
        if (x.isEmpty()) return null;


        if (x.equals("1")) return Boolean.TRUE;
        if (x.equals("0")) return Boolean.FALSE;


        if (x.equals("true") || x.equals("t") || x.equals("yes") || x.equals("y")) return Boolean.TRUE;
        if (x.equals("false") || x.equals("f") || x.equals("no") || x.equals("n")) return Boolean.FALSE;

        return null;
    }
}
