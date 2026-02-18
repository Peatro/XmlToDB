package com.peatroxd.xmltodb.service;

import java.util.List;

public interface XmlCatalogService {

    List<String> getTableNames();

    String getTableDDL(String tableName);

    void update();

    void update(String tableName);
}
