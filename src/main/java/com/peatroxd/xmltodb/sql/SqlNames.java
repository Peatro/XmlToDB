package com.peatroxd.xmltodb.sql;

public final class SqlNames {

    public static final String DEFAULT_SCHEMA = "public";

    private SqlNames() {}

    public static String quoteIdentifier(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    public static String tableRef(String tableName) {
        return quoteIdentifier(DEFAULT_SCHEMA) + "." + quoteIdentifier(tableName);
    }
}
