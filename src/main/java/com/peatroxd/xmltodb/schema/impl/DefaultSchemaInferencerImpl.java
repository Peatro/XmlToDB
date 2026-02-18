package com.peatroxd.xmltodb.schema.impl;

import com.peatroxd.xmltodb.Enum.SqlType;
import com.peatroxd.xmltodb.catalog.CatalogTables;
import com.peatroxd.xmltodb.model.Schema;
import com.peatroxd.xmltodb.schema.SchemaInferencer;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class DefaultSchemaInferencerImpl implements SchemaInferencer {

    @Override
    public Schema infer(String tableName, List<Map<String, Object>> rows) {
        Set<String> columnNames = new LinkedHashSet<>();
        for (Map<String, Object> row : rows) columnNames.addAll(row.keySet());

        if (CatalogTables.OFFERS.equals(tableName)) {
            columnNames.add(CatalogTables.VENDOR_CODE);
        }

        String primaryKey = null;
        if (CatalogTables.OFFERS.equals(tableName)) {
            primaryKey = CatalogTables.VENDOR_CODE;
        } else if (columnNames.contains(CatalogTables.ID)) {
            primaryKey = CatalogTables.ID;
        }

        List<Schema.Column> columns = new ArrayList<>();
        for (String columnName : columnNames) {
            SqlType sqlType = CatalogTables.PARAMS_JSON.equals(columnName) ? SqlType.JSONB : SqlType.TEXT;
            boolean isNullable = !columnName.equals(primaryKey);
            columns.add(new Schema.Column(columnName, sqlType, isNullable));
        }

        return new Schema(tableName, columns, primaryKey);
    }
}
