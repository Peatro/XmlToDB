package com.peatroxd.xmltodb.service;

import com.peatroxd.xmltodb.model.ParsedCatalog;
import com.peatroxd.xmltodb.parser.XmlCatalogParser;
import org.postgresql.util.PGobject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class XmlCatalogService {

    private final JdbcTemplate jdbc;
    private final String xmlUrl;
    private final XmlCatalogParser parser = new XmlCatalogParser();

    public XmlCatalogService(JdbcTemplate jdbc, @Value("${app.xmlUrl}") String xmlUrl) {
        this.jdbc = jdbc;
        this.xmlUrl = xmlUrl;
    }

    public List<String> getTableNames() {
        return List.of("currencies", "categories", "offers");
    }

    public String getTableDDL(String tableName) {
        ParsedCatalog catalog = parser.parseFromUrl(xmlUrl);
        Schema schema = inferSchema(tableName, catalog);

        String cols = schema.columns()
                .stream()
                .map(c -> q(c.name()) + " " + c.sqlType()
                        .ddl() + (c.nullable() ? "" : " NOT NULL"))
                .collect(Collectors.joining(",\n  "));

        String pk = schema.primaryKey() != null ? ",\n  PRIMARY KEY (" + q(schema.primaryKey()) + ")" : "";
        return "CREATE TABLE IF NOT EXISTS " + q(schema.tableName()) + " (\n  " + cols + pk + "\n);";
    }

    @Transactional
    public void update() {
        for (String t : getTableNames()) update(t);
    }

    @Transactional
    public void update(String tableName) {
        ParsedCatalog catalog = parser.parseFromUrl(xmlUrl);
        Schema schema = inferSchema(tableName, catalog);

        ensureTableExists(schema);
        ensureSchemaMatches(schema);

        List<Map<String, Object>> rows = getRows(tableName, catalog);
        upsertBatch(schema, rows);
    }

    // ---------- internals ----------

    private List<Map<String, Object>> getRows(String tableName, ParsedCatalog catalog) {
        return switch (tableName) {
            case "currencies" -> catalog.currencies();
            case "categories" -> catalog.categories();
            case "offers" -> catalog.offers();
            default -> throw new IllegalArgumentException("Unknown table: " + tableName);
        };
    }

    private Schema inferSchema(String tableName, ParsedCatalog catalog) {
        List<Map<String, Object>> rows = getRows(tableName, catalog);
        Set<String> cols = new LinkedHashSet<>();
        for (Map<String, Object> r : rows) cols.addAll(r.keySet());

        // гарантируем нужные колонки даже если в первой пачке их нет
        if ("offers".equals(tableName)) {
            cols.add("vendorCode"); // как в ТЗ
        }

        List<Schema.Column> columns = new ArrayList<>();
        for (String c : cols) {
            SqlType t = inferType(c, rows);
            boolean nullable = !"offers".equals(tableName) || !"vendorCode".equals(c);

            // правила nullable / PK
            // мы сделаем effective vendorCode

            columns.add(new Schema.Column(c, t, nullable));
        }

        String pk = null;
        if ("offers".equals(tableName)) pk = "vendorCode"; // по ТЗ
        if ("currencies".equals(tableName)) pk = "id";
        if ("categories".equals(tableName)) pk = "id";

        return new Schema(tableName, columns, pk);
    }

    private SqlType inferType(String column, List<Map<String, Object>> rows) {
        // params_json явно JSONB
        if ("params_json".equals(column)) return SqlType.JSONB;

        boolean seenDecimal = false;
        boolean seenInt = false;
        boolean seenBool = false;

        for (Map<String, Object> r : rows) {
            Object v = r.get(column);
            if (v == null) continue;
            String s = v.toString()
                    .trim();
            if (s.isBlank()) continue;

            if (looksBool(s)) seenBool = true;
            else if (looksInt(s)) seenInt = true;
            else if (looksDecimal(s)) seenDecimal = true;
            else return SqlType.TEXT;
        }

        if (seenBool && !(seenInt || seenDecimal)) return SqlType.BOOLEAN;
        if (seenDecimal) return SqlType.NUMERIC;
        if (seenInt) return SqlType.INTEGER;
        return SqlType.TEXT;
    }

    private void ensureTableExists(Schema schema) {
        jdbc.execute(getTableDDL(schema.tableName()));
    }

    private void ensureSchemaMatches(Schema schema) {
        // если таблицы нет — information_schema вернёт 0 строк, и мы тут не упадём “мимо кассы”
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

        if (existing.isEmpty()) return; // только что создали — ок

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

    private void upsertBatch(Schema schema, List<Map<String, Object>> rows) {
        if (rows.isEmpty()) return;

        List<String> cols = schema.columns()
                .stream()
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
            // “effective vendorCode” — ключевой фикс
            if ("offers".equals(schema.tableName())) {
                String vc = toStr(row.get("vendorCode"));
                String id = toStr(row.get("id"));
                if (vc == null || vc.isBlank()) {
                    row = new LinkedHashMap<>(row);
                    row.put("vendorCode", id); // fallback
                }
            }

            for (int i = 0; i < cols.size(); i++) {
                String c = cols.get(i);
                Schema.Column col = schema.columns()
                        .get(i);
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

    // ---------- helpers ----------

    private String q(String ident) {
        return "\"" + ident.replace("\"", "\"\"") + "\"";
    }

    private static String toStr(Object o) {
        if (o == null) return null;
        String s = o.toString();
        return s.isBlank() ? null : s;
    }

    private static boolean looksBool(String s) {
        String x = s.trim()
                .toLowerCase(Locale.ROOT);
        return x.equals("true") || x.equals("false") || x.equals("0") || x.equals("1");
    }

    private static boolean looksInt(String s) {
        try {
            Integer.parseInt(s.trim());
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean looksDecimal(String s) {
        // в XML встречается "0,01" — заменяем запятую на точку
        String x = s.trim()
                .replace(',', '.');
        try {
            new BigDecimal(x);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static Integer safeInt(String s) {
        if (s == null) return null;
        s = s.trim();
        if (s.isEmpty()) return null;
        // иногда прилетает "7.0" или "7,0" — если хочешь, можно аккуратно резать
        s = s.replace(',', '.');
        int dot = s.indexOf('.');
        if (dot > 0) s = s.substring(0, dot);
        return Integer.valueOf(s);
    }

    private static BigDecimal safeDecimal(String s) {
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
