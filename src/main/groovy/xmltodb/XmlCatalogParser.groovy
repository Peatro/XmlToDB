package com.peatroxd.xmltodb.parser

import com.peatroxd.xmltodb.model.ParsedCatalog
import groovy.json.JsonOutput
import groovy.xml.XmlSlurper

class XmlCatalogParser {

    ParsedCatalog parseFromUrl(String xmlUrl) {
        def conn = new URL(xmlUrl).openConnection()
        conn.setConnectTimeout(15000)
        conn.setReadTimeout(60000)
        conn.setRequestProperty("User-Agent", "SpringJavaXmlImporter/1.0")

        String xmlText
        conn.getInputStream().withCloseable { is ->
            byte[] bytes = is.bytes
            // UTF-8 с возможным BOM
            xmlText = new String(bytes, java.nio.charset.StandardCharsets.UTF_8)
        }

        // 1) убираем BOM и мусор до первого '<' (иногда бывает)
        xmlText = stripBomAndLeadingJunk(xmlText)

        // 2) выкидываем DOCTYPE (иначе XmlSlurper/SAX падает из-за secure defaults)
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

            // vendorCode по ТЗ уникален.
            // Но в реальности он может отсутствовать — тогда используем offer.@id как запасной уникальный ключ.
            String vc = offer.vendorCode?.text()?.toString()?.trim()
            if (!vc) vc = offerId
            row.vendorCode = vc

            // обычные теги (кроме param)
            offer.children().each { ch ->
                String tag = ch.name()
                if (!tag || tag == 'param') return
                def values = offer[tag]*.text()*.toString()
                if (!values || values.isEmpty()) return
                row[tag] = (values.size() == 1) ? values[0] : values.join('|')
            }

            // params -> params_json
            Map params = new LinkedHashMap()
            offer.param.each { p ->
                def key = p.@name?.toString()
                if (key) params[key] = p.text()?.toString()
            }
            row.params_json = params.isEmpty() ? null : JsonOutput.toJson(params)

            row
        }

        // ParsedCatalog у тебя, судя по ошибкам, ждёт Map<String, List<Map<String,Object>>>
        return new ParsedCatalog(
                (List<Map<String, Object>>) currencies,
                (List<Map<String, Object>>) categories,
                (List<Map<String, Object>>) offers
        )
    }

    private static String stripBomAndLeadingJunk(String s) {
        if (s == null) return null
        // BOM
        if (!s.isEmpty() && s.charAt(0) == '\uFEFF') s = s.substring(1)
        // мусор до первого '<'
        int idx = s.indexOf('<')
        return (idx > 0) ? s.substring(idx) : s
    }

    private static String stripDoctype(String s) {
        if (s == null) return null
        // Убираем <!DOCTYPE ...> (может быть с внутренним подмножеством)
        // Достаточно для твоего XML, и не включает опасные сущности.
        return s.replaceFirst("(?is)<!DOCTYPE[^>]*?(\\[[\\s\\S]*?\\])?\\s*>", "")
    }
}
