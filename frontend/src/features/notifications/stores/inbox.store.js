import { ref } from 'vue'
import { defineStore } from 'pinia'
import {
  getNotifications,
  getUnreadCount,
  markNotificationRead,
  markAllNotificationsRead
} from '../services/notifications.service'

const POLL_INTERVAL_MS = 60_000

/**
 * The signed-in user's notification inbox. (`notifications.store.js` is the
 * separate, unrelated snackbar queue.) Polls the unread count while the tab
 * is visible — simple and robust; swap for SSE/WebSocket later if needed.
 */
export const useInboxStore = defineStore('inbox', () => {
  const items = ref([])
  const unreadCount = ref(0)
  const loading = ref(false)
  let timer = null

  async function refreshCount() {
    try {
      unreadCount.value = await getUnreadCount()
    } catch {
      // A failed poll must never disturb the page — try again next tick.
    }
  }

  async function load() {
    loading.value = true
    try {
      items.value = await getNotifications()
      unreadCount.value = items.value.filter((item) => !item.readAt).length || (await getUnreadCount())
    } catch {
      items.value = []
    } finally {
      loading.value = false
    }
  }

  async function markRead(item) {
    if (item.readAt) return
    item.readAt = new Date().toISOString()
    unreadCount.value = Math.max(0, unreadCount.value - 1)
    try {
      await markNotificationRead(item.id)
    } catch {
      /* best effort */
    }
  }

  async function markAllRead() {
    const now = new Date().toISOString()
    items.value.forEach((item) => {
      if (!item.readAt) item.readAt = now
    })
    unreadCount.value = 0
    try {
      await markAllNotificationsRead()
    } catch {
      /* best effort */
    }
  }

  function startPolling() {
    stopPolling()
    refreshCount()
    timer = setInterval(() => {
      if (document.visibilityState === 'visible') refreshCount()
    }, POLL_INTERVAL_MS)
  }

  function stopPolling() {
    if (timer) clearInterval(timer)
    timer = null
  }

  function reset() {
    stopPolling()
    items.value = []
    unreadCount.value = 0
  }

  return { items, unreadCount, loading, load, refreshCount, markRead, markAllRead, startPolling, stopPolling, reset }
})
