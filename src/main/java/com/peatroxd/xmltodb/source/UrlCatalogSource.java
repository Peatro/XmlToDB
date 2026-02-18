package com.peatroxd.xmltodb.source;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;

@Component
public class UrlCatalogSource implements CatalogSource {

    private final String xmlUrl;

    public UrlCatalogSource(@Value("${app.xmlUrl}") String xmlUrl) {
        this.xmlUrl = xmlUrl;
    }

    @Override
    public InputStream openStream() throws IOException {
        if (xmlUrl == null || xmlUrl.isBlank()) {
            throw new IllegalArgumentException("app.xmlUrl is not configured");
        }

        URLConnection connection = new URL(xmlUrl).openConnection();
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(60_000);
        connection.setRequestProperty("User-Agent", "SpringJavaXmlImporter/1.0");
        return connection.getInputStream();
    }
}
