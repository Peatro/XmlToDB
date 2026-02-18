package com.peatroxd.xmltodb.service;

import java.util.List;

public interface XmlCatalogService {

    List<String> getTableNames();

    String getTableDDL(String tableName);

    List<String> getColumnNames(String tableName);

    boolean isColumnId(String tableName, String columnName);

    String getDDLChange(String tableName);

    void update();

    void update(String tableName);
}
