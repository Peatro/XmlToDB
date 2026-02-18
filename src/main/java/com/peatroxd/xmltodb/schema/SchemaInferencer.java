package com.peatroxd.xmltodb.schema;

import com.peatroxd.xmltodb.model.Schema;

import java.util.List;
import java.util.Map;

/**
 * Infers a SQL schema from parsed rows.
 */
public interface SchemaInferencer {

    Schema infer(String tableName, List<Map<String, Object>> rows);
}
