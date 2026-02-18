package com.peatroxd.xmltodb.parser

import com.peatroxd.xmltodb.catalog.CatalogTables
import com.peatroxd.xmltodb.model.ParsedCatalog
import groovy.json.JsonOutput
import groovy.xml.XmlSlurper
import groovy.xml.slurpersupport.GPathResult
import org.springframework.stereotype.Component

import java.io.InputStream
import java.nio.charset.StandardCharsets

@Component
class XmlSlurperCatalogParser implements CatalogParser {

    @Override
    ParsedCatalog parse(InputStream xml) throws IOException {
        String xmlText = xml.withCloseable { it.getText(StandardCharsets.UTF_8.name()) }
        xmlText = stripBomAndLeadingJunk(xmlText)
        xmlText = stripDoctype(xmlText)

        def document = new XmlSlurper(false, false).parseText(xmlText)
        def shopNode = document.shop
        if (!shopNode || shopNode.size() == 0) {
            shopNode = document
        }

        Map<String, List<Map<String, Object>>> tablesMap = new LinkedHashMap<>()

        def currencyNodes = shopNode.currencies.currency
        if (currencyNodes && currencyNodes.size() > 0) {
            tablesMap[CatalogTables.CURRENCIES] = currencyNodes.collect { currencyNode ->
                [
                        (CatalogTables.ID): currencyNode.@id?.toString(),
                        (CatalogTables.RATE): currencyNode.@rate?.toString()
                ]
            }
        }

        def categoryNodes = shopNode.categories.category
        if (categoryNodes && categoryNodes.size() > 0) {
            tablesMap[CatalogTables.CATEGORIES] = categoryNodes.collect { categoryNode ->
                [
                        (CatalogTables.ID): categoryNode.@id?.toString(),
                        (CatalogTables.PARENT_ID): categoryNode.@parentId?.toString(),
                        (CatalogTables.NAME): categoryNode.text()?.toString()?.trim()
                ]
            }
        }

        def offerNodes = shopNode.offers.offer
        if (offerNodes && offerNodes.size() > 0) {
            tablesMap[CatalogTables.OFFERS] = offerNodes.collect { offerNode ->
                parseOffer(offerNode as GPathResult)
            }
        }

        return new ParsedCatalog(tablesMap)
    }

    private static Map<String, Object> parseOffer(GPathResult offer) {
        Map<String, Object> rowData = new LinkedHashMap<>()

        String offerId = offer.@id?.toString()
        rowData[CatalogTables.ID] = offerId
        rowData[CatalogTables.AVAILABLE] = offer.@available?.toString()
        offer.attributes().each { attrName, attrValue ->
            rowData[attrName.toString()] = attrValue?.toString()
        }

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
            rowData[CatalogTables.PARAMS_JSON] = JsonOutput.toJson(paramValues)
        }

        String vendorCode = offer.vendorCode?.text()?.toString()?.trim()
        if (!vendorCode) vendorCode = offerId
        if (vendorCode) rowData[CatalogTables.VENDOR_CODE] = vendorCode

        return rowData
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
