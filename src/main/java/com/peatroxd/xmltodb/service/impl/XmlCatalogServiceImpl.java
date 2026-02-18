package com.peatroxd.xmltodb.service.impl;

import com.peatroxd.xmltodb.model.ParsedCatalog;
import com.peatroxd.xmltodb.model.Schema;
import com.peatroxd.xmltodb.parser.CatalogParser;
import com.peatroxd.xmltodb.repository.CatalogRepository;
import com.peatroxd.xmltodb.schema.SchemaInferencer;
import com.peatroxd.xmltodb.service.XmlCatalogService;
import com.peatroxd.xmltodb.source.CatalogSource;
import com.peatroxd.xmltodb.sql.SqlNames;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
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
        ParsedCatalog catalog = loadCatalog();
        return catalog.tableNames();
    }

    @Override
    public String getTableDDL(String tableName) {
        ParsedCatalog catalog = loadCatalog();
        Schema schema = schemaOf(tableName, catalog);
        return repository.createTableDdl(schema);
    }

    @Override
    public List<String> getColumnNames(String tableName) {
        ParsedCatalog catalog = loadCatalog();
        Schema schema = schemaOf(tableName, catalog);
        List<String> columnNames = new ArrayList<>();
        for (Schema.Column column : schema.columns()) columnNames.add(column.name());
        return columnNames;
    }

    @Override
    public boolean isColumnId(String tableName, String columnName) {
        ParsedCatalog catalog = loadCatalog();
        List<Map<String, Object>> rows = rowsOf(tableName, catalog);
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
        ParsedCatalog catalog = loadCatalog();
        Schema schema = schemaOf(tableName, catalog);

        if (!repository.tableExists(tableName)) {
            return repository.createTableDdl(schema);
        }

        List<String> existingColumns = repository.getTableColumns(tableName);
        Set<String> missingColumns = getStringSet(tableName, existingColumns, schema);
        if (missingColumns.isEmpty()) return "";

        StringBuilder ddlChange = new StringBuilder();
        for (Schema.Column column : schema.columns()) {
            if (!missingColumns.contains(column.name())) continue;
            ddlChange.append("ALTER TABLE ")
                    .append(SqlNames.tableRef(tableName))
                    .append(" ADD COLUMN ")
                    .append(SqlNames.quoteIdentifier(column.name()))
                    .append(" ")
                    .append(column.sqlType()
                            .ddl())
                    .append(";")
                    .append(System.lineSeparator());
        }
        return ddlChange.toString()
                .trim();
    }

    private static @NonNull Set<String> getStringSet(String tableName, List<String> existingColumns, Schema schema) {
        Set<String> actualColumns = new LinkedHashSet<>(existingColumns);
        Set<String> expectedColumns = new LinkedHashSet<>();
        for (Schema.Column column : schema.columns()) expectedColumns.add(column.name());

        Set<String> extraColumns = new LinkedHashSet<>(actualColumns);
        extraColumns.removeAll(expectedColumns);
        if (!extraColumns.isEmpty()) {
            throw new IllegalStateException("Schema mismatch for '" + tableName + "'. Extra columns: " + extraColumns);
        }

        Set<String> missingColumns = new LinkedHashSet<>(expectedColumns);
        missingColumns.removeAll(actualColumns);
        return missingColumns;
    }

    private static String normalizeValue(Object value) {
        if (value == null) return null;
        String valueText = value.toString()
                .trim();
        return valueText.isEmpty() ? null : valueText;
    }

    @Override
    @Transactional
    public void update() {
        ParsedCatalog catalog = loadCatalog();
        for (String tableName : catalog.tableNames()) update(tableName, catalog);
    }

    @Override
    @Transactional
    public void update(String tableName) {
        ParsedCatalog catalog = loadCatalog();
        update(tableName, catalog);
    }

    private void update(String tableName, ParsedCatalog catalog) {
        List<Map<String, Object>> rows = rowsOf(tableName, catalog);
        Schema schema = schemaInferencer.infer(tableName, rows);

        repository.ensureTableExists(schema);
        repository.ensureSchemaMatches(schema);
        repository.upsertBatch(schema, rows);
    }

    private ParsedCatalog loadCatalog() {
        try {
            try (InputStream inputStream = source.openStream()) {
                return parser.parse(inputStream);
            }
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to load/parse catalog XML", ioException);
        }
    }

    private Schema schemaOf(String tableName, ParsedCatalog catalog) {
        List<Map<String, Object>> rows = rowsOf(tableName, catalog);
        return schemaInferencer.infer(tableName, rows);
    }

    private List<Map<String, Object>> rowsOf(String tableName, ParsedCatalog catalog) {
        List<Map<String, Object>> rows = catalog.tables()
                .get(tableName);
        if (rows == null) throw new IllegalArgumentException("Unknown table: " + tableName);
        return rows;
    }
}
