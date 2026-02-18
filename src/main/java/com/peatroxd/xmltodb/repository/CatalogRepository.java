package com.peatroxd.xmltodb.repository;

import com.peatroxd.xmltodb.model.Schema;

import java.util.List;
import java.util.Map;

public interface CatalogRepository {

    String createTableDdl(Schema schema);

    void ensureTableExists(Schema schema);

    void ensureSchemaMatches(Schema schema);

    boolean tableExists(String tableName);

    List<String> getTableColumns(String tableName);

    void upsertBatch(Schema schema, List<Map<String, Object>> rows);
}
