package com.peatroxd.xmltodb.model;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;

public record ParsedCatalog(
        Map<String, List<Map<String, Object>>> tables
) {
    public List<String> tableNames() {
        return new ArrayList<>(tables.keySet());
    }
}
