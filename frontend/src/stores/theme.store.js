import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { vuetify } from '@/plugins/vuetify'
import { THEME_STORAGE_KEY, THEME_MODES, DEFAULT_THEME_MODE } from '@/constants/theme'

function readStoredMode() {
  try {
    const stored = window.localStorage.getItem(THEME_STORAGE_KEY)
    return THEME_MODES.includes(stored) ? stored : DEFAULT_THEME_MODE
  } catch {
    return DEFAULT_THEME_MODE
  }
}

function systemPrefersDark() {
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false
}

/**
 * Owns light/dark/system theme selection. The resolved theme name is
 * pushed into Vuetify, and mirrored on <html data-theme> so plain CSS can
 * key off it too.
 */
export const useThemeStore = defineStore('theme', () => {
  const mode = ref(readStoredMode())
  const systemDark = ref(systemPrefersDark())

  const resolved = computed(() => {
    if (mode.value === 'system') return systemDark.value ? 'dark' : 'light'
    return mode.value
  })
  const isDark = computed(() => resolved.value === 'dark')

  function apply() {
    vuetify.theme.change(resolved.value)
    document.documentElement.dataset.theme = resolved.value
    document.documentElement.style.colorScheme = resolved.value
  }

  function setMode(next) {
    if (!THEME_MODES.includes(next)) return
    mode.value = next
    try {
      window.localStorage.setItem(THEME_STORAGE_KEY, next)
    } catch {
      // Persistence is a nicety, never a requirement.
    }
    apply()
  }

  function toggle() {
    setMode(isDark.value ? 'light' : 'dark')
  }

  function init() {
    const query = window.matchMedia?.('(prefers-color-scheme: dark)')
    query?.addEventListener('change', (event) => {
      systemDark.value = event.matches
      if (mode.value === 'system') apply()
    })
    apply()
  }

  return { mode, resolved, isDark, setMode, toggle, init }
})
