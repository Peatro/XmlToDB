package com.peatroxd.xmltodb.parser;

import com.peatroxd.xmltodb.model.ParsedCatalog;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class XmlSlurperCatalogParserTest {

    @Test
    void parse_buildsDynamicTablesAndNormalizesOffers() throws Exception {
        String xml = """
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

        XmlSlurperCatalogParser parser = new XmlSlurperCatalogParser();
        ParsedCatalog catalog = parser.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

        assertTrue(catalog.tableNames().containsAll(List.of("currencies", "categories", "offers")));

        Map<String, Object> offer = catalog.tables().get("offers").get(0);
        assertEquals("o1", offer.get("id"));
        assertEquals("o1", offer.get("vendorCode"));
        assertNotNull(offer.get("params_json"));

        Map<String, Object> category = catalog.tables().get("categories").get(0);
        assertEquals("1", category.get("id"));
        assertEquals("Category", category.get("name"));
    }
}
