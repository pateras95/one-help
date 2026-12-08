<script setup>
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import DefaultLayout from '@/layouts/DefaultLayout.vue'
import OHPageHeader from '@/components/common/OHPageHeader.vue'
import OHButton from '@/components/common/OHButton.vue'
import LoadingState from '@/components/feedback/LoadingState.vue'
import ErrorState from '@/components/feedback/ErrorState.vue'
import EmptyState from '@/components/feedback/EmptyState.vue'
import { useNotificationsStore } from '@/stores/notifications.store'
import { isPastDate } from '@/utils/date'
import { ROUTES } from '@/constants/routes'
import { useAttendanceStore } from '@/features/attendance/stores/attendance.store'
import { useParticipationStore } from '../stores/participation.store'
import { PARTICIPATION_STATUS } from '../utils/participationStatus'
import { participationErrorKey } from '../utils/participationErrors'
import MyActionCard from '../components/MyActionCard.vue'

const { t } = useI18n()
const participationStore = useParticipationStore()
const attendanceStore = useAttendanceStore()
const notificationsStore = useNotificationsStore()

const tab = ref('upcoming')
const cancelTarget = ref(null)

// The backend already embeds each participation's real Action summary
// (`GET /participations/me`) — no per-row Action-detail fetch is needed here,
// unlike the mock this replaced.
const entries = computed(() => participationStore.entries)

const upcoming = computed(() =>
  entries.value
    .filter(
      (entry) =>
        entry.participation.status === PARTICIPATION_STATUS.CONFIRMED &&
        (!entry.action || !isPastDate(entry.action.date))
    )
    .sort((a, b) => {
      if (!a.action) return 1
      if (!b.action) return -1
      return new Date(a.action.date) - new Date(b.action.date)
    })
)

const past = computed(() =>
  entries.value
    .filter(
      (entry) => entry.participation.status === PARTICIPATION_STATUS.CONFIRMED && entry.action && isPastDate(entry.action.date)
    )
    .sort((a, b) => new Date(b.action.date) - new Date(a.action.date))
)

const cancelled = computed(() =>
  entries.value
    .filter((entry) => entry.participation.status === PARTICIPATION_STATUS.CANCELLED)
    .sort(
      (a, b) =>
        new Date(b.participation.cancelledAt ?? b.participation.joinedAt) -
        new Date(a.participation.cancelledAt ?? a.participation.joinedAt)
    )
)

const isLoading = computed(() => !participationStore.isInitialized || participationStore.loading)

function requestCancel(entry) {
  cancelTarget.value = entry
}

async function confirmCancel() {
  if (!cancelTarget.value || participationStore.loading) return
  const { actionId } = cancelTarget.value.participation
  try {
    await participationStore.cancel(actionId)
    notificationsStore.notify(t('participation.notifications.cancelSuccess'), { type: 'success' })
  } catch (err) {
    notificationsStore.notify(t(participationErrorKey(err.message)), { type: 'error' })
  } finally {
    cancelTarget.value = null
  }
}
</script>

<template>
  <DefaultLayout>
    <OHPageHeader :title="t('participation.myActions.title')" :subtitle="t('participation.myActions.subtitle')">
      <template #actions>
        <OHButton variant="outlined" prepend-icon="mdi-history" :to="ROUTES.MY_HISTORY">
          {{ t('participation.history.title') }}
        </OHButton>
        <OHButton color="primary" prepend-icon="mdi-qrcode-scan" :to="ROUTES.CHECK_IN">
          {{ t('navigation.checkIn') }}
        </OHButton>
      </template>
    </OHPageHeader>

    <LoadingState v-if="isLoading" :label="t('participation.myActions.loading')" />

    <ErrorState
      v-else-if="participationStore.error"
      :title="t('participation.myActions.errorTitle')"
      :message="t('participation.myActions.errorMessage')"
      @retry="participationStore.loadForCurrentUser"
    />

    <template v-else>
      <VTabs v-model="tab" class="mb-4">
        <VTab value="upcoming">{{ t('participation.myActions.tabUpcoming') }} ({{ upcoming.length }})</VTab>
        <VTab value="past">{{ t('participation.myActions.tabPast') }} ({{ past.length }})</VTab>
        <VTab value="cancelled">{{ t('participation.myActions.tabCancelled') }} ({{ cancelled.length }})</VTab>
      </VTabs>

      <VWindow v-model="tab">
        <VWindowItem value="upcoming">
          <EmptyState
            v-if="upcoming.length === 0"
            :title="t('participation.myActions.emptyUpcomingTitle')"
            :message="t('participation.myActions.emptyUpcomingMessage')"
            icon="mdi-calendar-blank-outline"
          >
            <OHButton class="mt-4" color="primary" :to="ROUTES.ACTIONS">
              {{ t('participation.myActions.browseActions') }}
            </OHButton>
          </EmptyState>
          <VRow v-else>
            <VCol v-for="entry in upcoming" :key="entry.participation.id" cols="12" sm="6" md="4">
              <MyActionCard
                :participation="entry.participation"
                :action="entry.action"
                :attendance="attendanceStore.getByParticipationId(entry.participation.id)"
                cancellable
                @cancel="requestCancel(entry)"
              />
            </VCol>
          </VRow>
        </VWindowItem>

        <VWindowItem value="past">
          <EmptyState
            v-if="past.length === 0"
            :title="t('participation.myActions.emptyPastTitle')"
            :message="t('participation.myActions.emptyPastMessage')"
            icon="mdi-calendar-check-outline"
          />
          <VRow v-else>
            <VCol v-for="entry in past" :key="entry.participation.id" cols="12" sm="6" md="4">
              <MyActionCard
                :participation="entry.participation"
                :action="entry.action"
                :attendance="attendanceStore.getByParticipationId(entry.participation.id)"
              />
            </VCol>
          </VRow>
        </VWindowItem>

        <VWindowItem value="cancelled">
          <EmptyState
            v-if="cancelled.length === 0"
            :title="t('participation.myActions.emptyCancelledTitle')"
            :message="t('participation.myActions.emptyCancelledMessage')"
            icon="mdi-calendar-remove-outline"
          />
          <VRow v-else>
            <VCol v-for="entry in cancelled" :key="entry.participation.id" cols="12" sm="6" md="4">
              <MyActionCard :participation="entry.participation" :action="entry.action" />
            </VCol>
          </VRow>
        </VWindowItem>
      </VWindow>
    </template>

    <VDialog :model-value="Boolean(cancelTarget)" max-width="480" @update:model-value="cancelTarget = null">
      <VCard v-if="cancelTarget">
        <VCardTitle>{{ t('participation.cancelDialog.title') }}</VCardTitle>
        <VCardText>
          <p class="mb-0">
            {{ t('participation.cancelDialog.message', {
              title: cancelTarget.action?.title ?? t('participation.myActions.unknownAction')
            }) }}
          </p>
        </VCardText>
        <VCardActions>
          <VSpacer />
          <VBtn variant="text" :disabled="participationStore.loading" @click="cancelTarget = null">
            {{ t('participation.cancelDialog.cancel') }}
          </VBtn>
          <VBtn
            color="error"
            :loading="participationStore.loading"
            :disabled="participationStore.loading"
            @click="confirmCancel"
          >
            {{ t('participation.cancelDialog.confirm') }}
          </VBtn>
        </VCardActions>
      </VCard>
    </VDialog>
  </DefaultLayout>
</template>
