<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { MOBILE_NAVIGATION_ITEMS, AUTHENTICATED_MOBILE_NAVIGATION } from '@/constants/navigation'
import { useAuthStore } from '@/features/auth/stores/auth.store'

const route = useRoute()
const { t } = useI18n()
const authStore = useAuthStore()
const activeValue = computed(() => route.path)

/**
 * Logged-out users keep the standard four-item nav; authenticated users
 * get a role-specific set (still four items — see
 * `AUTHENTICATED_MOBILE_NAVIGATION`). Falls back to the logged-out set if
 * the current role has no defined set (shouldn't happen with today's
 * roles, but keeps this resilient rather than rendering nothing).
 */
const items = computed(() => {
  if (!authStore.isAuthenticated) return MOBILE_NAVIGATION_ITEMS
  return AUTHENTICATED_MOBILE_NAVIGATION[authStore.currentUser.role] ?? MOBILE_NAVIGATION_ITEMS
})
</script>

<template>
  <VBottomNavigation
    :model-value="activeValue"
    tag="nav"
    :aria-label="t('navigation.mobileLandmark')"
    color="primary"
    grow
    elevation="0"
    class="oh-bottom-nav oh-glass"
  >
    <VBtn
      v-for="item in items"
      :key="item.to"
      :value="item.to"
      :to="item.to"
    >
      <VIcon :icon="item.icon" aria-hidden="true" />
      <span>{{ t(item.mobileLabelKey ?? item.labelKey) }}</span>
    </VBtn>
  </VBottomNavigation>
</template>

<style scoped>
.oh-bottom-nav {
  padding-bottom: env(safe-area-inset-bottom);
  border-width: 1px 0 0 0;
  background: var(--oh-glass-bg) !important;
}

.oh-bottom-nav :deep(.v-btn) {
  border-radius: var(--oh-radius-md);
  color: rgb(var(--v-theme-textSecondary));
}

.oh-bottom-nav :deep(.v-btn--selected) {
  background: transparent;
  font-weight: 700;
  color: rgb(var(--v-theme-primary));
}

.oh-bottom-nav :deep(.v-btn--selected .v-btn__overlay) {
  display: none;
}

.oh-bottom-nav :deep(.v-btn--selected .v-icon) {
  background: rgba(var(--v-theme-primary), 0.14);
  border-radius: 999px;
  width: 56px;
  height: 30px;
}

@media (prefers-reduced-motion: reduce) {
  .oh-bottom-nav :deep(.v-btn) {
    transition: none;
  }
}
</style>
