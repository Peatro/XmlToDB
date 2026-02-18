package com.peatroxd.xmltodb.schema;

import com.peatroxd.xmltodb.model.Schema;

import java.util.List;
import java.util.Map;

public interface SchemaInferencer {
    Schema infer(String tableName, List<Map<String, Object>> rows);
}
