const MAX_HOURS_PER_ACTION = 16

/**
 * Volunteer hours for one attendance record. Counted from check-in until
 * check-out, or — when the organizer never checked the volunteer out —
 * until the action's scheduled end. `null` means "unknown" (no check-out
 * and no end time), which callers must not count as zero hours silently.
 */
export function attendedHours(record, action) {
  if (!record?.checkedInAt) return 0
  const start = new Date(record.checkedInAt).getTime()
  const end = record.checkedOutAt
    ? new Date(record.checkedOutAt).getTime()
    : action?.endAt
      ? new Date(action.endAt).getTime()
      : null
  if (end == null) return null
  const hours = (end - start) / 3_600_000
  return hours <= 0 ? 0 : Math.min(hours, MAX_HOURS_PER_ACTION)
}

export function formatHours(hours, locale = 'el') {
  if (hours == null) return '—'
  return new Intl.NumberFormat(locale === 'en' ? 'en-GB' : 'el-GR', { maximumFractionDigits: 1 }).format(hours)
}
