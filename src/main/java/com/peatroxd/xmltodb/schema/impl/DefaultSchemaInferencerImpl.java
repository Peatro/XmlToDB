package com.peatroxd.xmltodb.schema.impl;

import com.peatroxd.xmltodb.Enum.SqlType;
import com.peatroxd.xmltodb.catalog.CatalogTables;
import com.peatroxd.xmltodb.model.Schema;
import com.peatroxd.xmltodb.schema.SchemaInferencer;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class DefaultSchemaInferencerImpl implements SchemaInferencer {

    @Override
    public Schema infer(String tableName, List<Map<String, Object>> rows) {
        Set<String> cols = new LinkedHashSet<>();
        for (Map<String, Object> r : rows) cols.addAll(r.keySet());

        // For offers we guarantee vendorCode exists (per current business rule / assignment).
        if (CatalogTables.OFFERS.equals(tableName)) {
            cols.add(CatalogTables.VENDOR_CODE);
        }

        List<Schema.Column> columns = new ArrayList<>();
        for (String c : cols) {
            SqlType t = inferType(c, rows);
            boolean nullable = !CatalogTables.OFFERS.equals(tableName) || !CatalogTables.VENDOR_CODE.equals(c);
            columns.add(new Schema.Column(c, t, nullable));
        }

        String pk = switch (tableName) {
            case CatalogTables.OFFERS -> CatalogTables.VENDOR_CODE; // per assignment
            case CatalogTables.CURRENCIES, CatalogTables.CATEGORIES -> CatalogTables.ID;
            default -> null;
        };

        return new Schema(tableName, columns, pk);
    }

    private SqlType inferType(String column, List<Map<String, Object>> rows) {
        if (CatalogTables.PARAMS_JSON.equals(column)) return SqlType.JSONB;

        boolean seenDecimal = false;
        boolean seenInt = false;
        boolean seenBool = false;

        for (Map<String, Object> r : rows) {
            Object v = r.get(column);
            if (v == null) continue;
            String s = v.toString()
                    .trim();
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

    private static boolean looksBool(String s) {
        String x = s.trim()
                .toLowerCase(Locale.ROOT);
        return x.equals("true") || x.equals("false") || x.equals("0") || x.equals("1");
    }

    private static boolean looksInt(String s) {
        try {
            Integer.parseInt(s.trim());
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean looksDecimal(String s) {
        String x = s.trim()
                .replace(',', '.');
        try {
            new BigDecimal(x);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }
}
