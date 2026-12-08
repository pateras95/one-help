<script setup>
import { onBeforeUnmount, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { searchPlaces, reverseBilingual } from '@/features/map/services/geocoding.service'
import OHButton from '@/components/common/OHButton.vue'
import { ACTION_CATEGORIES, isValidCategoryId } from '@/constants/actionCategories'
import { isPastDate } from '@/utils/date'
import LocationPickerMap from '@/features/map/components/LocationPickerMap.vue'
import { ORGANIZER_ACTION_STATUS } from '../utils/organizerActionStatus'

const TIME_PATTERN = /^([01]\d|2[0-3]):([0-5]\d)$/
const URGENCY_LEVELS = ['normal', 'high', 'urgent']

const props = defineProps({
  // Present in edit mode, preloads the form. `null` in create mode.
  initialAction: {
    type: Object,
    default: null
  },
  // Confirmed participants the action already has — capacity can never
  // be set below this. Always 0 in create mode.
  minCapacity: {
    type: Number,
    default: 0
  },
  submitting: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['submit'])

const { t, locale } = useI18n()

const titleEl = ref('')
const titleEn = ref('')
const descriptionEl = ref('')
const descriptionEn = ref('')
const categoryId = ref('')
const date = ref('')
const startTime = ref('')
const endTime = ref('')
const locationNameEl = ref('')
const locationNameEn = ref('')
const municipalityEl = ref('')
const municipalityEn = ref('')
// Numeric or null (never a string) — set only by the map picker or
// `clearLocation()`, never typed directly, so both are always in sync.
const latitude = ref(null)
const longitude = ref(null)
const capacity = ref(20)
const urgency = ref('normal')
const equipmentEl = ref('')
const equipmentEn = ref('')
const organizerStatus = ref(ORGANIZER_ACTION_STATUS.DRAFT)

const fieldErrors = ref({})

function loadFromAction(action) {
  if (!action) return
  titleEl.value = action.title.el
  titleEn.value = action.title.en
  descriptionEl.value = action.description.el
  descriptionEn.value = action.description.en
  categoryId.value = action.categoryId
  date.value = action.date
  startTime.value = action.startTime
  endTime.value = action.endTime ?? ''
  locationNameEl.value = action.locationName.el
  locationNameEn.value = action.locationName.en
  municipalityEl.value = action.municipality.el
  municipalityEn.value = action.municipality.en
  latitude.value = action.latitude ?? null
  longitude.value = action.longitude ?? null
  capacity.value = action.capacity
  urgency.value = action.urgency
  equipmentEl.value = action.requiredEquipment.el.join(', ')
  equipmentEn.value = action.requiredEquipment.en.join(', ')
}

watch(() => props.initialAction, loadFromAction, { immediate: true })

// --- Location: search, map pick and "use my location" all end up here ---
const searchText = ref('')
const searchResults = ref([])
const searching = ref(false)
const searchMessage = ref('')
const locating = ref(false)
const resolvingNames = ref(false)
// True while the name/municipality fields hold values we filled in
// ourselves — those may be refreshed on the next pick; once the organizer
// types in them, they are never overwritten silently.
const namesAutoFilled = ref(true)
let controller = null

function nextSignal() {
  controller?.abort()
  controller = new AbortController()
  return controller.signal
}
onBeforeUnmount(() => controller?.abort())

function fieldsEmpty() {
  return !locationNameEl.value && !locationNameEn.value && !municipalityEl.value && !municipalityEn.value
}

async function fillNamesFrom(lat, lng, { force = false } = {}) {
  if (!force && !(namesAutoFilled.value || fieldsEmpty())) return
  resolvingNames.value = true
  try {
    const result = await reverseBilingual(lat, lng, nextSignal())
    if (!result) return
    locationNameEl.value = result.el.name
    locationNameEn.value = result.en.name
    municipalityEl.value = result.el.municipality
    municipalityEn.value = result.en.municipality
    namesAutoFilled.value = true
  } catch (err) {
    if (err?.name !== 'AbortError') searchMessage.value = t('map.organizerForm.lookupFailed')
  } finally {
    resolvingNames.value = false
  }
}

function setPoint(lat, lng) {
  latitude.value = lat
  longitude.value = lng
  fieldErrors.value = { ...fieldErrors.value, location: undefined }
}

// Click/drag on the map.
function handleLocationUpdate({ lat, lng }) {
  setPoint(lat, lng)
  fillNamesFrom(lat, lng)
}

function clearLocation() {
  latitude.value = null
  longitude.value = null
}

async function runSearch() {
  const text = searchText.value.trim()
  searchMessage.value = ''
  searchResults.value = []
  if (text.length < 3) return
  searching.value = true
  try {
    searchResults.value = await searchPlaces(text, locale.value, nextSignal())
    if (!searchResults.value.length) searchMessage.value = t('map.organizerForm.noResults')
  } catch (err) {
    if (err?.name !== 'AbortError') searchMessage.value = t('map.organizerForm.searchFailed')
  } finally {
    searching.value = false
  }
}

function pickResult(place) {
  searchResults.value = []
  searchText.value = place.label
  setPoint(place.lat, place.lng)
  fillNamesFrom(place.lat, place.lng, { force: true })
}

function useMyLocation() {
  searchMessage.value = ''
  if (!navigator.geolocation) {
    searchMessage.value = t('map.organizerForm.geolocationUnavailable')
    return
  }
  locating.value = true
  navigator.geolocation.getCurrentPosition(
    ({ coords }) => {
      locating.value = false
      setPoint(coords.latitude, coords.longitude)
      fillNamesFrom(coords.latitude, coords.longitude, { force: true })
    },
    () => {
      locating.value = false
      searchMessage.value = t('map.organizerForm.geolocationDenied')
    },
    { enableHighAccuracy: true, timeout: 10000 }
  )
}

function onNameEdited() {
  namesAutoFilled.value = false
}

function parseEquipment(value) {
  return value
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
}

function validate() {
  const errors = {}

  if (!titleEl.value.trim()) errors.titleEl = t('organizer.form.validation.required')
  if (!titleEn.value.trim()) errors.titleEn = t('organizer.form.validation.required')
  if (!descriptionEl.value.trim()) errors.descriptionEl = t('organizer.form.validation.required')
  if (!descriptionEn.value.trim()) errors.descriptionEn = t('organizer.form.validation.required')
  if (!isValidCategoryId(categoryId.value)) errors.categoryId = t('organizer.form.validation.invalidCategory')
  if (!locationNameEl.value.trim()) errors.locationNameEl = t('organizer.form.validation.required')
  if (!locationNameEn.value.trim()) errors.locationNameEn = t('organizer.form.validation.required')
  if (!municipalityEl.value.trim()) errors.municipalityEl = t('organizer.form.validation.required')
  if (!municipalityEn.value.trim()) errors.municipalityEn = t('organizer.form.validation.required')
  if (latitude.value == null || longitude.value == null) errors.location = t('map.validation.locationRequired')
  if (!date.value || isPastDate(date.value)) errors.date = t('organizer.form.validation.invalidDate')
  if (!TIME_PATTERN.test(startTime.value)) errors.startTime = t('organizer.form.validation.invalidTime')
  if (endTime.value) {
    if (!TIME_PATTERN.test(endTime.value)) errors.endTime = t('organizer.form.validation.invalidTime')
    else if (TIME_PATTERN.test(startTime.value) && endTime.value <= startTime.value) {
      errors.endTime = t('organizer.form.validation.endBeforeStart')
    }
  }

  // Defensive only — the map picker always sets both together with
  // in-range values, so a normal user should never actually hit this.
  const hasLatitude = latitude.value != null
  const hasLongitude = longitude.value != null
  if (hasLatitude !== hasLongitude) {
    errors.location = t('map.validation.coordinatesRequiredTogether')
  } else if (hasLatitude && hasLongitude) {
    if (!Number.isFinite(latitude.value) || latitude.value < -90 || latitude.value > 90) {
      errors.location = t('map.validation.invalidLatitude')
    } else if (!Number.isFinite(longitude.value) || longitude.value < -180 || longitude.value > 180) {
      errors.location = t('map.validation.invalidLongitude')
    }
  }

  const capacityValue = Number(capacity.value)
  if (!Number.isFinite(capacityValue) || capacityValue <= 0) {
    errors.capacity = t('organizer.form.validation.invalidCapacity')
  } else if (capacityValue < props.minCapacity) {
    errors.capacity = t('organizer.form.validation.capacityBelowConfirmed', { confirmed: props.minCapacity })
  }

  fieldErrors.value = errors
  return Object.keys(errors).length === 0
}

function handleSubmit() {
  if (!validate()) return

  const payload = {
    categoryId: categoryId.value,
    title: { el: titleEl.value.trim(), en: titleEn.value.trim() },
    description: { el: descriptionEl.value.trim(), en: descriptionEn.value.trim() },
    locationName: { el: locationNameEl.value.trim(), en: locationNameEn.value.trim() },
    municipality: { el: municipalityEl.value.trim(), en: municipalityEn.value.trim() },
    latitude: latitude.value,
    longitude: longitude.value,
    date: date.value,
    startTime: startTime.value,
    endTime: endTime.value || null,
    capacity: Number(capacity.value),
    urgency: urgency.value,
    requiredEquipment: { el: parseEquipment(equipmentEl.value), en: parseEquipment(equipmentEn.value) }
  }

  if (!props.initialAction) {
    payload.organizerStatus = organizerStatus.value
  }

  emit('submit', payload)
}

defineExpose({ validate })
</script>

<template>
  <form novalidate @submit.prevent="handleSubmit">
    <div class="oh-panel pa-5 mb-6">
    <h2 class="text-subtitle-1 font-weight-bold mb-3">{{ t('organizer.form.sectionBasics') }}</h2>
    <VRow>
      <VCol cols="12" md="6">
        <VTextField
          v-model="titleEl"
          :label="t('organizer.form.titleElLabel')"
          variant="outlined"
          :error-messages="fieldErrors.titleEl"
        />
      </VCol>
      <VCol cols="12" md="6">
        <VTextField
          v-model="titleEn"
          :label="t('organizer.form.titleEnLabel')"
          variant="outlined"
          :error-messages="fieldErrors.titleEn"
        />
      </VCol>
      <VCol cols="12" md="6">
        <VTextarea
          v-model="descriptionEl"
          :label="t('organizer.form.descriptionElLabel')"
          variant="outlined"
          rows="3"
          :error-messages="fieldErrors.descriptionEl"
        />
      </VCol>
      <VCol cols="12" md="6">
        <VTextarea
          v-model="descriptionEn"
          :label="t('organizer.form.descriptionEnLabel')"
          variant="outlined"
          rows="3"
          :error-messages="fieldErrors.descriptionEn"
        />
      </VCol>
      <VCol cols="12" md="6">
        <VSelect
          v-model="categoryId"
          :label="t('organizer.form.categoryLabel')"
          :items="ACTION_CATEGORIES.map((c) => ({ value: c.id, title: t(c.labelKey) }))"
          variant="outlined"
          :error-messages="fieldErrors.categoryId"
        />
      </VCol>
      <VCol cols="12" md="6">
        <VSelect
          v-model="urgency"
          :label="t('organizer.form.urgencyLabel')"
          :items="URGENCY_LEVELS.map((level) => ({ value: level, title: t(`actions.urgency.${level}`) }))"
          variant="outlined"
        />
      </VCol>
    </VRow>
    </div>

    <div class="oh-panel pa-5 mb-6">
    <h2 class="text-subtitle-1 font-weight-bold mb-3">{{ t('organizer.form.sectionSchedule') }}</h2>
    <VRow>
      <VCol cols="12" md="4">
        <VTextField
          v-model="date"
          type="date"
          :label="t('organizer.form.dateLabel')"
          variant="outlined"
          :error-messages="fieldErrors.date"
        />
      </VCol>
      <VCol cols="12" sm="6" md="4">
        <VTextField
          v-model="startTime"
          type="time"
          :label="t('organizer.form.startTimeLabel')"
          variant="outlined"
          :error-messages="fieldErrors.startTime"
        />
      </VCol>
      <VCol cols="12" sm="6" md="4">
        <VTextField
          v-model="endTime"
          type="time"
          clearable
          :label="t('organizer.form.endTimeLabel')"
          :hint="t('organizer.form.endTimeHint')"
          persistent-hint
          variant="outlined"
          :error-messages="fieldErrors.endTime"
        />
      </VCol>
    </VRow>
    </div>

    <div class="oh-panel pa-5 mb-6">
    <h2 class="text-subtitle-1 font-weight-bold mb-1">{{ t('organizer.form.sectionLocation') }}</h2>
    <p class="text-body-2 text-textSecondary mb-3">{{ t('map.organizerForm.coordinatesHint') }}</p>

    <form class="oh-loc-search" role="search" @submit.prevent="runSearch">
      <VTextField
        v-model="searchText"
        class="oh-loc-search__field"
        :label="t('map.organizerForm.searchLabel')"
        :placeholder="t('map.organizerForm.searchPlaceholder')"
        prepend-inner-icon="mdi-magnify"
        variant="outlined"
        density="comfortable"
        hide-details
        clearable
        @click:clear="searchResults = []"
      />
      <OHButton type="submit" color="primary" :loading="searching" :disabled="searching || searchText.trim().length < 3">
        {{ t('map.organizerForm.searchButton') }}
      </OHButton>
      <OHButton variant="tonal" prepend-icon="mdi-crosshairs-gps" :loading="locating" :disabled="locating" @click="useMyLocation">
        {{ t('map.organizerForm.useMyLocation') }}
      </OHButton>
    </form>

    <VList v-if="searchResults.length" class="oh-loc-results" density="compact" role="listbox">
      <VListItem
        v-for="place in searchResults"
        :key="`${place.lat},${place.lng}`"
        prepend-icon="mdi-map-marker-outline"
        :title="place.name"
        :subtitle="place.label"
        @click="pickResult(place)"
      />
    </VList>
    <p v-if="searchMessage" class="text-caption text-error mt-2 mb-0" role="alert">{{ searchMessage }}</p>

    <p class="text-caption text-textSecondary mt-3 mb-2">{{ t('map.organizerForm.pickerInstructions') }}</p>
    <div class="oh-organizer-form__picker-wrapper mb-2">
      <LocationPickerMap :latitude="latitude" :longitude="longitude" @update:location="handleLocationUpdate" />
    </div>

    <div class="d-flex align-center flex-wrap ga-3 mb-3">
      <p class="text-body-2 text-textSecondary mb-0">
        <template v-if="latitude != null && longitude != null">
          {{ t('map.organizerForm.selectedCoordinates', { lat: latitude.toFixed(5), lng: longitude.toFixed(5) }) }}
        </template>
        <template v-else>{{ t('map.organizerForm.noLocationSelected') }}</template>
      </p>
      <OHButton
        v-if="latitude != null || longitude != null"
        variant="text"
        size="small"
        prepend-icon="mdi-map-marker-remove-outline"
        @click="clearLocation"
      >
        {{ t('map.organizerForm.clearLocation') }}
      </OHButton>
    </div>
    <p v-if="fieldErrors.location" class="text-caption text-error mb-3" role="alert">
      {{ fieldErrors.location }}
    </p>

    <p class="text-caption text-textSecondary mb-2">
      <VIcon v-if="resolvingNames" icon="mdi-loading" class="mdi-spin" size="14" aria-hidden="true" />
      {{ t('map.organizerForm.namesHint') }}
    </p>
    <VRow dense>
      <VCol cols="12" md="6">
        <VTextField
          v-model="locationNameEl"
          :label="t('organizer.form.locationNameElLabel')"
          variant="outlined"
          density="comfortable"
          :error-messages="fieldErrors.locationNameEl"
          @update:model-value="onNameEdited"
        />
      </VCol>
      <VCol cols="12" md="6">
        <VTextField
          v-model="locationNameEn"
          :label="t('organizer.form.locationNameEnLabel')"
          variant="outlined"
          density="comfortable"
          :error-messages="fieldErrors.locationNameEn"
          @update:model-value="onNameEdited"
        />
      </VCol>
      <VCol cols="12" md="6">
        <VTextField
          v-model="municipalityEl"
          :label="t('organizer.form.municipalityElLabel')"
          variant="outlined"
          density="comfortable"
          :error-messages="fieldErrors.municipalityEl"
          @update:model-value="onNameEdited"
        />
      </VCol>
      <VCol cols="12" md="6">
        <VTextField
          v-model="municipalityEn"
          :label="t('organizer.form.municipalityEnLabel')"
          variant="outlined"
          density="comfortable"
          :error-messages="fieldErrors.municipalityEn"
          @update:model-value="onNameEdited"
        />
      </VCol>
    </VRow>
    </div>

    <div class="oh-panel pa-5 mb-6">
    <h2 class="text-subtitle-1 font-weight-bold mb-3">{{ t('organizer.form.sectionDetails') }}</h2>
    <VRow>
      <VCol cols="12" md="6">
        <VTextField
          v-model="capacity"
          type="number"
          min="1"
          :label="t('organizer.form.capacityLabel')"
          variant="outlined"
          :error-messages="fieldErrors.capacity"
        />
      </VCol>
      <VCol cols="12" md="6">
        <VTextField
          v-model="equipmentEl"
          :label="t('organizer.form.equipmentElLabel')"
          :hint="t('organizer.form.equipmentHint')"
          persistent-hint
          variant="outlined"
        />
      </VCol>
      <VCol cols="12" md="6" offset-md="6">
        <VTextField
          v-model="equipmentEn"
          :label="t('organizer.form.equipmentEnLabel')"
          :hint="t('organizer.form.equipmentHint')"
          persistent-hint
          variant="outlined"
        />
      </VCol>
    </VRow>
    </div>

    <div v-if="!initialAction" class="oh-panel pa-5 mb-6">
      <h2 id="organizer-form-status-heading" class="text-subtitle-1 font-weight-bold mb-3">{{ t('organizer.form.sectionStatus') }}</h2>
      <VRadioGroup v-model="organizerStatus" class="mb-0" aria-labelledby="organizer-form-status-heading">
        <VRadio :value="'draft'" :label="t('organizer.form.statusDraftOption')" />
        <VRadio :value="'published'" :label="t('organizer.form.statusPublishedOption')" />
      </VRadioGroup>
    </div>

    <OHButton
      type="submit"
      color="primary"
      size="large"
      class="mt-4"
      :loading="submitting"
      :disabled="submitting"
    >
      {{ submitting ? t('organizer.form.submitting') : (initialAction ? t('organizer.form.submitEdit') : t('organizer.form.submitCreate')) }}
    </OHButton>
  </form>
</template>

<style scoped>
.oh-organizer-form__picker-wrapper {
  height: 300px;
  border-radius: var(--oh-radius-md);
  overflow: hidden;
  border: 1px solid rgb(var(--v-theme-border));
}

.oh-loc-search { display: flex; flex-wrap: wrap; gap: 8px; }
.oh-loc-search__field { flex: 1 1 280px; }
.oh-loc-results { margin-top: 6px; border: 1px solid rgb(var(--v-theme-border)); border-radius: var(--oh-radius-md); overflow: hidden; }
</style>
