package com.peatroxd.xmltodb.source;

import java.io.IOException;
import java.io.InputStream;

/**
 * Abstraction over where the catalog XML comes from (URL, file, classpath, etc.).
 * Keeps network / IO out of parsing logic so it is easy to test.
 */
public interface CatalogSource {

    InputStream openStream() throws IOException;
}
