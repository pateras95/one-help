<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { useDisplay } from 'vuetify'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { DESKTOP_NAVIGATION_ITEMS } from '@/constants/navigation'
import { ROUTES } from '@/constants/routes'
import { useAuthStore } from '@/features/auth/stores/auth.store'
import OHLogo from '@/components/common/OHLogo.vue'
import OHLanguageSwitcher from '@/components/common/OHLanguageSwitcher.vue'
import OHThemeToggle from '@/components/common/OHThemeToggle.vue'
import NotificationBell from '@/features/notifications/components/NotificationBell.vue'
import OHButton from '@/components/common/OHButton.vue'
import AccountMenu from '@/features/auth/components/AccountMenu.vue'

const { mobile } = useDisplay()
const { t } = useI18n()
const route = useRoute()
const authStore = useAuthStore()

// Purely presentational scroll-elevation — the header gains a soft
// shadow once the page has scrolled, instead of a flat border that
// never changes. No navigation behavior is affected.
const isElevated = ref(false)
function handleScroll() {
  isElevated.value = window.scrollY > 4
}
onMounted(() => window.addEventListener('scroll', handleScroll, { passive: true }))
onUnmounted(() => window.removeEventListener('scroll', handleScroll))
</script>

<template>
  <VAppBar
    color="transparent"
    elevation="0"
    height="68"
    class="oh-app-bar oh-glass"
    :class="{ 'oh-app-bar--elevated': isElevated }"
  >
    <div class="oh-container oh-app-bar__inner">
      <div class="oh-app-bar__brand">
        <OHLogo variant="horizontal" :size="30" />
      </div>

      <nav
        v-if="!mobile"
        :aria-label="t('navigation.desktopLandmark')"
        class="oh-app-bar__nav d-flex ga-1"
      >
        <VBtn
          v-for="item in DESKTOP_NAVIGATION_ITEMS"
          :key="item.to"
          :to="item.to"
          variant="text"
          class="oh-app-bar__nav-item"
          :class="{ 'oh-app-bar__nav-item--active': route.path === item.to }"
        >
          {{ t(item.labelKey) }}
        </VBtn>
      </nav>

      <div class="oh-app-bar__actions d-flex align-center ga-2">
        <template v-if="!mobile">
          <AccountMenu v-if="authStore.isAuthenticated" />
          <template v-else>
            <OHButton variant="text" :to="ROUTES.LOGIN">{{ t('navigation.login') }}</OHButton>
            <OHButton color="primary" variant="flat" class="oh-app-bar__cta" :to="ROUTES.REGISTER">
              {{ t('navigation.register') }}
            </OHButton>
          </template>
        </template>

        <AccountMenu v-else-if="authStore.isAuthenticated" compact />
        <VBtn
          v-else
          icon="mdi-login"
          variant="text"
          size="small"
          :to="ROUTES.LOGIN"
          :aria-label="t('navigation.login')"
        />

        <span class="oh-app-bar__divider" aria-hidden="true" />
        <NotificationBell />
        <OHThemeToggle />
        <OHLanguageSwitcher />
      </div>
    </div>
  </VAppBar>
</template>

<style scoped>
.oh-app-bar {
  border-width: 0 0 1px 0;
  transition: box-shadow var(--oh-transition-base), background var(--oh-transition-base);
}

.oh-app-bar--elevated {
  box-shadow: var(--oh-shadow-sm) !important;
}

.oh-app-bar :deep(.v-toolbar__content) {
  padding-inline: 0;
}

.oh-app-bar__inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 100%;
  gap: var(--oh-space-md);
}

.oh-app-bar__brand,
.oh-app-bar__actions {
  flex: 0 0 auto;
}

/* The nav sits in a soft pill track; the active item is a raised chip. */
.oh-app-bar__nav {
  flex: 0 1 auto;
  padding: 4px;
  border-radius: 999px;
  background: rgba(var(--v-theme-primary), 0.07);
  border: 1px solid rgba(var(--v-theme-primary), 0.1);
}

.oh-app-bar__divider {
  width: 1px;
  height: 22px;
  background: rgb(var(--v-theme-border));
  margin-inline: 2px;
}

.oh-app-bar__cta {
  box-shadow: var(--oh-shadow-glow);
}

.oh-app-bar__nav-item {
  font-weight: 500;
  color: rgb(var(--v-theme-textSecondary));
  min-width: 0;
  transition: color var(--oh-transition-fast), background var(--oh-transition-fast), box-shadow var(--oh-transition-fast);
}

.oh-app-bar__nav-item:hover {
  color: rgb(var(--v-theme-textPrimary));
}

.oh-app-bar__nav-item--active {
  color: rgb(var(--v-theme-primary));
  font-weight: 700;
  background: rgb(var(--v-theme-surface));
  box-shadow: var(--oh-shadow-sm);
}

@media (prefers-reduced-motion: reduce) {
  .oh-app-bar__nav-item,
  .oh-app-bar {
    transition: none;
  }
}
</style>
