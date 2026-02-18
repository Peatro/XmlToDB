package com.peatroxd.xmltodb.util;

import com.peatroxd.xmltodb.Enum.SqlType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class InferenceUtilsTest {

    @Test
    void inferSqlType_detectsBooleanWhenOnlyBooleansPresent() {
        List<Map<String,Object>> rows = List.of(
                Map.of("available", "true"),
                Map.of("available", "0"),
                Map.of("available", "yes")
        );
        assertEquals(SqlType.BOOLEAN, InferenceUtils.inferSqlType("available", rows, "params_json"));
    }

    @Test
    void inferSqlType_prefersNumericOverIntegerWhenDecimalSeen() {
        List<Map<String,Object>> rows = List.of(
                Map.of("price", "10"),
                Map.of("price", "10.5")
        );
        assertEquals(SqlType.NUMERIC, InferenceUtils.inferSqlType("price", rows, "params_json"));
    }

    @Test
    void inferSqlType_returnsJsonbForParamsColumn() {
        List<Map<String,Object>> rows = List.of(Map.of("params_json", "{\"a\":1}"));
        assertEquals(SqlType.JSONB, InferenceUtils.inferSqlType("params_json", rows, "params_json"));
    }
}
