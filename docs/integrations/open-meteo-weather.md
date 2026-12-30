# Open-Meteo Weather Integration

GlassCanvas uses the **Open-Meteo Forecast API** (`https://api.open-meteo.com/v1/forecast`) for live current weather and 5-day forecasts with **zero API key required**.

## Endpoint & Query Contract

```text
GET https://api.open-meteo.com/v1/forecast
  ?latitude={lat}
  &longitude={lon}
  &current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,is_day,wind_speed_10m
  &daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max
  &temperature_unit={fahrenheit|celsius}
  &wind_speed_unit={mph|kmh}
  &timezone=auto
  &forecast_days=5
```

## Caching, Rate-Limit & Failure Handling

- **Refresh Cadence:** Minimum 30-minute cache TTL so live wallpaper redraws never hit the network. The last forecast is saved in the app's no-backup folder and shown after a restart.
- **Recovery:** A failed fetch is retried after 1 minute, doubling up to 15 minutes, and at once when the connection returns (`WeatherSync`). A rate-limit backoff is always waited out.
- **Timeouts:** Connect timeout `8s`, read timeout `10s`.
- **Error Handling:**
  - `429 Too Many Requests` / `503 Service Unavailable`: Preserve last cached weather snapshot, attach exponential backoff (`15m -> 30m -> 60m`), and show subtle stale indicator only if cache is `> 6h` old.
  - Malformed JSON or missing fields: Caught via `runCatching` + `Json { ignoreUnknownKeys = true; coerceInputValues = true }`; falls back to cached data or `"--"` placeholder.
  - Location unavailable/denied: Supports manual city/coordinates entry in the Clock & Weather module popup (geocoded via `https://geocoding-api.open-meteo.com/v1/search?name={query}&count=5`).
