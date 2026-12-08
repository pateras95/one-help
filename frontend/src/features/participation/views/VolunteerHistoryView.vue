<script setup>
import { computed, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import DefaultLayout from '@/layouts/DefaultLayout.vue'
import OHPageHeader from '@/components/common/OHPageHeader.vue'
import OHCard from '@/components/common/OHCard.vue'
import OHButton from '@/components/common/OHButton.vue'
import SignalMetricCard from '@/components/common/SignalMetricCard.vue'
import LoadingState from '@/components/feedback/LoadingState.vue'
import EmptyState from '@/components/feedback/EmptyState.vue'
import { useAuthStore } from '@/features/auth/stores/auth.store'
import { useAttendanceStore } from '@/features/attendance/stores/attendance.store'
import { attendedHours, formatHours } from '@/features/attendance/utils/volunteerHours'
import { ATTENDANCE_STATUS } from '@/features/attendance/utils/attendanceStatus'
import { ROUTES, actionDetailsPath } from '@/constants/routes'
import { useParticipationStore } from '../stores/participation.store'

const { t, locale } = useI18n()
const authStore = useAuthStore()
const participationStore = useParticipationStore()
const attendanceStore = useAttendanceStore()

onMounted(() => {
  participationStore.loadForCurrentUser()
  attendanceStore.loadUserAttendance()
})

const isLoading = computed(
  () => !participationStore.isInitialized || participationStore.loading || attendanceStore.userAttendanceLoading
)

const dateFormatter = computed(
  () => new Intl.DateTimeFormat(locale.value === 'en' ? 'en-GB' : 'el-GR', { day: 'numeric', month: 'long', year: 'numeric' })
)

// One row per attended action (a check-in record exists), newest first.
const rows = computed(() => {
  const byParticipation = new Map(participationStore.entries.map((entry) => [entry.participation.id, entry]))
  return attendanceStore.userAttendance
    .filter((record) => record.status === ATTENDANCE_STATUS.CHECKED_IN || record.status === ATTENDANCE_STATUS.CHECKED_OUT)
    .map((record) => {
      const entry = byParticipation.get(record.participationId)
      const action = entry?.action ?? null
      return { record, action, hours: attendedHours(record, action) }
    })
    .filter((row) => row.action)
    .sort((a, b) => new Date(b.record.checkedInAt) - new Date(a.record.checkedInAt))
})

const totalHours = computed(() => rows.value.reduce((sum, row) => sum + (row.hours ?? 0), 0))
const hasUnknownHours = computed(() => rows.value.some((row) => row.hours == null))
const organizationCount = computed(() => new Set(rows.value.map((row) => row.action.organization)).size)
const fullName = computed(() => `${authStore.currentUser?.firstName ?? ''} ${authStore.currentUser?.lastName ?? ''}`.trim())
const issuedOn = computed(() => dateFormatter.value.format(new Date()))

function dateOf(row) {
  return dateFormatter.value.format(new Date(row.record.checkedInAt))
}

function printCertificate() {
  window.print()
}
</script>

<template>
  <DefaultLayout>
    <OHPageHeader :title="t('participation.history.title')" :subtitle="t('participation.history.subtitle')">
      <template #actions>
        <OHButton variant="outlined" prepend-icon="mdi-format-list-checks" :to="ROUTES.MY_ACTIONS">
          {{ t('navigation.myActions') }}
        </OHButton>
        <OHButton color="primary" prepend-icon="mdi-certificate-outline" :disabled="!rows.length" @click="printCertificate">
          {{ t('participation.history.certificate') }}
        </OHButton>
      </template>
    </OHPageHeader>

    <LoadingState v-if="isLoading" :label="t('participation.myActions.loading')" />

    <EmptyState
      v-else-if="!rows.length"
      :title="t('participation.history.emptyTitle')"
      :message="t('participation.history.emptyMessage')"
      icon="mdi-hand-heart-outline"
    >
      <OHButton class="mt-4" color="primary" :to="ROUTES.ACTIONS">{{ t('navigation.actions') }}</OHButton>
    </EmptyState>

    <template v-else>
      <div class="oh-history-stats">
        <SignalMetricCard :value="formatHours(totalHours, locale)" :label="t('participation.history.hours')" icon="mdi-clock-check-outline" color="primary" />
        <SignalMetricCard :value="rows.length" :label="t('participation.history.actions')" icon="mdi-hand-heart-outline" color="success" />
        <SignalMetricCard :value="organizationCount" :label="t('participation.history.organizations')" icon="mdi-domain" color="secondary" />
      </div>
      <p v-if="hasUnknownHours" class="text-caption text-textSecondary mt-2 mb-0">{{ t('participation.history.unknownHoursNote') }}</p>

      <OHCard class="oh-history-list mt-4">
        <ul role="list">
          <li v-for="row in rows" :key="row.record.id" class="oh-history-row">
            <div class="oh-history-row__main">
              <RouterLink :to="actionDetailsPath(row.action.id)" class="oh-history-row__title">{{ row.action.title }}</RouterLink>
              <span class="oh-history-row__meta">{{ row.action.organization }} · {{ dateOf(row) }}</span>
            </div>
            <span class="oh-history-row__hours">{{ formatHours(row.hours, locale) }} <small>{{ t('participation.history.hoursShort') }}</small></span>
          </li>
        </ul>
      </OHCard>
    </template>

    <!-- Printed only: a plain, single-page volunteering certificate. -->
    <section class="oh-print-only oh-certificate" aria-hidden="true">
      <p class="oh-certificate__brand">OneHelp</p>
      <h1>{{ t('participation.history.certificateTitle') }}</h1>
      <p class="oh-certificate__lead">{{ t('participation.history.certificateText', { name: fullName }) }}</p>
      <p class="oh-certificate__total">
        {{ formatHours(totalHours, locale) }} {{ t('participation.history.hoursLong') }} · {{ rows.length }} {{ t('participation.history.actions') }}
      </p>
      <table>
        <thead>
          <tr>
            <th>{{ t('participation.history.colAction') }}</th>
            <th>{{ t('participation.history.colOrganization') }}</th>
            <th>{{ t('participation.history.colDate') }}</th>
            <th>{{ t('participation.history.hoursShort') }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.record.id">
            <td>{{ row.action.title }}</td>
            <td>{{ row.action.organization }}</td>
            <td>{{ dateOf(row) }}</td>
            <td>{{ formatHours(row.hours, locale) }}</td>
          </tr>
        </tbody>
      </table>
      <p class="oh-certificate__foot">{{ t('participation.history.issuedOn', { date: issuedOn }) }}</p>
    </section>
  </DefaultLayout>
</template>

<style scoped>
.oh-history-stats { display: grid; grid-template-columns: 1fr; gap: var(--oh-space-md); }
@media (min-width: 640px) { .oh-history-stats { grid-template-columns: repeat(3, 1fr); } }

.oh-history-list ul { list-style: none; margin: 0; padding: 0; }
.oh-history-row { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; }
.oh-history-row + .oh-history-row { border-top: 1px solid rgb(var(--v-theme-border)); }
.oh-history-row__main { display: flex; flex-direction: column; min-width: 0; }
.oh-history-row__title { font-weight: 600; color: rgb(var(--v-theme-textPrimary)); text-decoration: none; }
.oh-history-row__title:hover { text-decoration: underline; }
.oh-history-row__meta { font-size: 0.85rem; color: rgb(var(--v-theme-textSecondary)); }
.oh-history-row__hours { font-weight: 700; font-size: 1.05rem; white-space: nowrap; }
.oh-history-row__hours small { font-weight: 500; color: rgb(var(--v-theme-textSecondary)); }

.oh-certificate h1 { font-size: 1.8rem; margin: 8px 0 16px; }
.oh-certificate__brand { font-weight: 800; letter-spacing: -0.02em; font-size: 1.2rem; margin: 0; }
.oh-certificate__lead { font-size: 1.05rem; margin: 0 0 8px; }
.oh-certificate__total { font-size: 1.2rem; font-weight: 700; margin: 0 0 20px; }
.oh-certificate table { width: 100%; border-collapse: collapse; font-size: 0.95rem; }
.oh-certificate th, .oh-certificate td { text-align: left; padding: 6px 8px; border-bottom: 1px solid #ccc; }
.oh-certificate__foot { margin-top: 28px; color: #555; font-size: 0.9rem; }
</style>
