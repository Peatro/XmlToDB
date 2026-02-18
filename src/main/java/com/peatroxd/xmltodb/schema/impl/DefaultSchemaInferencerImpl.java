package com.peatroxd.xmltodb.schema.impl;

import com.peatroxd.xmltodb.Enum.SqlType;
import com.peatroxd.xmltodb.catalog.CatalogTables;
import com.peatroxd.xmltodb.model.Schema;
import com.peatroxd.xmltodb.schema.SchemaInferencer;
import com.peatroxd.xmltodb.util.InferenceUtils;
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
        Set<String> cols = new LinkedHashSet<>();
        for (Map<String, Object> r : rows) cols.addAll(r.keySet());

        if (CatalogTables.OFFERS.equals(tableName)) {
            cols.add(CatalogTables.VENDOR_CODE);
        }

        String pk = null;
        if (CatalogTables.OFFERS.equals(tableName)) {
            pk = CatalogTables.VENDOR_CODE;
        } else if (cols.contains(CatalogTables.ID)) {
            pk = CatalogTables.ID;
        }

        List<Schema.Column> columns = new ArrayList<>();
        for (String c : cols) {
            SqlType t = InferenceUtils.inferSqlType(c, rows, CatalogTables.PARAMS_JSON);
            boolean nullable = !c.equals(pk);
            columns.add(new Schema.Column(c, t, nullable));
        }

        return new Schema(tableName, columns, pk);
    }
}
