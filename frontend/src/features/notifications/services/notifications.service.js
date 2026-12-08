import { httpClient } from '@/services/http'

/** In-app notifications — GET/POST /notifications/** (the caller's own only). */
export async function getNotifications({ size = 15 } = {}) {
  const { data } = await httpClient.get(`/notifications/me?size=${size}`)
  return data.content
}

export async function getUnreadCount() {
  const { data } = await httpClient.get('/notifications/me/unread-count')
  return data.count
}

export async function markNotificationRead(id) {
  await httpClient.post(`/notifications/${id}/read`)
}

export async function markAllNotificationsRead() {
  await httpClient.post('/notifications/me/read-all')
}
