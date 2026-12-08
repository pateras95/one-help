import { httpClient, extractApiError } from '@/services/http'

/** Administrator activity log — GET /admin/activity (newest first). */
function upperSnakeToCamel(value) {
  return value ? value.toLowerCase().replace(/_([a-z])/g, (_, c) => c.toUpperCase()) : value
}

function normalizeEntry(data) {
  return {
    id: data.id,
    adminUserId: data.adminUserId,
    adminName: data.adminName ?? '',
    actionType: upperSnakeToCamel(data.actionType),
    targetType: data.targetType.toLowerCase(),
    targetId: data.targetId,
    metadata: data.metadata ?? {},
    timestamp: data.timestamp
  }
}

export async function getActivityLog({ limit = 50 } = {}) {
  try {
    const { data } = await httpClient.get(`/admin/activity?size=${limit}`)
    return data.content.map(normalizeEntry)
  } catch (err) {
    const error = new Error(extractApiError(err).code)
    error.status = extractApiError(err).status
    throw error
  }
}
