import { httpClient, extractApiError } from '@/services/http'
import { normalizeApiActionSummary, normalizeApiActionDetails, categoryIdToApi } from '@/services/normalizeApiAction'

/**
 * Real backend calls (`GET /api/v1/actions`, `GET /api/v1/actions/{id}` —
 * docs/backend-discovery/api-actions.md, ADR-13). Every visibility rule (lifecycle,
 * moderation, organization approval) is enforced server-side via `v_public_actions` —
 * this file no longer filters anything client-side, unlike the mock it replaces.
 */

const CODE_MAP = {
  'action.notFound': 'notFound'
}

function toDomainError(axiosError) {
  const apiError = extractApiError(axiosError)
  const error = new Error(CODE_MAP[apiError.code] ?? apiError.code)
  error.code = apiError.code
  error.status = apiError.status
  return error
}

/**
 * Fetches actions matching the given filters.
 *
 * @param {Object} [filters]
 * @param {string} [filters.category] - Category id, or falsy for all.
 * @param {string} [filters.search] - Free-text query (title/location/municipality).
 * @param {'all'|'today'|'week'|'month'} [filters.datePreset]
 * @param {'soonest'|'newest'} [filters.sort]
 * @param {'el'|'en'} [filters.locale]
 * @returns {Promise<Array>}
 */
export async function getActions(filters = {}) {
  const { category, search, datePreset = 'all', sort = 'soonest', locale = 'el' } = filters

  const params = new URLSearchParams({ size: '100' })
  if (category) params.set('category', categoryIdToApi(category))
  if (search) params.set('search', search)
  if (datePreset && datePreset !== 'all') params.set('datePreset', datePreset)
  params.set('sort', sort === 'newest' ? 'createdAt,desc' : 'startAt,asc')

  try {
    const { data } = await httpClient.get(`/actions?${params.toString()}`)
    return data.content.map((action) => normalizeApiActionSummary(action, locale))
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * Fetches a single action by id. Resolves with `null` (not a rejection) when the id
 * doesn't exist, or exists but isn't publicly visible — both read as "not found" to a
 * public visitor (ADR-13's 404-not-403 policy).
 *
 * @param {string} id
 * @param {'el'|'en'} [locale]
 * @returns {Promise<Object|null>}
 */
export async function getActionById(id, locale = 'el') {
  try {
    const { data } = await httpClient.get(`/actions/${id}`)
    return normalizeApiActionDetails(data, locale)
  } catch (err) {
    const apiError = extractApiError(err)
    if (apiError.code === 'action.notFound') return null
    throw toDomainError(err)
  }
}
