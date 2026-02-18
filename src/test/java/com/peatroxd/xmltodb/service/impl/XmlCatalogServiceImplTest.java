package com.peatroxd.xmltodb.service.impl;

import com.peatroxd.xmltodb.Enum.SqlType;
import com.peatroxd.xmltodb.model.ParsedCatalog;
import com.peatroxd.xmltodb.model.Schema;
import com.peatroxd.xmltodb.parser.CatalogParser;
import com.peatroxd.xmltodb.repository.CatalogRepository;
import com.peatroxd.xmltodb.schema.SchemaInferencer;
import com.peatroxd.xmltodb.source.CatalogSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class XmlCatalogServiceImplTest {

    private static final String TABLE_CURRENCIES = "currencies";
    private static final String TABLE_OFFERS = "offers";
    private static final String COL_ID = "id";
    private static final String COL_NAME = "name";
    private static final String COL_CODE = "code";
    private static final String VALUE_ONE = "1";
    private static final String VALUE_RUR = "RUR";
    private static final String VALUE_O1 = "o1";
    private static final String VALUE_A = "A";
    private static final String VALUE_B = "B";
    private static final String DDL = "DDL";
    private static final String EXTRA_COLUMN = "extra";
    private static final String EXTRA_COLUMNS_MSG = "Extra columns";
    private static final String ALTER_ADD_NAME =
            "ALTER TABLE \"public\".\"offers\" ADD COLUMN \"name\" TEXT;";

    @Mock
    private CatalogSource source;
    @Mock
    private CatalogParser parser;
    @Mock
    private SchemaInferencer schemaInferencer;
    @Mock
    private CatalogRepository repository;

    private XmlCatalogServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new XmlCatalogServiceImpl(source, parser, schemaInferencer, repository);
    }

    @Test
    void getTableNames_returnsNamesFromParsedCatalog() throws Exception {
        Map<String, List<Map<String, Object>>> tables = new LinkedHashMap<>();
        tables.put(TABLE_CURRENCIES, List.of(row(COL_ID, VALUE_RUR)));
        tables.put(TABLE_OFFERS, List.of(row(COL_ID, VALUE_O1)));
        stubCatalog(new ParsedCatalog(tables));

        List<String> names = service.getTableNames();

        assertEquals(List.of(TABLE_CURRENCIES, TABLE_OFFERS), names);
    }

    @Test
    void getColumnNames_returnsSchemaColumns() throws Exception {
        stubCatalog(new ParsedCatalog(Map.of(TABLE_OFFERS, List.of(row(COL_ID, VALUE_ONE)))));
        Schema schema = new Schema(
                TABLE_OFFERS,
                List.of(
                        new Schema.Column(COL_ID, SqlType.TEXT, false),
                        new Schema.Column(COL_NAME, SqlType.TEXT, true)
                ),
                COL_ID
        );
        when(schemaInferencer.infer(eq(TABLE_OFFERS), anyList())).thenReturn(schema);

        List<String> cols = service.getColumnNames(TABLE_OFFERS);

        assertEquals(List.of(COL_ID, COL_NAME), cols);
    }

    @Test
    void isColumnId_returnsTrueWhenUnique() throws Exception {
        stubCatalog(new ParsedCatalog(Map.of(TABLE_OFFERS,
                List.of(row(COL_CODE, VALUE_A), row(COL_CODE, VALUE_B)))));

        assertTrue(service.isColumnId(TABLE_OFFERS, COL_CODE));
    }

    @Test
    void isColumnId_returnsFalseWhenDuplicate() throws Exception {
        stubCatalog(new ParsedCatalog(Map.of(TABLE_OFFERS,
                List.of(row(COL_CODE, VALUE_A), row(COL_CODE, VALUE_A)))));

        assertFalse(service.isColumnId(TABLE_OFFERS, COL_CODE));
    }

    @Test
    void isColumnId_returnsFalseWhenNull() throws Exception {
        stubCatalog(new ParsedCatalog(Map.of(TABLE_OFFERS,
                List.of(row(COL_CODE, VALUE_A), row(COL_CODE, null)))));

        assertFalse(service.isColumnId(TABLE_OFFERS, COL_CODE));
    }

    @Test
    void getDDLChange_returnsCreateDdlWhenTableMissing() throws Exception {
        stubCatalog(new ParsedCatalog(Map.of(TABLE_OFFERS, List.of(row(COL_ID, VALUE_ONE)))));
        Schema schema = new Schema(TABLE_OFFERS,
                List.of(new Schema.Column(COL_ID, SqlType.TEXT, false)),
                COL_ID);
        when(schemaInferencer.infer(eq(TABLE_OFFERS), anyList())).thenReturn(schema);
        when(repository.tableExists(TABLE_OFFERS)).thenReturn(false);
        when(repository.createTableDdl(schema)).thenReturn(DDL);

        assertEquals(DDL, service.getDDLChange(TABLE_OFFERS));
    }

    @Test
    void getDDLChange_returnsAlterForMissingColumns() throws Exception {
        stubCatalog(new ParsedCatalog(Map.of(TABLE_OFFERS, List.of(row(COL_ID, VALUE_ONE)))));
        Schema schema = new Schema(
                TABLE_OFFERS,
                List.of(
                        new Schema.Column(COL_ID, SqlType.TEXT, false),
                        new Schema.Column(COL_NAME, SqlType.TEXT, true)
                ),
                COL_ID
        );
        when(schemaInferencer.infer(eq(TABLE_OFFERS), anyList())).thenReturn(schema);
        when(repository.tableExists(TABLE_OFFERS)).thenReturn(true);
        when(repository.getTableColumns(TABLE_OFFERS)).thenReturn(List.of(COL_ID));

        String ddl = service.getDDLChange(TABLE_OFFERS);

        assertEquals(ALTER_ADD_NAME, ddl);
    }

    @Test
    void getDDLChange_throwsWhenExtraColumnsExist() throws Exception {
        stubCatalog(new ParsedCatalog(Map.of(TABLE_OFFERS, List.of(row(COL_ID, VALUE_ONE)))));
        Schema schema = new Schema(
                TABLE_OFFERS,
                List.of(new Schema.Column(COL_ID, SqlType.TEXT, false)),
                COL_ID
        );
        when(schemaInferencer.infer(eq(TABLE_OFFERS), anyList())).thenReturn(schema);
        when(repository.tableExists(TABLE_OFFERS)).thenReturn(true);
        when(repository.getTableColumns(TABLE_OFFERS)).thenReturn(List.of(COL_ID, EXTRA_COLUMN));

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> service.getDDLChange(TABLE_OFFERS)
        );
        assertTrue(ex.getMessage().contains(EXTRA_COLUMNS_MSG));
    }

    private void stubCatalog(ParsedCatalog catalog) throws Exception {
        when(source.openStream()).thenAnswer(inv -> new ByteArrayInputStream(new byte[0]));
        when(parser.parse(any(InputStream.class))).thenReturn(catalog);
    }

    private Map<String, Object> row(String key, Object value) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put(key, value);
        return row;
    }
}
