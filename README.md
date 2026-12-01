# Binance Chart Tracker & QA

Desktop-приложение на **Java 23** и **Apache Maven** для просмотра криптовалютных котировок и интерактивных графиков в стиле **Binance** с реальными рыночными данными (REST + WebSocket API Binance), а также комплексный набор автотестов на базе **TestNG** и **Rest Assured**.

---

## Ключевые возможности

- **Стартовый экран поиска (`Search`):**
  - Запуск сразу с экрана поиска криптовалютных пар (`BTC`, `BTCUSDT`, `ETH`, `SOL` и др.).
  - Автоподсказки активных спотовых пар из `GET /api/v3/exchangeInfo` и кнопки быстрого выбора популярных пар.
  - Умная нормализация и валидация ввода (`btc` → `BTCUSDT`, `eth/usdt` → `ETHUSDT`, защита от пустого и некорректного ввода).
- **Живой график в стиле Binance:**
  - Загрузка исторических свечей из `GET /api/v3/klines` и суточной статистики из `GET /api/v3/ticker/24hr`.
  - Потоковое обновление в реальном времени через **Binance WebSocket** (`wss://stream.binance.com:9443/stream?streams=<symbol>@kline_<interval>/<symbol>@ticker`) с автоматическим **REST polling fallback**, если WebSocket недоступен.
  - Плавный пересчёт границ графика при движении цены вверх и вниз.
  - Отображение текущей цены, изменения за 24ч (зелёный `#0ECB81` при росте, красный `#F6465D` при падении), `24h High`, `24h Low`, `24h Volume`.
  - Переключение таймфреймов: `1m`, `5m`, `15m`, `1h`, `4h`, `1d`.
  - Переключение режимов отображения: **Candles** (свечной график) и **Line** (линейный график с заливкой) + гистограмма объёмов.
  - Интерактивность: перекрестие с OHLCV-подсказкой при наведении, масштабирование колесом мыши, перетаскивание истории и кнопка `Reset View`.
- **Цветовая схема Binance Dark:**
  - Основной фон приложения: `#181A20`
  - Акцентные элементы и кнопки: `#F0B90B`
- **Устойчивость к сбоям:**
  - Информативный баннер с кнопкой **«Повторить»** при отсутствии сети, таймауте или ошибке Binance API (`-1121 Invalid symbol`, HTTP 429, 5xx).

---

## Технологический стек и структура проекта

- **Язык:** Java 23 (`java.net.http.HttpClient`, `WebSocket`, `record`, `switch` expressions)
- **Сборка:** Apache Maven 3.9+
- **GUI:** Java Swing + кастомная высокочёткая отрисовка на `Graphics2D` (не требует внешних нативных библиотек для разных ОС)
- **JSON:** Jackson Databind (`2.22.1`)
- **Автотесты:** TestNG (`7.12.0`), Rest Assured (`6.3.0`), JSON Schema Validator (`6.3.0`)

```text
binance-chart-tracker-qa/
├── pom.xml
├── README.md
├── docs/
│   └── test-cases.md                              # Подробные ручные тест-кейсы
└── src/
    ├── main/
    │   ├── java/org/example/binance/
    │   │   ├── AppLauncher.java                   # Точка входа приложения
    │   │   ├── model/                             # Модели: Candle, Ticker24hr, SymbolInfo, Timeframe, ChartType, MarketSnapshot
    │   │   ├── client/                            # BinanceRestClient, BinanceWebSocketClient, BinanceJsonParser, BinanceApiException
    │   │   ├── service/                           # MarketDataService, SymbolValidator, MarketDataFormatter, AppConfig
    │   │   └── ui/                                # BinanceTheme, BinanceTrackerFrame, SearchStartPanel, MarketChartPanel, CandlestickChartCanvas
    │   └── resources/
    │       └── application.properties             # Базовые URL Binance API и таймауты
    └── test/
        ├── java/org/example/binance/
        │   ├── api/
        │   │   └── BinanceApiRestAssuredTest.java # Rest Assured + TestNG тесты реального API Binance
        │   ├── client/
        │   │   ├── BinanceJsonParserTest.java     # Тесты парсинга REST/WS JSON и ошибок
        │   │   └── BinanceRestClientErrorHandlingTest.java # Тесты 400/429/503/Timeout/Network на локальном HttpServer
        │   └── service/
        │       ├── SymbolValidatorTest.java       # Тесты нормализации и валидации тикеров
        │       └── MarketDataFormatterTest.java   # Тесты форматирования цен, %, объёмов и времени
        └── resources/
            ├── testng.xml                         # Конфигурация TestNG suite
            └── schemas/
                └── ticker24hr-schema.json         # JSON Schema для валидации /api/v3/ticker/24hr
```

