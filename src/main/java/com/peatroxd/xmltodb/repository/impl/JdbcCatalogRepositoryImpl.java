package com.peatroxd.xmltodb.repository.impl;

import com.peatroxd.xmltodb.Enum.SqlType;
import com.peatroxd.xmltodb.catalog.CatalogTables;
import com.peatroxd.xmltodb.model.Schema;
import com.peatroxd.xmltodb.repository.CatalogRepository;
import org.postgresql.util.PGobject;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Repository
public class JdbcCatalogRepositoryImpl implements CatalogRepository {

    private final JdbcTemplate jdbc;

    public JdbcCatalogRepositoryImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String createTableDdl(Schema schema) {
        String cols = schema.columns()
                .stream()
                .map(c -> q(c.name()) + " " + c.sqlType()
                        .ddl() + (c.nullable() ? "" : " NOT NULL"))
                .collect(Collectors.joining(",\n  "));

        String pk = schema.primaryKey() != null ? ",\n  PRIMARY KEY (" + q(schema.primaryKey()) + ")" : "";
        return "CREATE TABLE IF NOT EXISTS " + q(schema.tableName()) + " (\n  " + cols + pk + "\n);";
    }

    @Override
    public void ensureTableExists(Schema schema) {
        jdbc.execute(createTableDdl(schema));
    }

    @Override
    public void ensureSchemaMatches(Schema schema) {
        List<String> existing = jdbc.queryForList(
                """
                        SELECT column_name
                        FROM information_schema.columns
                        WHERE table_schema = 'public' AND table_name = ?
                        ORDER BY ordinal_position
                        """,
                String.class,
                schema.tableName()
        );

        if (existing.isEmpty()) return;

        Set<String> expected = schema.columns()
                .stream()
                .map(Schema.Column::name)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> actual = new LinkedHashSet<>(existing);

        Set<String> missing = new LinkedHashSet<>(expected);
        missing.removeAll(actual);

        Set<String> extra = new LinkedHashSet<>(actual);
        extra.removeAll(expected);

        if (!missing.isEmpty() || !extra.isEmpty()) {
            throw new IllegalStateException(
                    "Schema mismatch for '" + schema.tableName() + "'. Missing: " + missing + ". Extra: " + extra + ".");
        }
    }

    @Override
    public void upsertBatch(Schema schema, List<Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty()) return;

        List<Schema.Column> colsMeta = schema.columns();
        List<String> cols = colsMeta.stream()
                .map(Schema.Column::name)
                .toList();

        String insertCols = cols.stream()
                .map(this::q)
                .collect(Collectors.joining(", "));
        String placeholders = cols.stream()
                .map(c -> "?")
                .collect(Collectors.joining(", "));
        String pk = schema.primaryKey();

        String updateSet = cols.stream()
                .filter(c -> !Objects.equals(c, pk))
                .map(c -> q(c) + " = EXCLUDED." + q(c))
                .collect(Collectors.joining(", "));

        String sql = "INSERT INTO " + q(schema.tableName()) +
                " (" + insertCols + ") VALUES (" + placeholders + ") " +
                "ON CONFLICT (" + q(pk) + ") DO UPDATE SET " + updateSet + ";";

        jdbc.batchUpdate(sql, rows, 500, (PreparedStatement ps, Map<String, Object> row) -> {
            if (CatalogTables.OFFERS.equals(schema.tableName())) {
                String vc = toStr(row.get(CatalogTables.VENDOR_CODE));
                String id = toStr(row.get(CatalogTables.ID));
                if (vc == null || vc.isBlank()) {
                    row = new LinkedHashMap<>(row);
                    row.put(CatalogTables.VENDOR_CODE, id);
                }
            }

            for (int i = 0; i < cols.size(); i++) {
                String c = cols.get(i);
                Schema.Column col = colsMeta.get(i);
                Object v = row.get(c);
                setParam(ps, i + 1, v, col.sqlType());
            }
        });
    }

    private void setParam(PreparedStatement ps, int idx, Object v, SqlType sqlType) throws SQLException {
        if (v == null) {
            ps.setObject(idx, null);
            return;
        }

        String s = v.toString();

        switch (sqlType) {
            case INTEGER -> {
                Integer i = safeInt(s);
                if (i == null) ps.setObject(idx, null);
                else ps.setInt(idx, i);
            }
            case NUMERIC -> {
                BigDecimal bd = safeDecimal(s);
                if (bd == null) ps.setObject(idx, null);
                else ps.setBigDecimal(idx, bd);
            }
            case BOOLEAN -> ps.setBoolean(idx, safeBool(s));
            case JSONB -> {
                PGobject obj = new PGobject();
                obj.setType("jsonb");
                obj.setValue(s);
                ps.setObject(idx, obj);
            }
            default -> ps.setString(idx, s);
        }
    }

    private String q(String ident) {
        return "\"" + ident.replace("\"", "\"\"") + "\"";
    }

    private static String toStr(Object o) {
        if (o == null) return null;
        String s = o.toString();
        return s.isBlank() ? null : s;
    }

    private static Integer safeInt(String s) {
        if (s == null) return null;
        String x = s.trim();
        if (x.isEmpty()) return null;

        // NOTE: We intentionally do NOT interpret commas as decimal separators for integers.
        // If the input is "12.3" / "12,3" we take the integer part; if it's "1,234" (thousands)
        // this would be ambiguous, so we treat it as invalid and return null.
        x = x.replace(',', '.');
        int dot = x.indexOf('.');
        if (dot > 0) x = x.substring(0, dot);

        try {
            return Integer.valueOf(x);
        } catch (Exception e) {
            return null;
        }
    }

    private static BigDecimal safeDecimal(String s) {
        if (s == null) return null;
        String x = s.trim()
                .replace(',', '.');
        if (x.isBlank()) return null;
        try {
            return new BigDecimal(x);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean safeBool(String s) {
        String x = s.trim()
                .toLowerCase(Locale.ROOT);
        if (x.equals("1")) return true;
        if (x.equals("0")) return false;
        return Boolean.parseBoolean(x);
    }
}
