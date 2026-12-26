// The forecast is kept for 16 days (the most Open-Meteo gives), so the
// weather still shows when the internet is down. Back online: it refreshes.
export const CACHE = "yousufos.weather";
const near = (a, b) => Math.abs(a - b) < 0.05;

export function readCache(lat, lng) {
  try {
    const c = JSON.parse(localStorage.getItem(CACHE) || "null");
    return c && near(c.lat, lat) && near(c.lng, lng) ? c : null;
  } catch {
    return null;
  }
}

/** Weather for now from the saved forecast (null when it has run out). */
export function fromCache(c, now = new Date()) {
  if (!c?.hourly?.time) return null;
  // Hourly times are local to the place ("2026-11-16T18:00"); compare as local.
  const key = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
  const hourKey = `${key(now)}T${String(now.getHours()).padStart(2, "0")}:00`;
  const i = c.hourly.time.indexOf(hourKey);
  const di = c.daily.time.indexOf(key(now));
  if (i < 0 || di < 0) return null;
  return {
    temp: Math.round(c.hourly.temperature_2m[i]),
    code: c.hourly.weather_code[i],
    day: !!c.hourly.is_day[i],
    hi: Math.round(c.daily.temperature_2m_max[di]),
    lo: Math.round(c.daily.temperature_2m_min[di]),
    saved: true,
  };
}

export const LABELS = {
  0: "Clear sky", 1: "Mostly clear", 2: "Partly cloudy", 3: "Cloudy", 45: "Fog", 48: "Fog",
  51: "Drizzle", 53: "Drizzle", 55: "Drizzle", 61: "Rain", 63: "Rain", 65: "Heavy rain",
  71: "Snow", 73: "Snow", 75: "Snow", 80: "Showers", 81: "Showers", 82: "Heavy showers",
  95: "Thunderstorm", 96: "Thunderstorm", 99: "Thunderstorm",
};