---

## Архитектурные решения

1. **Чёткое разделение слоёв (`model` → `client` → `service` → `ui`):**
   - `client` отвечает исключительно за транспорт (HTTP / WebSocket) и парсинг JSON;
   - `service` инкапсулирует бизнес-логику (нормализация тикеров, оркестрация REST-снимка и WebSocket-потока с fallback-опросом);
   - `ui` работает строго в Swing EDT и получает события через интерфейс `MarketDataService.MarketUpdateListener`.
2. **Java Swing + кастомный `Graphics2D` вместо JavaFX:**
   - Встроен в JDK 23 без платформенно-зависимых нативных модулей JavaFX, что гарантирует стабильный запуск как через `mvn exec:java`, так и через fat JAR (`maven-shade-plugin`) на любой ОС.
3. **WebSocket + REST Polling Fallback:**
   - После первичной загрузки свечей и 24h тикера по REST API приложение открывает WebSocket (`@kline` + `@ticker`) для мгновенного обновления графика. При обрыве WebSocket автоматически активируется REST-поллинг каждые 3 секунды.

---

## Сборка и запуск приложения через Maven

Выполнять команды из корневой директории `binance-chart-tracker-qa`:

### 1. Компиляция проекта
```bash
mvn clean compile
```
*(Если в вашей среде локальный кэш Maven уже заполнен и доступ к Maven Central ограничен корпоративным прокси/SSL, используйте флаг `-o`: `mvn -o compile`.)*

### 2. Запуск GUI-приложения через `exec-maven-plugin`
```bash
mvn exec:java
```

### 3. Сборка исполняемого JAR (`maven-shade-plugin`) и запуск
```bash
mvn package -DskipTests
java -jar target/binance-chart-tracker-qa-1.0-SNAPSHOT.jar
```

---

## Запуск автотестов

### Запуск всего набора тестов (Unit + Error Handling + Live Binance API)
```bash
mvn test
```
Surefire автоматически запускает `src/test/resources/testng.xml`.

### Запуск с явным указанием TestNG XML или отдельных тестовых классов
```bash
# Только Rest Assured API тесты (требуется доступ к api.binance.com)
mvn test -Dtest=BinanceApiRestAssuredTest

# Только быстрые локальные юнит- и интеграционные тесты
mvn test -Dtest="SymbolValidatorTest,MarketDataFormatterTest,BinanceJsonParserTest,BinanceRestClientErrorHandlingTest"
```

---

## Тест-кейсы и известные ограничения

- Подробные тест-кейсы находятся в файле [`docs/test-cases.md`](docs/test-cases.md).
- **Ограничения публичного API Binance:**
  - Публичные эндпоинты (`api.binance.com`) имеют ограничение по весу запросов (**IP Rate Limits**: до ~6000 weight/мин для Spot REST API; `/api/v3/exchangeInfo` имеет повышенный вес, поэтому в приложении кешируется однократно за сессию).
  - При превышении лимитов Binance возвращает HTTP `429` (или `418` при повторных нарушениях), что обрабатывается клиентом как `BinanceApiException.ErrorType.RATE_LIMIT`.
  - В некоторых регионах или корпоративных сетях доступ к `api.binance.com` / `stream.binance.com:9443` может быть ограничен на уровне провайдера или TLS-прокси.
  - Приложение и автотесты автоматически подключают системное хранилище сертификатов `Windows-ROOT` через `SslContextProvider` (на случай локального TLS-сканирования антивирусом/прокси на Windows). Если при первой загрузке плагинов самим Maven возникает `PKIX path building failed`, задайте `MAVEN_OPTS="-Djavax.net.ssl.trustStoreType=Windows-ROOT -Djavax.net.ssl.trustStore=NONE"` или используйте `mvn -o` после кэширования зависимостей.
  - Интеграционные API-тесты (`BinanceApiRestAssuredTest`) обращаются к живому серверу Binance и требуют активного интернет-соединения.
