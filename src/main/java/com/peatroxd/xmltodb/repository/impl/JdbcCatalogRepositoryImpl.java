package com.peatroxd.xmltodb.repository.impl;

import com.peatroxd.xmltodb.Enum.SqlType;
import com.peatroxd.xmltodb.model.Schema;
import com.peatroxd.xmltodb.repository.CatalogRepository;
import org.postgresql.util.PGobject;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.List;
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
        List<String> existing = getTableColumns(schema.tableName());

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

        String pk = schema.primaryKey();
        if (pk != null && !pk.isBlank()) {
            Integer cnt = jdbc.queryForObject(
                    """
                            SELECT COUNT(*)
                            FROM information_schema.table_constraints tc
                            JOIN information_schema.key_column_usage kcu
                              ON tc.constraint_name = kcu.constraint_name
                             AND tc.table_schema = kcu.table_schema
                            WHERE tc.table_schema = 'public'
                              AND tc.table_name = ?
                              AND tc.constraint_type IN ('PRIMARY KEY', 'UNIQUE')
                              AND kcu.column_name = ?
                            """,
                    Integer.class,
                    schema.tableName(),
                    pk
            );
            if (cnt == null || cnt == 0) {
                throw new IllegalStateException(
                        "Missing UNIQUE/PK on '" + schema.tableName() + "." + pk + "'. Drop table and re-run update.");
            }
        }
    }

    @Override
    public boolean tableExists(String tableName) {
        Integer cnt = jdbc.queryForObject(
                """
                        SELECT COUNT(*)
                        FROM information_schema.tables
                        WHERE table_schema = 'public' AND table_name = ?
                        """,
                Integer.class,
                tableName
        );
        return cnt != null && cnt > 0;
    }

    @Override
    public List<String> getTableColumns(String tableName) {
        return jdbc.queryForList(
                """
                        SELECT column_name
                        FROM information_schema.columns
                        WHERE table_schema = 'public' AND table_name = ?
                        ORDER BY ordinal_position
                        """,
                String.class,
                tableName
        );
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
        if (pk == null || pk.isBlank()) {
            throw new IllegalStateException("No primary key inferred for table '" + schema.tableName() + "'");
        }

        String updateSet = cols.stream()
                .filter(c -> !Objects.equals(c, pk))
                .map(c -> q(c) + " = EXCLUDED." + q(c))
                .collect(Collectors.joining(", "));

        String sql;
        if (updateSet.isBlank()) {
            sql = "INSERT INTO " + q(schema.tableName()) +
                    " (" + insertCols + ") VALUES (" + placeholders + ") " +
                    "ON CONFLICT (" + q(pk) + ") DO NOTHING;";
        } else {
            sql = "INSERT INTO " + q(schema.tableName()) +
                    " (" + insertCols + ") VALUES (" + placeholders + ") " +
                    "ON CONFLICT (" + q(pk) + ") DO UPDATE SET " + updateSet + ";";
        }

        jdbc.batchUpdate(sql, rows, 500, (PreparedStatement ps, Map<String, Object> row) -> {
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

        if (sqlType == SqlType.JSONB) {
            PGobject obj = new PGobject();
            obj.setType("jsonb");
            obj.setValue(v.toString());
            ps.setObject(idx, obj);
            return;
        }
        ps.setObject(idx, v);
    }

    private String q(String ident) {
        return "\"" + ident.replace("\"", "\"\"") + "\"";
    }

}
