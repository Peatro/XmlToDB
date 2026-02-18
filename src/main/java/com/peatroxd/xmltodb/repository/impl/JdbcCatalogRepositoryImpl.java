package com.peatroxd.xmltodb.repository.impl;

import com.peatroxd.xmltodb.Enum.SqlType;
import com.peatroxd.xmltodb.model.Schema;
import com.peatroxd.xmltodb.repository.CatalogRepository;
import com.peatroxd.xmltodb.sql.SqlNames;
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
import java.util.stream.IntStream;

@Repository
public class JdbcCatalogRepositoryImpl implements CatalogRepository {

    private final JdbcTemplate jdbc;

    public JdbcCatalogRepositoryImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String createTableDdl(Schema schema) {
        String columnDefinitions = buildColumnDefinitions(schema.columns());

        String primaryKeyColumn = schema.primaryKey();
        String primaryKeyClause = buildPrimaryKeyClause(primaryKeyColumn);
        return "CREATE TABLE IF NOT EXISTS " + SqlNames.tableRef(schema.tableName())
                + " (\n  " + columnDefinitions + primaryKeyClause + "\n);";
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

        String primaryKeyColumn = schema.primaryKey();
        if (primaryKeyColumn != null && !primaryKeyColumn.isBlank()) {
            Integer constraintCount = jdbc.queryForObject(
                    """
                            SELECT COUNT(*)
                            FROM information_schema.table_constraints tc
                            JOIN information_schema.key_column_usage kcu
                              ON tc.constraint_name = kcu.constraint_name
                             AND tc.table_schema = kcu.table_schema
                            WHERE tc.table_schema = ?
                              AND tc.table_name = ?
                              AND tc.constraint_type IN ('PRIMARY KEY', 'UNIQUE')
                              AND kcu.column_name = ?
                            """,
                    Integer.class,
                    SqlNames.DEFAULT_SCHEMA,
                    schema.tableName(),
                    primaryKeyColumn
            );
            if (constraintCount == null || constraintCount == 0) {
                throw new IllegalStateException(
                        "Missing UNIQUE/PK on '" + schema.tableName() + "." + primaryKeyColumn + "'. Drop table and re-run update.");
            }
        }
    }

    @Override
    public boolean tableExists(String tableName) {
        Integer tableCount = jdbc.queryForObject(
                """
                        SELECT COUNT(*)
                        FROM information_schema.tables
                        WHERE table_schema = ? AND table_name = ?
                        """,
                Integer.class,
                SqlNames.DEFAULT_SCHEMA,
                tableName
        );
        return tableCount != null && tableCount > 0;
    }

    @Override
    public List<String> getTableColumns(String tableName) {
        return jdbc.queryForList(
                """
                        SELECT column_name
                        FROM information_schema.columns
                        WHERE table_schema = ? AND table_name = ?
                        ORDER BY ordinal_position
                        """,
                String.class,
                SqlNames.DEFAULT_SCHEMA,
                tableName
        );
    }

    @Override
    public void upsertBatch(Schema schema, List<Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty()) return;

        List<Schema.Column> columnDefinitions = schema.columns();
        List<String> columnNames = extractColumnNames(columnDefinitions);
        String primaryKeyColumn = schema.primaryKey();
        if (primaryKeyColumn == null || primaryKeyColumn.isBlank()) {
            throw new IllegalStateException("No primary key inferred for table '" + schema.tableName() + "'");
        }

        String sqlStatement = buildUpsertSql(schema.tableName(), columnNames, primaryKeyColumn);

        jdbc.batchUpdate(sqlStatement, rows, 500, (PreparedStatement statement, Map<String, Object> row) -> {
            for (int index = 0; index < columnNames.size(); index++) {
                String columnName = columnNames.get(index);
                Schema.Column column = columnDefinitions.get(index);
                Object value = row.get(columnName);
                setParameter(statement, index + 1, value, column.sqlType());
            }
        });
    }

    private void setParameter(PreparedStatement statement, int parameterIndex, Object value, SqlType sqlType)
            throws SQLException {
        if (value == null) {
            statement.setObject(parameterIndex, null);
            return;
        }

        if (sqlType == SqlType.JSONB) {
            PGobject obj = new PGobject();
            obj.setType("jsonb");
            obj.setValue(value.toString());
            statement.setObject(parameterIndex, obj);
            return;
        }
        statement.setObject(parameterIndex, value);
    }

    private String buildColumnDefinitions(List<Schema.Column> columns) {
        return columns.stream()
                .map(column -> SqlNames.quoteIdentifier(column.name()) + " " + column.sqlType()
                        .ddl() + (column.nullable() ? "" : " NOT NULL"))
                .collect(Collectors.joining(",\n  "));
    }

    private String buildPrimaryKeyClause(String primaryKeyColumn) {
        if (primaryKeyColumn == null) return "";
        return ",\n  PRIMARY KEY (" + SqlNames.quoteIdentifier(primaryKeyColumn) + ")";
    }

    private List<String> extractColumnNames(List<Schema.Column> columns) {
        return columns.stream()
                .map(Schema.Column::name)
                .toList();
    }

    private String buildUpsertSql(String tableName, List<String> columnNames, String primaryKeyColumn) {
        String insertColumns = joinQuoted(columnNames);
        String valuePlaceholders = joinPlaceholders(columnNames.size());
        String updateSetClause = buildUpdateSetClause(columnNames, primaryKeyColumn);

        if (updateSetClause.isBlank()) {
            return "INSERT INTO " + SqlNames.tableRef(tableName) +
                    " (" + insertColumns + ") VALUES (" + valuePlaceholders + ") " +
                    "ON CONFLICT (" + SqlNames.quoteIdentifier(primaryKeyColumn) + ") DO NOTHING;";
        }
        return "INSERT INTO " + SqlNames.tableRef(tableName) +
                " (" + insertColumns + ") VALUES (" + valuePlaceholders + ") " +
                "ON CONFLICT (" + SqlNames.quoteIdentifier(
                primaryKeyColumn) + ") DO UPDATE SET " + updateSetClause + ";";
    }

    private String buildUpdateSetClause(List<String> columnNames, String primaryKeyColumn) {
        return columnNames.stream()
                .filter(columnName -> !Objects.equals(columnName, primaryKeyColumn))
                .map(columnName -> SqlNames.quoteIdentifier(columnName) + " = EXCLUDED." + SqlNames.quoteIdentifier(
                        columnName))
                .collect(Collectors.joining(", "));
    }

    private String joinQuoted(List<String> columnNames) {
        return columnNames.stream()
                .map(SqlNames::quoteIdentifier)
                .collect(Collectors.joining(", "));
    }

    private String joinPlaceholders(int columnCount) {
        return IntStream.range(0, columnCount)
                .mapToObj(index -> "?")
                .collect(Collectors.joining(", "));
    }

}
