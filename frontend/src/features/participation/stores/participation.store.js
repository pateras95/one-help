import { ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { i18n } from '@/plugins/i18n'
import { useAuthStore } from '@/features/auth/stores/auth.store'
import {
  getUserParticipations,
  joinAction as joinActionRequest,
  cancelParticipation as cancelParticipationRequest
} from '../services/participation.service'
import { PARTICIPATION_STATUS } from '../utils/participationStatus'

/**
 * Owns the current volunteer's real participation history (MySQL is now the
 * source of truth — `onehelp.participations` localStorage is no longer read or
 * written anywhere). Reads the active user from the auth store rather than
 * duplicating it, and reloads automatically whenever that user changes (login,
 * logout, switching accounts) via the `watch` below — callers never need to call
 * `loadForCurrentUser` themselves except to retry after an error.
 */
export const useParticipationStore = defineStore('participation', () => {
  const authStore = useAuthStore()

  // Each entry is `{participation, action}` — `action` comes fully embedded from
  // the backend (`GET /participations/me`), so nothing here ever needs a second
  // per-row Action-detail fetch.
  const entries = ref([])
  const loading = ref(false)
  const error = ref(null)
  const isInitialized = ref(false)
  const participations = ref([])

  function syncParticipationsList() {
    participations.value = entries.value.map((entry) => entry.participation)
  }

  /** The current user's confirmed record for an action, else their most recent cancelled one, else null. */
  function getByActionId(actionId) {
    const records = participations.value.filter((record) => record.actionId === actionId)
    if (!records.length) return null
    const confirmed = records.find((record) => record.status === PARTICIPATION_STATUS.CONFIRMED)
    if (confirmed) return confirmed
    return [...records].sort((a, b) => new Date(b.joinedAt) - new Date(a.joinedAt))[0]
  }

  /** The real Action summary embedded for a given participation's action, if loaded. */
  function getActionById(actionId) {
    return entries.value.find((entry) => entry.action?.id === actionId)?.action ?? null
  }

  function isParticipating(actionId) {
    return getByActionId(actionId)?.status === PARTICIPATION_STATUS.CONFIRMED
  }

  async function loadForCurrentUser() {
    const userId = authStore.currentUser?.id
    if (!userId) {
      entries.value = []
      participations.value = []
      isInitialized.value = true
      return
    }

    loading.value = true
    error.value = null
    try {
      const result = await getUserParticipations(i18n.global.locale.value)
      // The active user may have changed while this request was in flight (e.g.
      // logout) — don't let a stale response repopulate state for a user who is
      // no longer signed in.
      if (authStore.currentUser?.id === userId) {
        entries.value = result
        syncParticipationsList()
      }
    } catch (err) {
      if (authStore.currentUser?.id === userId) {
        error.value = err.message
        entries.value = []
        participations.value = []
      }
    } finally {
      if (authStore.currentUser?.id === userId) {
        loading.value = false
      }
      isInitialized.value = true
    }
  }

  async function join(actionId) {
    const userId = authStore.currentUser?.id
    if (!userId) throw new Error('invalidRequest')

    loading.value = true
    error.value = null
    try {
      const record = await joinActionRequest(actionId)
      if (authStore.currentUser?.id === userId) {
        // Refetch rather than hand-splice the new row in — the backend is the
        // only place that knows the real registeredCount/action summary, and a
        // full reload keeps `entries` (and everything derived from it) exact.
        await loadForCurrentUser()
      }
      return record
    } catch (err) {
      if (authStore.currentUser?.id === userId) {
        error.value = err.message
      }
      throw err
    } finally {
      if (authStore.currentUser?.id === userId) {
        loading.value = false
      }
    }
  }

  async function cancel(actionId) {
    const userId = authStore.currentUser?.id
    if (!userId) throw new Error('invalidRequest')

    loading.value = true
    error.value = null
    try {
      const cancelled = await cancelParticipationRequest(actionId)
      if (authStore.currentUser?.id === userId) {
        await loadForCurrentUser()
      }
      return cancelled
    } catch (err) {
      if (authStore.currentUser?.id === userId) {
        error.value = err.message
      }
      throw err
    } finally {
      if (authStore.currentUser?.id === userId) {
        loading.value = false
      }
    }
  }

  /** Clears in-memory state (e.g. on logout). */
  function clear() {
    entries.value = []
    participations.value = []
    error.value = null
    isInitialized.value = false
  }

  watch(
    () => authStore.currentUser?.id,
    (userId) => {
      if (userId) {
        loadForCurrentUser()
      } else {
        clear()
      }
    },
    { immediate: true }
  )

  return {
    entries,
    participations,
    loading,
    error,
    isInitialized,
    getByActionId,
    getActionById,
    isParticipating,
    loadForCurrentUser,
    join,
    cancel,
    clear
  }
})
