package com.peatroxd.xmltodb.service;

import java.util.List;

public interface XmlCatalogService {

    /**
     * Возвращает названия таблиц из XML (currency, categories, offers)
     * @return {@code List<String>}
     */
    List<String> getTableNames();

    /**
     * Создает sql для создания таблиц динамически из XML
     * @param tableName
     * @return {@code String}
     */
    String getTableDDL(String tableName);

    /**
     * Обновляет данные в таблицах бд
     * на основе Id
     * если поменялась структура выдает exception
     */
    void update();

    /**
     * Обновляет данные в таблицах бд
     * если поменялась структура выдает exception
     * @param tableName
     */
    void update(String tableName);

}
