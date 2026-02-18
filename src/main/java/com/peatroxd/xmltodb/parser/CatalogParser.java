package com.peatroxd.xmltodb.parser;

import com.peatroxd.xmltodb.model.ParsedCatalog;

import java.io.IOException;
import java.io.InputStream;

public interface CatalogParser {
    ParsedCatalog parse(InputStream xml) throws IOException;
}
