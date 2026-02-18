package com.peatroxd.xmltodb.service.impl;

import com.peatroxd.xmltodb.model.ParsedCatalog;
import com.peatroxd.xmltodb.model.Schema;
import com.peatroxd.xmltodb.parser.CatalogParser;
import com.peatroxd.xmltodb.repository.CatalogRepository;
import com.peatroxd.xmltodb.schema.SchemaInferencer;
import com.peatroxd.xmltodb.service.XmlCatalogService;
import com.peatroxd.xmltodb.source.CatalogSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class XmlCatalogServiceImpl implements XmlCatalogService {

    private final CatalogSource source;
    private final CatalogParser parser;
    private final SchemaInferencer schemaInferencer;
    private final CatalogRepository repository;

    public XmlCatalogServiceImpl(
            CatalogSource source,
            CatalogParser parser,
            SchemaInferencer schemaInferencer,
            CatalogRepository repository
    ) {
        this.source = source;
        this.parser = parser;
        this.schemaInferencer = schemaInferencer;
        this.repository = repository;
    }

    @Override
    public List<String> getTableNames() {
        ParsedCatalog catalog = loadOnce();
        return catalog.tableNames();
    }

    @Override
    public String getTableDDL(String tableName) {
        ParsedCatalog catalog = loadOnce();
        List<Map<String, Object>> rows = catalog.tables().get(tableName);
        if (rows == null) throw new IllegalArgumentException("Unknown table: " + tableName);
        Schema schema = schemaInferencer.infer(tableName, rows);
        return repository.createTableDdl(schema);
    }

    @Override
    public List<String> getColumnNames(String tableName) {
        ParsedCatalog catalog = loadOnce();
        List<Map<String, Object>> rows = catalog.tables().get(tableName);
        if (rows == null) throw new IllegalArgumentException("Unknown table: " + tableName);
        Schema schema = schemaInferencer.infer(tableName, rows);
        List<String> cols = new ArrayList<>();
        for (Schema.Column c : schema.columns()) cols.add(c.name());
        return cols;
    }

    @Override
    public boolean isColumnId(String tableName, String columnName) {
        ParsedCatalog catalog = loadOnce();
        List<Map<String, Object>> rows = catalog.tables().get(tableName);
        if (rows == null) throw new IllegalArgumentException("Unknown table: " + tableName);
        if (rows.isEmpty()) return false;

        Set<String> seen = new HashSet<>();
        boolean hasAny = false;
        for (Map<String, Object> row : rows) {
            if (!row.containsKey(columnName)) return false;
            String value = normalizeValue(row.get(columnName));
            if (value == null) return false;
            hasAny = true;
            if (!seen.add(value)) return false;
        }
        return hasAny;
    }

    @Override
    public String getDDLChange(String tableName) {
        ParsedCatalog catalog = loadOnce();
        List<Map<String, Object>> rows = catalog.tables().get(tableName);
        if (rows == null) throw new IllegalArgumentException("Unknown table: " + tableName);
        Schema schema = schemaInferencer.infer(tableName, rows);

        if (!repository.tableExists(tableName)) {
            return repository.createTableDdl(schema);
        }

        List<String> existing = repository.getTableColumns(tableName);
        Set<String> actual = new LinkedHashSet<>(existing);
        Set<String> expected = new LinkedHashSet<>();
        for (Schema.Column c : schema.columns()) expected.add(c.name());

        Set<String> extra = new LinkedHashSet<>(actual);
        extra.removeAll(expected);
        if (!extra.isEmpty()) {
            throw new IllegalStateException("Schema mismatch for '" + tableName + "'. Extra columns: " + extra);
        }

        Set<String> missing = new LinkedHashSet<>(expected);
        missing.removeAll(actual);
        if (missing.isEmpty()) return "";

        StringBuilder ddl = new StringBuilder();
        for (Schema.Column c : schema.columns()) {
            if (!missing.contains(c.name())) continue;
            ddl.append("ALTER TABLE ")
                    .append(q(tableName))
                    .append(" ADD COLUMN ")
                    .append(q(c.name()))
                    .append(" ")
                    .append(c.sqlType().ddl())
                    .append(";")
                    .append(System.lineSeparator());
        }
        return ddl.toString().trim();
    }

    private static String normalizeValue(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static String q(String ident) {
        return "\"" + ident.replace("\"", "\"\"") + "\"";
    }

    @Override
    @Transactional
    public void update() {
        ParsedCatalog catalog = loadOnce();
        for (String t : catalog.tableNames()) update(t, catalog);
    }

    @Override
    @Transactional
    public void update(String tableName) {
        ParsedCatalog catalog = loadOnce();
        update(tableName, catalog);
    }

    private void update(String tableName, ParsedCatalog catalog) {
        List<Map<String, Object>> rows = catalog.tables().get(tableName);
        if (rows == null) throw new IllegalArgumentException("Unknown table: " + tableName);
        Schema schema = schemaInferencer.infer(tableName, rows);

        repository.ensureTableExists(schema);
        repository.ensureSchemaMatches(schema);
        repository.upsertBatch(schema, rows);
    }

    private ParsedCatalog loadOnce() {
        try {
            try (var is = source.openStream()) {
                return parser.parse(is);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to load/parse catalog XML", e);
        }
    }
}
