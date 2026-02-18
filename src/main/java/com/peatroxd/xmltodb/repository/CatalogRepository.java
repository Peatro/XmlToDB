package com.peatroxd.xmltodb.repository;

import com.peatroxd.xmltodb.model.Schema;

import java.util.List;
import java.util.Map;

/**
 * Database layer for DDL + upsert operations.
 */
public interface CatalogRepository {

    String createTableDdl(Schema schema);

    void ensureTableExists(Schema schema);

    void ensureSchemaMatches(Schema schema);

    void upsertBatch(Schema schema, List<Map<String, Object>> rows);
}
