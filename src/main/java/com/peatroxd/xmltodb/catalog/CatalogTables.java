package com.peatroxd.xmltodb.catalog;

public final class CatalogTables {

    private CatalogTables() {}

    public static final class Tables {
        private Tables() {}

        public static final String OFFERS = "offers";
        public static final String CURRENCIES = "currencies";
        public static final String CATEGORIES = "categories";
    }

    public static final class Columns {
        private Columns() {}

        public static final String ID = "id";
        public static final String VENDOR_CODE = "vendorCode";
        public static final String PARAMS_JSON = "params_json";
        public static final String AVAILABLE = "available";
        public static final String RATE = "rate";
        public static final String PARENT_ID = "parentId";
        public static final String NAME = "name";
    }
}
