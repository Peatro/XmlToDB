# XmlToDB
![Java](https://img.shields.io/badge/Java-17-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.2-brightgreen)
![Gradle](https://img.shields.io/badge/Gradle-9.3.0-02303A)
![Groovy](https://img.shields.io/badge/Groovy-3.0.25-4298B8)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791)
![Docker](https://img.shields.io/badge/Docker-enabled-blue)

CLI-утилита, которая скачивает XML-каталог и загружает данные в PostgreSQL.
Парсинг сделан на Groovy `XmlSlurper`, загрузка — через JDBC.

Парсер формирует три таблицы:
- `currencies`
- `categories`
- `offers`

## Требования

- Docker

## Быстрый старт (только Docker)

1) Поднять Postgres:

```bash
docker compose up -d db
```

2) Запустить CLI (интерактивно в контейнере):

```bash
docker compose run --rm app
```

3) Запустить одну команду:

```bash
docker compose run --rm app tables
docker compose run --rm app "ddl offers"
docker compose run --rm app "update offers"
```

## Команды

- `tables` — вывести список таблиц из XML
- `ddl <table>` — вывести CREATE TABLE для таблицы
- `columns <table>` — вывести колонки, выведенные из XML
- `isid <table> <column>` — проверить уникальность значений колонки
- `ddl-change <table>` — вывести ALTER TABLE для недостающих колонок
- `update [table]` — обновить одну таблицу или все
- `help` — помощь
- `exit` | `quit` — выход из интерактивного режима

## Конфигурация

Значения по умолчанию лежат в `src/main/resources/application.yml`.
Переопределение через переменные окружения (в Docker — через `-e` или `docker-compose.yml`):

- `APP_XML_URL`
- `SPRING_DATASOURCE_URL`
- `SPRING_DATASOURCE_USERNAME`
- `SPRING_DATASOURCE_PASSWORD`

Пример:

```bash
export APP_XML_URL="https://example.com/catalog.xml"
export SPRING_DATASOURCE_PASSWORD="secret"
```

## Поведение схемы

- Колонки выводятся из XML; все поля — `TEXT`, кроме `params_json` (`JSONB`).
- Первичный ключ:
  - `offers.vendorCode` (если отсутствует — используется `offers.id`)
  - `id` для остальных таблиц, если он есть
- Если существующая схема БД имеет лишние или отсутствующие колонки, `update`
  завершится с ошибкой. В этом случае нужно удалить таблицы или пересоздать БД.

Удалить docker-том с БД:

```bash
docker compose down -v
```

## Docker CLI

Запуск CLI внутри контейнера:

```bash
docker compose run --rm app
```

Запуск одной команды:

```bash
docker compose run --rm app tables
docker compose run --rm app "ddl offers"
```

Скрипты-обертки:

```bash
./scripts/cli.sh tables
./scripts/cli.ps1 tables
```

## Локальный запуск (опционально)

Если запускать без Docker, нужен Java 17+ и локальный Postgres:

```bash
./gradlew bootRun
./gradlew bootRun --args="tables"
```

## Тесты

```bash
./gradlew test
```

## Сборка jar

```bash
./gradlew bootJar
java -jar build/libs/XmlToDB-*.jar
```
