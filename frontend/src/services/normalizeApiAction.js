/**
 * Backend Action enums are UPPER_SNAKE_CASE (`ActionCategory`, `ActionUrgency`,
 * `ActionDisplayStatus`, `ActionLifecycleStatus`, `ActionModerationStatus` — see
 * docs/backend-discovery/api-actions.md); the frontend's own constants
 * (`constants/actionCategories.js`, `organizerActionStatus.js`,
 * `actionModerationStatus.js`) use lowercase/camelCase ids. This is the single place
 * that mapping happens, in both directions, for every Action-reading feature (public
 * discovery, organizer, admin) — mirroring `normalizeApiOrganization.js`.
 */
function upperSnakeToCamel(value) {
  if (!value) return value
  return value.toLowerCase().replace(/_([a-z])/g, (_, letter) => letter.toUpperCase())
}

function camelToUpperSnake(value) {
  if (!value) return value
  return value.replace(/([A-Z])/g, '_$1').toUpperCase()
}

/**
 * Splits an ISO `Instant` (always UTC on the wire) into the `{ date, time }` strings
 * every existing component expects, rendered in the action's own `timezone` — never
 * the visitor's browser timezone, so an action's stated local time never silently
 * shifts for a visitor elsewhere (business-rules.md § Dates and time).
 *
 * @param {string} instantIso
 * @param {string} [timezone]
 * @returns {{date: string, time: string}}
 */
export function formatInstantInZone(instantIso, timezone) {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: timezone || 'UTC',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  }).formatToParts(new Date(instantIso))
  const byType = Object.fromEntries(parts.map((part) => [part.type, part.value]))
  return { date: `${byType.year}-${byType.month}-${byType.day}`, time: `${byType.hour}:${byType.minute}` }
}

function localizeText(text, lang) {
  if (!text) return ''
  return text[lang] ?? text.el ?? ''
}

function normalizeOrganizationSummary(summary, lang) {
  if (!summary) return null
  return {
    id: summary.id,
    name: localizeText(summary.name, lang),
    organizationType: upperSnakeToCamel(summary.organizationType)
  }
}

/**
 * Public-safe organization subset for Action Details' "About the organization"
 * section — resolved server-side from the live `organizations` table (never a
 * denormalized copy on the action, closing the mock's own drift risk).
 */
function normalizeOrganizationDetails(details, lang) {
  if (!details) return null
  return {
    id: details.id,
    name: localizeText(details.name, lang),
    organizationType: upperSnakeToCamel(details.organizationType),
    description: localizeText(details.description, lang),
    contactEmail: details.contactEmail,
    phone: details.phone ?? null,
    website: details.website ?? null,
    municipality: details.municipality ?? null
  }
}

/**
 * Maps an `ActionSummaryResponse` row onto the shape every existing list/map
 * component already expects (the mock's own `localizeAction` output).
 *
 * @param {Object} data
 * @param {'el'|'en'} lang
 * @returns {Object}
 */
function endTimeOf(data) {
  return data.endAt ? formatInstantInZone(data.endAt, data.timezone).time : null
}

export function normalizeApiActionSummary(data, lang) {
  const { date, time } = formatInstantInZone(data.startAt, data.timezone)
  return {
    id: data.id,
    categoryId: upperSnakeToCamel(data.category),
    organization: normalizeOrganizationSummary(data.organizationSummary, lang)?.name ?? '',
    title: localizeText(data.title, lang),
    description: localizeText(data.description, lang),
    locationName: localizeText(data.locationName, lang),
    municipality: localizeText(data.municipality, lang),
    latitude: data.latitude ?? null,
    longitude: data.longitude ?? null,
    date,
    startTime: time,
    endTime: endTimeOf(data),
    startAt: data.startAt,
    endAt: data.endAt ?? null,
    capacity: data.capacity,
    registeredCount: data.registeredCount,
    urgency: upperSnakeToCamel(data.urgency),
    status: upperSnakeToCamel(data.status)
  }
}

/**
 * Maps an `ActionDetailsResponse` onto the shape `ActionDetailsView` expects —
 * extends the summary shape with `requiredEquipment` and the full
 * `organizationDetails` subset.
 *
 * @param {Object} data
 * @param {'el'|'en'} lang
 * @returns {Object}
 */
export function normalizeApiActionDetails(data, lang) {
  const organizationDetails = normalizeOrganizationDetails(data.organizationDetails, lang)
  return {
    ...normalizeApiActionSummary(data, lang),
    // `ActionDetailsResponse` has no `organizationSummary` field (only the fuller
    // `organizationDetails`) — the summary mapping above resolves `organization` to
    // '' here, so it's re-derived from `organizationDetails` instead.
    organization: organizationDetails?.name ?? '',
    requiredEquipment: localizeText(data.requiredEquipment, lang) || [],
    organizationDetails
  }
}

/** @param {string} categoryId */
export function categoryIdToApi(categoryId) {
  return camelToUpperSnake(categoryId)
}

