package com.peatroxd.xmltodb.parser

import com.peatroxd.xmltodb.catalog.CatalogTables
import com.peatroxd.xmltodb.model.ParsedCatalog
import groovy.json.JsonOutput
import groovy.xml.XmlSlurper
import groovy.xml.slurpersupport.GPathResult
import org.springframework.stereotype.Component

import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Collections

@Component
class XmlSlurperCatalogParser implements CatalogParser {

    @Override
    ParsedCatalog parse(InputStream xml) throws IOException {
        String xmlText = readXmlText(xml)
        GPathResult document = parseDocument(xmlText)
        GPathResult shopNode = resolveShopNode(document)

        Map<String, List<Map<String, Object>>> tablesMap = new LinkedHashMap<>()

        addTableIfNotEmpty(tablesMap, CatalogTables.Tables.CURRENCIES, extractCurrencies(shopNode))
        addTableIfNotEmpty(tablesMap, CatalogTables.Tables.CATEGORIES, extractCategories(shopNode))
        addTableIfNotEmpty(tablesMap, CatalogTables.Tables.OFFERS, extractOffers(shopNode))

        return new ParsedCatalog(tablesMap)
    }

    private static String readXmlText(InputStream xml) {
        String xmlText = xml.withCloseable { it.getText(StandardCharsets.UTF_8.name()) }
        xmlText = stripBomAndLeadingJunk(xmlText)
        return stripDoctype(xmlText)
    }

    private static GPathResult parseDocument(String xmlText) {
        return new XmlSlurper(false, false).parseText(xmlText)
    }

    private static GPathResult resolveShopNode(GPathResult document) {
        def shopNode = document.shop
        if (!shopNode || shopNode.size() == 0) {
            shopNode = document
        }
        return shopNode as GPathResult
    }

    private static void addTableIfNotEmpty(
            Map<String, List<Map<String, Object>>> tablesMap,
            String tableName,
            List<Map<String, Object>> rows
    ) {
        if (rows != null && !rows.isEmpty()) {
            tablesMap[tableName] = rows
        }
    }

    private static List<Map<String, Object>> extractCurrencies(GPathResult shopNode) {
        def currencyNodes = shopNode.currencies.currency
        if (!currencyNodes || currencyNodes.size() == 0) {
            return Collections.emptyList()
        }
        return currencyNodes.collect { currencyNode ->
            [
                    (CatalogTables.Columns.ID): currencyNode.@id?.toString(),
                    (CatalogTables.Columns.RATE): currencyNode.@rate?.toString()
            ]
        } as List<Map<String, Object>>
    }

    private static List<Map<String, Object>> extractCategories(GPathResult shopNode) {
        def categoryNodes = shopNode.categories.category
        if (!categoryNodes || categoryNodes.size() == 0) {
            return Collections.emptyList()
        }
        return categoryNodes.collect { categoryNode ->
            [
                    (CatalogTables.Columns.ID): categoryNode.@id?.toString(),
                    (CatalogTables.Columns.PARENT_ID): categoryNode.@parentId?.toString(),
                    (CatalogTables.Columns.NAME): categoryNode.text()?.toString()?.trim()
            ]
        } as List<Map<String, Object>>
    }

    private static List<Map<String, Object>> extractOffers(GPathResult shopNode) {
        def offerNodes = shopNode.offers.offer
        if (!offerNodes || offerNodes.size() == 0) {
            return Collections.emptyList()
        }
        return offerNodes.collect { offerNode ->
            parseOffer(offerNode as GPathResult)
        } as List<Map<String, Object>>
    }

    private static Map<String, Object> parseOffer(GPathResult offer) {
        Map<String, Object> rowData = new LinkedHashMap<>()

        String offerId = offer.@id?.toString()
        rowData[CatalogTables.Columns.ID] = offerId
        rowData[CatalogTables.Columns.AVAILABLE] = offer.@available?.toString()
        addOfferAttributes(offer, rowData)
        addOfferChildren(offer, rowData)

        String vendorCode = offer.vendorCode?.text()?.toString()?.trim()
        if (!vendorCode) vendorCode = offerId
        if (vendorCode) rowData[CatalogTables.Columns.VENDOR_CODE] = vendorCode

        return rowData
    }

    private static void addOfferAttributes(GPathResult offer, Map<String, Object> rowData) {
        offer.attributes().each { attrName, attrValue ->
            rowData[attrName.toString()] = attrValue?.toString()
        }
    }

    private static void addOfferChildren(GPathResult offer, Map<String, Object> rowData) {
        Map<String, List<String>> tagValues = new LinkedHashMap<>()
        Map<String, String> paramValues = new LinkedHashMap<>()

        offer.children().each { childNode ->
            String tagName = childNode.name()
            if (!tagName) return

            if (tagName == 'param') {
                def paramName = childNode.@name?.toString()
                if (paramName) paramValues[paramName] = childNode.text()?.toString()
                return
            }

            String value = childNode.text()?.toString()
            if (value == null) return
            List<String> values = tagValues.get(tagName)
            if (values == null) {
                values = []
                tagValues[tagName] = values
            }
            values << value
        }

        tagValues.each { tagName, values ->
            rowData[tagName] = (values.size() == 1) ? values[0] : values.join('|')
        }

        if (!paramValues.isEmpty()) {
            rowData[CatalogTables.Columns.PARAMS_JSON] = JsonOutput.toJson(paramValues)
        }
    }

    private static String stripBomAndLeadingJunk(String text) {
        if (text == null) return null
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') text = text.substring(1)
        int firstTagIndex = text.indexOf('<')
        return (firstTagIndex > 0) ? text.substring(firstTagIndex) : text
    }

    private static String stripDoctype(String text) {
        if (text == null) return null
        return text.replaceFirst("(?is)<!DOCTYPE[^>]*?(\\[[\\s\\S]*?\\])?\\s*>", "")
    }
}
