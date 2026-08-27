/**
 * Backend `AttendanceStatus` (`CHECKED_IN`/`CHECKED_OUT`) <-> this feature's own
 * camelCase ids (`attendanceStatus.js`'s `ATTENDANCE_STATUS`, unchanged since the mock
 * phase so every existing component keeps working unmodified). `CheckInMethod`
 * (`QR`/`MANUAL`) is a single word once lowercased, so a plain `.toLowerCase()` is
 * enough there — no underscore to split.
 */
function upperSnakeToCamel(value) {
  if (!value) return value
  return value.toLowerCase().replace(/_([a-z])/g, (_, letter) => letter.toUpperCase())
}

/**
 * Maps an `AttendanceResponse` onto the shape the mock's own records used —
 * `{id, participationId, actionId, userId, status, checkedInAt, checkedOutAt,
 * checkInMethod, recordedByOrganizerId}`. `recordedByOrganizerId` is `null` on the
 * checked-in volunteer's own view (the backend already omits it there — see
 * `AttendanceMapper`), never a frontend-side redaction.
 *
 * @param {Object|null} data
 * @returns {Object|null}
 */
export function normalizeApiAttendance(data) {
  if (!data) return null
  return {
    id: data.id,
    participationId: data.participationId,
    actionId: data.actionId,
    userId: data.userId,
    status: upperSnakeToCamel(data.status),
    checkedInAt: data.checkedInAt,
    checkedOutAt: data.checkedOutAt,
    checkInMethod: data.checkInMethod ? data.checkInMethod.toLowerCase() : data.checkInMethod,
    recordedByOrganizerId: data.recordedByOrganizerId ?? null
  }
}
