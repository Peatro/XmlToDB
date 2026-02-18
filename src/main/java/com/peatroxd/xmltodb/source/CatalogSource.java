package com.peatroxd.xmltodb.source;

import java.io.IOException;
import java.io.InputStream;

public interface CatalogSource {
    InputStream openStream() throws IOException;
}
