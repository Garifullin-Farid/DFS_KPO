# Распределённое хранилище файлов

Веб-сервис распределённого хранилища файлов с репликацией данных между узлами и автоматическим восстановлением.

## Состав

- `coordinator` — сервис-координатор (Java 21, Spring Boot, PostgreSQL, Flyway)
- `storage-node` — узел хранения фрагментов (Java 21, Spring Boot)
- `e2e` — сквозные тесты (Playwright)
- `frontend` — веб-интерфейс (React, Vite)
- `docker-compose.yml` — запуск системы целиком

## Запуск

```bash
cp .env.example .env
docker compose up --build
```

Интерфейс: http://localhost (порт задаётся `FRONTEND_PORT`), Swagger UI: http://localhost:8080/swagger-ui.html.

## Репликация

Каждый фрагмент хранится в нескольких копиях (`REPLICATION_FACTOR`, по умолчанию 2). Узлы шлют сигнал жизни каждые 10 секунд; узел без сигнала более 30 секунд считается недоступным, недостающие копии создаются автоматически, контрольные суммы копий проверяются по расписанию.

## Разработка

```bash
bash scripts/install-hooks.sh
cd coordinator && mvn verify
cd storage-node && mvn verify
cd frontend && npm install && npm run lint && npm run test:coverage
```

Сквозные тесты (нужна запущенная система, `docker compose up -d --build`):

```bash
cd e2e && npm install && npx playwright install chromium && npx playwright test
```

Для интеграционных тестов нужна PostgreSQL (`DB_URL`, `DB_USER`, `DB_PASSWORD`). Адрес для сквозных тестов задаётся переменной `E2E_BASE_URL` (по умолчанию http://localhost).

## API

| Метод | Путь | Описание |
|-------|------|----------|
| POST | `/api/auth/register` | регистрация |
| POST | `/api/auth/login` | вход |
| GET | `/api/profile` | профиль и квота |
| POST | `/api/files` | загрузка файла |
| GET | `/api/files?query=` | список файлов, поиск по части имени |
| GET | `/api/files/{id}` | фрагменты файла и узлы |
| GET | `/api/files/{id}/download` | скачивание |
| DELETE | `/api/files/{id}` | удаление |
| GET | `/api/nodes` | узлы хранения |
| GET | `/api/cluster` | состояние кластера |
| POST | `/api/cluster/recover` | восстановление недостающих копий |
| POST | `/api/cluster/verify` | проверка целостности копий |
| POST | `/api/internal/nodes/heartbeat` | сигнал жизни узла (по секрету) |
| GET | `/api/health` | проверка работы |

История изменений: [CHANGELOG.md](CHANGELOG.md).