/**
 * The inverse of `formatInstantInZone` — converts a `date`/`startTime` pair, entered
 * as wall-clock local time in `timezone`, into the UTC ISO `Instant` the backend
 * stores (business-rules.md § Dates and time: UTC storage, no auto-shifting). Never
 * uses the browser's own timezone — two organizers in different timezones entering
 * "10:00" for an Athens action must both produce the same UTC instant.
 *
 * @param {string} date - `YYYY-MM-DD`
 * @param {string} time - `HH:mm`
 * @param {string} timezone - IANA zone, e.g. `Europe/Athens`
 * @returns {string} ISO `Instant`
 */
export function zonedTimeToUtcIso(date, time, timezone) {
  const asUtc = new Date(`${date}T${time}:00Z`)
  const tzRead = new Date(asUtc.toLocaleString('en-US', { timeZone: timezone }))
  const utcRead = new Date(asUtc.toLocaleString('en-US', { timeZone: 'UTC' }))
  return new Date(asUtc.getTime() - (tzRead.getTime() - utcRead.getTime())).toISOString()
}

/** `ActionLifecycleStatus` <-> `organizerActionStatus.js`'s lowercase ids. */
export function apiLifecycleToOrganizerStatus(lifecycleStatus) {
  return upperSnakeToCamel(lifecycleStatus)
}

export function organizerStatusToApiLifecycle(status) {
  return camelToUpperSnake(status)
}

/** `ActionModerationStatus` <-> `actionModerationStatus.js`'s camelCase ids. */
export function apiModerationToId(moderationStatus) {
  return upperSnakeToCamel(moderationStatus)
}

export function moderationIdToApi(id) {
  return camelToUpperSnake(id)
}

/**
 * Maps an `OrganizerActionResponse` onto the shape organizer views already expect —
 * raw bilingual `{el, en}` fields (not pre-localized, unlike the public feature) so a
 * locale switch never needs a refetch, matching the mock's own organizer record shape.
 *
 * @param {Object} data
 * @returns {Object}
 */
export function normalizeApiOrganizerAction(data) {
  const { date, time } = formatInstantInZone(data.startAt, data.timezone)
  return {
    id: data.id,
    categoryId: upperSnakeToCamel(data.category),
    title: data.title,
    description: data.description,
    locationName: data.locationName,
    municipality: data.municipality,
    latitude: data.latitude ?? null,
    longitude: data.longitude ?? null,
    date,
    startTime: time,
    endTime: endTimeOf(data),
    capacity: data.capacity,
    registeredCount: data.registeredCount,
    urgency: upperSnakeToCamel(data.urgency),
    requiredEquipment: data.requiredEquipment,
    organizerStatus: apiLifecycleToOrganizerStatus(data.lifecycleStatus),
    moderationStatus: apiModerationToId(data.moderationStatus),
    moderationReason: data.moderationReason,
    // Redundant for the organizer's own view (they know their own org/identity) but
    // needed by the admin actions list, which reuses this same normalizer across
    // every organization's actions. `organizer` already comes fully resolved from
    // the real backend (`OrganizerActionResponse.organizer`, a `UserSummaryResponse`)
    // — the admin actions list used to re-resolve this itself via a mocked
    // `getAllUsers()` lookup; that seam is now closed.
    organizationId: data.organizationSummary?.id ?? null,
    organizationName: data.organizationSummary?.name ?? null,
    organizerId: data.organizer?.id ?? null,
    organizerFirstName: data.organizer?.firstName ?? null,
    organizerLastName: data.organizer?.lastName ?? null,
    organizerEmail: data.organizer?.email ?? null,
    version: data.version
  }
}

/**
 * Builds an `ActionCreateRequest`/`ActionUpdateRequest` body from
 * `OrganizerActionForm.vue`'s emitted payload. `municipality` arrives as a single
 * string (the form has no separate el/en municipality fields) and is duplicated into
 * both slots — the same accepted simplification `toApiOrganizationRequest` already
 * uses for organization name/description (ADR-9).
 *
 * @param {Object} payload
 * @param {string} [timezone]
 * @returns {Object}
 */
export function toApiActionRequest(payload, timezone = 'Europe/Athens') {
  const municipality =
    typeof payload.municipality === 'string'
      ? { el: payload.municipality.trim(), en: payload.municipality.trim() }
      : { el: payload.municipality.el.trim(), en: payload.municipality.en.trim() }
  const request = {
    category: categoryIdToApi(payload.categoryId),
    title: { el: payload.title.el.trim(), en: payload.title.en.trim() },
    description: { el: payload.description.el.trim(), en: payload.description.en.trim() },
    locationName: { el: payload.locationName.el.trim(), en: payload.locationName.en.trim() },
    municipality,
    latitude: payload.latitude ?? null,
    longitude: payload.longitude ?? null,
    startAt: zonedTimeToUtcIso(payload.date, payload.startTime, timezone),
    endAt: payload.endTime ? zonedTimeToUtcIso(payload.date, payload.endTime, timezone) : null,
    timezone,
    capacity: payload.capacity,
    urgency: camelToUpperSnake(payload.urgency),
    requiredEquipment: {
      el: payload.requiredEquipment.el.filter(Boolean),
      en: payload.requiredEquipment.en.filter(Boolean)
    }
  }
  if (payload.organizerStatus) {
    request.lifecycleStatus = organizerStatusToApiLifecycle(payload.organizerStatus)
  }
  return request
}
