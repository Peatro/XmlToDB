package com.peatroxd.xmltodb.Enum;

public enum SqlType {
    TEXT("TEXT"),
    INTEGER("INTEGER"),
    NUMERIC("NUMERIC"),
    BOOLEAN("BOOLEAN"),
    JSONB("JSONB");

    private final String ddl;

    SqlType(String ddl) {
        this.ddl = ddl;
    }

    public String ddl() {
        return ddl;
    }
}
