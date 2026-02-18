# XmlToDB

CLI утилита: скачивает XML-каталог и загружает данные в PostgreSQL (currencies, categories, offers).

## Быстрый старт

1) Поднять Postgres:

```bash
docker compose up -d
```

2) Запуск:

```bash
./gradlew bootRun --args="tables"
./gradlew bootRun --args="ddl offers"
./gradlew bootRun --args="update offers"
```

## Конфигурация

Все значения можно переопределять через переменные окружения:

- `APP_XML_URL`
- `SPRING_DATASOURCE_URL`
- `SPRING_DATASOURCE_USERNAME`
- `SPRING_DATASOURCE_PASSWORD`

Пример:

```bash
export APP_XML_URL="https://example.com/catalog.xml"
export SPRING_DATASOURCE_PASSWORD="secret"
```

## Production hardening (TODO)

- Лимит размера XML и/или потоковый парсинг (StAX)
- Безопасная обработка DTD/внешних сущностей (XXE)
- SSRF protection (allowlist доменов для APP_XML_URL)
- Интеграционные тесты через Testcontainers
