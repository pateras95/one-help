<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/features/auth/stores/auth.store'
import { useInboxStore } from '../stores/inbox.store'

const { t, te, locale } = useI18n()
const router = useRouter()
const authStore = useAuthStore()
const inbox = useInboxStore()

const open = ref(false)

const ICONS = {
  ORGANIZATION_APPROVED: ['mdi-check-decagram', 'success'],
  ORGANIZATION_REJECTED: ['mdi-close-octagon-outline', 'error'],
  ORGANIZATION_SUSPENDED: ['mdi-pause-octagon-outline', 'warning'],
  ORGANIZATION_RESTORED: ['mdi-restore', 'success'],
  ACTION_APPROVED: ['mdi-check-circle-outline', 'success'],
  ACTION_REJECTED: ['mdi-close-circle-outline', 'error'],
  ACTION_HIDDEN: ['mdi-eye-off-outline', 'warning'],
  ACTION_RESTORED: ['mdi-eye-outline', 'success'],
  PARTICIPANT_JOINED: ['mdi-account-plus-outline', 'primary'],
  PARTICIPANT_CANCELLED: ['mdi-account-minus-outline', 'textSecondary']
}

const badge = computed(() => (inbox.unreadCount > 9 ? '9+' : inbox.unreadCount))

function iconOf(item) {
  return ICONS[item.type] ?? ['mdi-bell-outline', 'primary']
}

function textOf(item) {
  const key = `inbox.types.${item.type}`
  if (!te(key)) return item.type
  const params = { ...item.params }
  if (locale.value === 'en' && params.titleEn) params.title = params.titleEn
  if (locale.value === 'en' && params.nameEn) params.name = params.nameEn
  return t(key, params)
}

function ago(iso) {
  const seconds = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 1000))
  const rtf = new Intl.RelativeTimeFormat(locale.value === 'en' ? 'en' : 'el', { numeric: 'auto' })
  if (seconds < 60) return rtf.format(0, 'second')
  if (seconds < 3600) return rtf.format(-Math.round(seconds / 60), 'minute')
  if (seconds < 86400) return rtf.format(-Math.round(seconds / 3600), 'hour')
  return rtf.format(-Math.round(seconds / 86400), 'day')
}

async function onOpen(value) {
  if (value) await inbox.load()
}

async function openItem(item) {
  await inbox.markRead(item)
  open.value = false
  if (item.link) router.push(item.link)
}

watch(
  () => authStore.isAuthenticated,
  (signedIn) => (signedIn ? inbox.startPolling() : inbox.reset()),
  { immediate: false }
)
onMounted(() => {
  if (authStore.isAuthenticated) inbox.startPolling()
})
onBeforeUnmount(() => inbox.stopPolling())
</script>

<template>
  <VMenu v-if="authStore.isAuthenticated" v-model="open" :close-on-content-click="false" location="bottom end" @update:model-value="onOpen">
    <template #activator="{ props: menuProps }">
      <VBtn v-bind="menuProps" icon variant="text" size="small" :aria-label="t('inbox.title')">
        <VBadge :model-value="inbox.unreadCount > 0" :content="badge" color="secondary" floating>
          <VIcon icon="mdi-bell-outline" />
        </VBadge>
      </VBtn>
    </template>

    <VCard class="oh-inbox" min-width="320" max-width="380">
      <div class="oh-inbox__head">
        <span class="font-weight-bold">{{ t('inbox.title') }}</span>
        <VBtn v-if="inbox.unreadCount > 0" variant="text" size="small" @click="inbox.markAllRead()">
          {{ t('inbox.markAllRead') }}
        </VBtn>
      </div>
      <VDivider />
      <div v-if="inbox.loading && !inbox.items.length" class="oh-inbox__empty">{{ t('inbox.loading') }}</div>
      <div v-else-if="!inbox.items.length" class="oh-inbox__empty">
        <VIcon icon="mdi-bell-sleep-outline" size="28" aria-hidden="true" />
        <span>{{ t('inbox.empty') }}</span>
      </div>
      <VList v-else class="oh-inbox__list" density="comfortable" lines="three">
        <VListItem
          v-for="item in inbox.items"
          :key="item.id"
          :class="{ 'oh-inbox__item--unread': !item.readAt }"
          @click="openItem(item)"
        >
          <template #prepend>
            <VAvatar size="34" :color="iconOf(item)[1]" variant="tonal">
              <VIcon :icon="iconOf(item)[0]" size="18" aria-hidden="true" />
            </VAvatar>
          </template>
          <VListItemTitle class="oh-inbox__text">{{ textOf(item) }}</VListItemTitle>
          <VListItemSubtitle>{{ ago(item.createdAt) }}</VListItemSubtitle>
        </VListItem>
      </VList>
    </VCard>
  </VMenu>
</template>

<style scoped>
.oh-inbox__head { display: flex; align-items: center; justify-content: space-between; padding: 8px 8px 8px 16px; }
.oh-inbox__empty { display: flex; flex-direction: column; align-items: center; gap: 6px; padding: 28px 16px; color: rgb(var(--v-theme-textSecondary)); font-size: 0.9rem; }
.oh-inbox__list { max-height: 420px; overflow-y: auto; }
.oh-inbox__text { white-space: normal; font-size: 0.875rem; line-height: 1.35; }
.oh-inbox__item--unread { background: rgba(var(--v-theme-primary), 0.07); }
</style>
