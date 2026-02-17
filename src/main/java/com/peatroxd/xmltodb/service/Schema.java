package com.peatroxd.xmltodb.service;

import java.util.List;

public record Schema(String tableName, List<Column> columns, String primaryKey) {
    public record Column(String name, SqlType sqlType, boolean nullable) {}
}
