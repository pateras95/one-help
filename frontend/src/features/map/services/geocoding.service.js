/**
 * Address search / reverse geocoding for the organizer's action form,
 * backed by OpenStreetMap's public Nominatim service (the same provider
 * as the map tiles). It is only called on an explicit user action (a
 * search submit, a map click, "use my location"), never per keystroke —
 * Nominatim's usage policy allows ~1 request/second and forbids
 * autocomplete-style traffic. For production traffic, point
 * `VITE_GEOCODER_URL` at a managed or self-hosted Nominatim instance.
 */
const BASE_URL = (import.meta.env.VITE_GEOCODER_URL || 'https://nominatim.openstreetmap.org').replace(/\/$/, '')
const COUNTRY_CODES = import.meta.env.VITE_GEOCODER_COUNTRIES || 'gr'

async function request(path, params, signal) {
  const query = new URLSearchParams({ format: 'jsonv2', addressdetails: '1', ...params })
  const response = await fetch(`${BASE_URL}${path}?${query}`, { signal, headers: { Accept: 'application/json' } })
  if (!response.ok) throw new Error('geocoding.failed')
  return response.json()
}

function municipalityOf(address = {}) {
  return (
    address.city ||
    address.town ||
    address.village ||
    address.municipality ||
    address.city_district ||
    address.suburb ||
    address.county ||
    ''
  )
}

function placeNameOf(item) {
  const address = item.address ?? {}
  const street = [address.road, address.house_number].filter(Boolean).join(' ')
  return item.name || street || String(item.display_name ?? '').split(',').slice(0, 2).join(',').trim()
}

function normalize(item) {
  return {
    lat: Number(item.lat),
    lng: Number(item.lon),
    name: placeNameOf(item),
    municipality: municipalityOf(item.address),
    label: item.display_name
  }
}

/** Free-text address/place search → up to 5 candidates. */
export async function searchPlaces(text, lang, signal) {
  const items = await request(
    '/search',
    { q: text, limit: '5', countrycodes: COUNTRY_CODES, 'accept-language': `${lang},el,en` },
    signal
  )
  return items.map(normalize).filter((place) => Number.isFinite(place.lat) && Number.isFinite(place.lng))
}

/** Coordinates → place name + municipality in one language. */
export async function reversePlace(lat, lng, lang, signal) {
  const item = await request('/reverse', { lat: String(lat), lon: String(lng), zoom: '18', 'accept-language': lang }, signal)
  if (!item || item.error) return null
  return normalize(item)
}

/** Both site languages at once, so name/municipality fields can be filled for el and en. */
export async function reverseBilingual(lat, lng, signal) {
  const [el, en] = await Promise.all([reversePlace(lat, lng, 'el', signal), reversePlace(lat, lng, 'en', signal)])
  if (!el && !en) return null
  return { el: el ?? en, en: en ?? el }
}
