package com.peatroxd.xmltodb.parser

import com.peatroxd.xmltodb.model.ParsedCatalog
import groovy.json.JsonOutput
import groovy.xml.XmlSlurper
import org.springframework.stereotype.Component

import java.nio.charset.StandardCharsets

/**
 * Groovy XmlSlurper based implementation.
 *
 * Note: this parser is intentionally IO-agnostic; it only consumes an InputStream.
 */
@Component
class XmlSlurperCatalogParser implements CatalogParser {

    @Override
    ParsedCatalog parse(InputStream xml) throws IOException {
        String xmlText
        xml.withCloseable { is ->
            byte[] bytes = is.bytes
            xmlText = new String(bytes, StandardCharsets.UTF_8)
        }

        xmlText = stripBomAndLeadingJunk(xmlText)
        xmlText = stripDoctype(xmlText)

        def doc = new XmlSlurper(false, false).parseText(xmlText)
        def shop = doc.shop

        def currencies = shop.currencies.currency.collect { cur ->
            [
                    id  : cur.@id?.toString(),
                    rate: cur.@rate?.toString()
            ]
        }

        def categories = shop.categories.category.collect { cat ->
            [
                    id      : cat.@id?.toString(),
                    parentId: cat.@parentId?.toString(),
                    name    : cat.text()?.trim()
            ]
        }

        def offers = shop.offers.offer.collect { offer ->
            Map row = new LinkedHashMap()

            String offerId = offer.@id?.toString()
            row.id = offerId
            row.available = offer.@available?.toString()

            String vc = offer.vendorCode?.text()?.toString()?.trim()
            if (!vc) vc = offerId
            row.vendorCode = vc

            offer.children().each { ch ->
                String tag = ch.name()
                if (!tag || tag == 'param') return
                def values = offer[tag]*.text()*.toString()
                if (!values || values.isEmpty()) return
                row[tag] = (values.size() == 1) ? values[0] : values.join('|')
            }

            Map params = new LinkedHashMap()
            offer.param.each { p ->
                def key = p.@name?.toString()
                if (key) params[key] = p.text()?.toString()
            }
            row.params_json = params.isEmpty() ? null : JsonOutput.toJson(params)

            row
        }

        return new ParsedCatalog(
                (List<Map<String, Object>>) currencies,
                (List<Map<String, Object>>) categories,
                (List<Map<String, Object>>) offers
        )
    }

    private static String stripBomAndLeadingJunk(String s) {
        if (s == null) return null

        if (!s.isEmpty() && s.charAt(0) == '\uFEFF') s = s.substring(1)

        int idx = s.indexOf('<')
        return (idx > 0) ? s.substring(idx) : s
    }

    /**
     * Cheap defense-in-depth against DTDs/XXE.
     * Prefer a hardened XML parser if this tool ever processes untrusted XML.
     */
    private static String stripDoctype(String s) {
        if (s == null) return null
        return s.replaceFirst("(?is)<!DOCTYPE[^>]*?(\\[[\\s\\S]*?\\])?\\s*>", "")
    }
}
