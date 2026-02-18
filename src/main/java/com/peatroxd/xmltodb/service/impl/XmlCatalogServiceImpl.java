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
import java.util.List;
import java.util.Map;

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
