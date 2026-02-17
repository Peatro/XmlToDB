package com.peatroxd.xmltodb.model;

import java.util.List;
import java.util.Map;

public record ParsedCatalog(
        List<Map<String, Object>> currencies,
        List<Map<String, Object>> categories,
        List<Map<String, Object>> offers
) {}
