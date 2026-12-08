import { httpClient, extractApiError } from '@/services/http'
import { ADMIN_ERROR } from '../utils/adminErrors'

/**
 * Reports are backed by the real API:
 *   POST  /actions/{id}/reports          (volunteer files a report)
 *   GET   /admin/reports                  (administrator list)
 *   PATCH /admin/reports/{id}/status      (administrator changes status)
 */
const CODE_MAP = {
  'report.actionNotFound': ADMIN_ERROR.NOT_FOUND,
  'report.notFound': ADMIN_ERROR.NOT_FOUND,
  'report.cannotReportOwnAction': ADMIN_ERROR.CANNOT_REPORT_OWN_ACTION,
  'report.duplicateOpenReport': ADMIN_ERROR.DUPLICATE_OPEN_REPORT,
  'report.invalidTransition': ADMIN_ERROR.INVALID_TRANSITION
}

function toDomainError(axiosError) {
  const apiError = extractApiError(axiosError)
  const error = new Error(CODE_MAP[apiError.code] ?? apiError.code)
  error.code = apiError.code
  error.status = apiError.status
  return error
}

function upperSnakeToCamel(value) {
  return value ? value.toLowerCase().replace(/_([a-z])/g, (_, c) => c.toUpperCase()) : value
}

function normalizeReport(data) {
  return {
    id: data.id,
    actionId: data.actionId,
    actionTitle: { el: data.actionTitleEl ?? '', en: data.actionTitleEn ?? '' },
    reporterUserId: data.reporterUserId,
    reporterName: data.reporterName ?? '',
    reason: upperSnakeToCamel(data.reason),
    description: data.description ?? null,
    status: data.status.toLowerCase(),
    resolvedBy: data.resolvedBy ?? null,
    resolvedAt: data.resolvedAt ?? null,
    resolutionNote: data.resolutionNote ?? null,
    createdAt: data.createdAt
  }
}

function reasonToApi(reason) {
  return reason.replace(/([A-Z])/g, '_$1').toUpperCase()
}

export async function createReport(_reporterUserId, actionId, reason, description = '') {
  try {
    const { data } = await httpClient.post(`/actions/${actionId}/reports`, {
      reason: reasonToApi(reason),
      description: description?.trim() || null
    })
    return normalizeReport(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

export async function getReports() {
  try {
    const { data } = await httpClient.get('/admin/reports?size=100')
    return data.content.map(normalizeReport)
  } catch (err) {
    throw toDomainError(err)
  }
}

export async function updateReportStatus(_adminUserId, reportId, nextStatus, note = '') {
  try {
    const { data } = await httpClient.patch(`/admin/reports/${reportId}/status`, {
      status: nextStatus.toUpperCase(),
      note: note?.trim() || null
    })
    return normalizeReport(data)
  } catch (err) {
    throw toDomainError(err)
  }
}
