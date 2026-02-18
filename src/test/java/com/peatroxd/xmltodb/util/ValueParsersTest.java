package com.peatroxd.xmltodb.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ValueParsersTest {

    @Test
    void parseBooleanNullable_handlesCommonForms() {
        assertEquals(Boolean.TRUE, ValueParsers.parseBooleanNullable("true"));
        assertEquals(Boolean.FALSE, ValueParsers.parseBooleanNullable("false"));
        assertEquals(Boolean.TRUE, ValueParsers.parseBooleanNullable("1"));
        assertEquals(Boolean.FALSE, ValueParsers.parseBooleanNullable("0"));
        assertEquals(Boolean.TRUE, ValueParsers.parseBooleanNullable(" yes "));
        assertEquals(Boolean.FALSE, ValueParsers.parseBooleanNullable("No"));
        assertEquals(Boolean.TRUE, ValueParsers.parseBooleanNullable("Y"));
        assertEquals(Boolean.FALSE, ValueParsers.parseBooleanNullable("n"));
    }

    @Test
    void parseBooleanNullable_returnsNullForUnknownOrBlank() {
        assertNull(ValueParsers.parseBooleanNullable(null));
        assertNull(ValueParsers.parseBooleanNullable(""));
        assertNull(ValueParsers.parseBooleanNullable("   "));
        assertNull(ValueParsers.parseBooleanNullable("maybe"));
        assertNull(ValueParsers.parseBooleanNullable("2"));
    }
}
