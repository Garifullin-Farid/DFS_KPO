# Распределённое хранилище файлов

Веб-сервис распределённого хранилища файлов с репликацией данных между узлами и автоматическим восстановлением.

## Состав

- `coordinator` — сервис-координатор (Java 21, Spring Boot, PostgreSQL, Flyway)
- `storage-node` — узел хранения фрагментов (Java 21, Spring Boot)
- `frontend` — веб-интерфейс (React, Vite)
- `docker-compose.yml` — запуск системы целиком

## Запуск

```bash
cp .env.example .env
docker compose up --build
```

Интерфейс: http://localhost (порт задаётся `FRONTEND_PORT`), Swagger UI: http://localhost:8080/swagger-ui.html.

## Разработка

```bash
bash scripts/install-hooks.sh
cd coordinator && mvn verify
cd storage-node && mvn verify
cd frontend && npm install && npm run lint && npm run test:coverage
```

Для интеграционных тестов нужна PostgreSQL (`DB_URL`, `DB_USER`, `DB_PASSWORD`).

## API

| Метод | Путь | Описание |
|-------|------|----------|
| POST | `/api/auth/register` | регистрация |
| POST | `/api/auth/login` | вход |
| GET | `/api/profile` | профиль и квота |
| POST | `/api/files` | загрузка файла |
| GET | `/api/files` | список файлов |
| GET | `/api/files/{id}` | фрагменты файла и узлы |
| GET | `/api/files/{id}/download` | скачивание |
| DELETE | `/api/files/{id}` | удаление |
| GET | `/api/nodes` | узлы хранения |
| GET | `/api/health` | проверка работы |

История изменений: [CHANGELOG.md](CHANGELOG.md).
