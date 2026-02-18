package com.peatroxd.xmltodb.parser;

import com.peatroxd.xmltodb.model.ParsedCatalog;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class XmlSlurperCatalogParserTest {

    private static final String XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <yml_catalog>
              <shop>
                <currencies>
                  <currency id="RUR" rate="1"/>
                </currencies>
                <categories>
                  <category id="1">Category</category>
                </categories>
                <offers>
                  <offer id="o1" available="true">
                    <price>10</price>
                    <param name="Color">Red</param>
                  </offer>
                </offers>
              </shop>
            </yml_catalog>
            """;
    private static final String TABLE_CURRENCIES = "currencies";
    private static final String TABLE_CATEGORIES = "categories";
    private static final String TABLE_OFFERS = "offers";
    private static final String COL_ID = "id";
    private static final String COL_NAME = "name";
    private static final String COL_VENDOR_CODE = "vendorCode";
    private static final String COL_PARAMS_JSON = "params_json";
    private static final String VALUE_RUR = "RUR";
    private static final String VALUE_CATEGORY_ID = "1";
    private static final String VALUE_O1 = "o1";
    private static final String VALUE_CATEGORY = "Category";

    @Test
    void parse_buildsDynamicTablesAndNormalizesOffers() throws Exception {
        XmlSlurperCatalogParser parser = new XmlSlurperCatalogParser();
        ParsedCatalog catalog = parser.parse(new ByteArrayInputStream(XML.getBytes(StandardCharsets.UTF_8)));

        assertTrue(catalog.tableNames().containsAll(List.of(TABLE_CURRENCIES, TABLE_CATEGORIES, TABLE_OFFERS)));

        Map<String, Object> offer = catalog.tables().get(TABLE_OFFERS).get(0);
        assertEquals(VALUE_O1, offer.get(COL_ID));
        assertEquals(VALUE_O1, offer.get(COL_VENDOR_CODE));
        assertNotNull(offer.get(COL_PARAMS_JSON));

        Map<String, Object> category = catalog.tables().get(TABLE_CATEGORIES).get(0);
        assertEquals(VALUE_RUR, catalog.tables().get(TABLE_CURRENCIES).get(0).get(COL_ID));
        assertEquals(VALUE_CATEGORY_ID, category.get(COL_ID));
        assertEquals(VALUE_CATEGORY, category.get(COL_NAME));
    }
}
