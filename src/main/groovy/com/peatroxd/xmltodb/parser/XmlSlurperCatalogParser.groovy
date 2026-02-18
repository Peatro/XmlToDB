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

        def doc = new XmlSlurper(false, false).parseText(xmlText)
        def shop = doc.shop
        if (!shop || shop.size() == 0) {
            shop = doc
        }

        Map<String, List<Map<String, Object>>> tables = new LinkedHashMap<>()

        def currencies = shop.currencies.currency
        if (currencies && currencies.size() > 0) {
            tables[CatalogTables.CURRENCIES] = currencies.collect { cur ->
                [
                        (CatalogTables.ID): cur.@id?.toString(),
                        (CatalogTables.RATE): cur.@rate?.toString()
                ]
            }
        }

        def categories = shop.categories.category
        if (categories && categories.size() > 0) {
            tables[CatalogTables.CATEGORIES] = categories.collect { cat ->
                [
                        (CatalogTables.ID): cat.@id?.toString(),
                        (CatalogTables.PARENT_ID): cat.@parentId?.toString(),
                        (CatalogTables.NAME): cat.text()?.toString()?.trim()
                ]
            }
        }

        def offers = shop.offers.offer
        if (offers && offers.size() > 0) {
            tables[CatalogTables.OFFERS] = offers.collect { offer ->
                parseOffer(offer as GPathResult)
            }
        }

        return new ParsedCatalog(tables)
    }

    private static Map<String, Object> parseOffer(GPathResult offer) {
        Map row = new LinkedHashMap()

        String offerId = offer.@id?.toString()
        row[CatalogTables.ID] = offerId
        row[CatalogTables.AVAILABLE] = offer.@available?.toString()
        offer.attributes().each { k, v ->
            row[k.toString()] = v?.toString()
        }

        Map<String, List<String>> tagValues = new LinkedHashMap<>()
        Map params = new LinkedHashMap()

        offer.children().each { ch ->
            String tag = ch.name()
            if (!tag) return

            if (tag == 'param') {
                def key = ch.@name?.toString()
                if (key) params[key] = ch.text()?.toString()
                return
            }

            String value = ch.text()?.toString()
            if (value == null) return
            def list = tagValues.get(tag)
            if (list == null) {
                list = []
                tagValues[tag] = list
            }
            list << value
        }

        tagValues.each { k, v ->
            row[k] = (v.size() == 1) ? v[0] : v.join('|')
        }

        if (!params.isEmpty()) {
            row[CatalogTables.PARAMS_JSON] = JsonOutput.toJson(params)
        }

        String vc = offer.vendorCode?.text()?.toString()?.trim()
        if (!vc) vc = offerId
        if (vc) row[CatalogTables.VENDOR_CODE] = vc

        return (Map<String, Object>) row
    }

    private static String stripBomAndLeadingJunk(String s) {
        if (s == null) return null
        if (!s.isEmpty() && s.charAt(0) == '\uFEFF') s = s.substring(1)
        int idx = s.indexOf('<')
        return (idx > 0) ? s.substring(idx) : s
    }

    private static String stripDoctype(String s) {
        if (s == null) return null
        return s.replaceFirst("(?is)<!DOCTYPE[^>]*?(\\[[\\s\\S]*?\\])?\\s*>", "")
    }
}
