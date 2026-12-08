<script setup>
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import DefaultLayout from '@/layouts/DefaultLayout.vue'
import OHCard from '@/components/common/OHCard.vue'
import OHButton from '@/components/common/OHButton.vue'
import { ROUTES } from '@/constants/routes'

const { t } = useI18n()

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const MIN_MESSAGE_LENGTH = 10

const contactMethods = [
  { key: 'email', icon: 'mdi-email-outline', color: 'primary' },
  { key: 'phone', icon: 'mdi-phone-outline', color: 'secondary' },
  { key: 'hours', icon: 'mdi-clock-outline', color: 'accent' },
  { key: 'address', icon: 'mdi-map-marker-outline', color: 'success' }
]

const subjectOptions = computed(() => [
  { value: 'general', title: t('pages.contact.form.subjects.general') },
  { value: 'volunteering', title: t('pages.contact.form.subjects.volunteering') },
  { value: 'organization', title: t('pages.contact.form.subjects.organization') },
  { value: 'technical', title: t('pages.contact.form.subjects.technical') }
])

const name = ref('')
const email = ref('')
const subject = ref('general')
const message = ref('')
const fieldErrors = ref({})
const submitting = ref(false)
const submitted = ref(false)

function validate() {
  const errors = {}

  if (!name.value.trim()) errors.name = t('pages.contact.form.validation.required')

  if (!email.value.trim()) {
    errors.email = t('pages.contact.form.validation.required')
  } else if (!EMAIL_PATTERN.test(email.value.trim())) {
    errors.email = t('pages.contact.form.validation.invalidEmail')
  }

  if (!message.value.trim()) {
    errors.message = t('pages.contact.form.validation.required')
  } else if (message.value.trim().length < MIN_MESSAGE_LENGTH) {
    errors.message = t('pages.contact.form.validation.textTooShort', { min: MIN_MESSAGE_LENGTH })
  }

  fieldErrors.value = errors
  return Object.keys(errors).length === 0
}

async function handleSubmit() {
  if (!validate()) return

  submitting.value = true
  // Mocked submission — no backend yet, this only simulates the round trip.
  await new Promise((resolve) => setTimeout(resolve, 500))
  submitting.value = false
  submitted.value = true
}

function resetForm() {
  name.value = ''
  email.value = ''
  subject.value = 'general'
  message.value = ''
  fieldErrors.value = {}
  submitted.value = false
}
</script>

<template>
  <DefaultLayout>
    <header class="oh-contact-head">
      <h1 class="oh-page-title text-textPrimary">{{ t('pages.contact.hero.headline') }}</h1>
      <p class="oh-contact-head__lead">{{ t('pages.contact.hero.lead') }}</p>
    </header>

    <div class="oh-contact-layout">
      <!-- Contact methods -->
      <aside class="oh-contact-methods" role="list">
        <OHCard v-for="method in contactMethods" :key="method.key" class="oh-contact-method" role="listitem">
          <div class="oh-icon-well oh-icon-well--sm2" :class="`bg-${method.color}`">
            <VIcon :icon="method.icon" size="20" color="white" aria-hidden="true" />
          </div>
          <div class="oh-contact-method__text">
            <span class="oh-contact-method__label">{{ t(`pages.contact.methods.${method.key}.label`) }}</span>
            <span class="oh-contact-method__value">{{ t(`pages.contact.methods.${method.key}.value`) }}</span>
            <span class="oh-contact-method__desc">{{ t(`pages.contact.methods.${method.key}.description`) }}</span>
          </div>
        </OHCard>
      </aside>

      <!-- Contact form -->
      <section>
      <OHCard class="pa-5 oh-contact-form">
        <Transition name="oh-fade" mode="out-in">
          <div v-if="submitted" key="success" class="oh-contact-success text-center py-6">
            <div class="oh-icon-well oh-icon-well--xl bg-success mx-auto">
              <VIcon icon="mdi-check-bold" size="36" color="white" aria-hidden="true" />
            </div>
            <h3 class="oh-section-title font-weight-bold mt-5 mb-2">
              {{ t('pages.contact.form.success.title') }}
            </h3>
            <p class="text-body-1 text-textSecondary oh-measure mx-auto mb-6">
              {{ t('pages.contact.form.success.message') }}
            </p>
            <OHButton variant="outlined" color="primary" @click="resetForm">
              {{ t('pages.contact.form.success.action') }}
            </OHButton>
          </div>

          <form v-else key="form" novalidate class="text-left" @submit.prevent="handleSubmit">
            <VTextField
              v-model="name"
              :label="t('pages.contact.form.nameLabel')"
              autocomplete="name"
              variant="outlined"
              class="mb-2"
              :error-messages="fieldErrors.name"
            />

            <VTextField
              v-model="email"
              :label="t('pages.contact.form.emailLabel')"
              type="email"
              autocomplete="email"
              variant="outlined"
              class="mb-2"
              :error-messages="fieldErrors.email"
            />

            <VSelect
              v-model="subject"
              :label="t('pages.contact.form.subjectLabel')"
              :items="subjectOptions"
              item-title="title"
              item-value="value"
              variant="outlined"
              class="mb-2"
            />

            <VTextarea
              v-model="message"
              :label="t('pages.contact.form.messageLabel')"
              :hint="t('pages.contact.form.messageHint')"
              persistent-hint
              rows="4"
              variant="outlined"
              class="mb-2"
              :error-messages="fieldErrors.message"
            />

            <OHButton
              type="submit"
              color="primary"
              size="large"
              block
              class="mt-4"
              :loading="submitting"
              :disabled="submitting"
            >
              {{ submitting ? t('pages.contact.form.submitting') : t('pages.contact.form.submit') }}
            </OHButton>
          </form>
        </Transition>
      </OHCard>
      </section>
    </div>

    <!-- FAQ shortcut -->
    <section class="oh-container">
      <div class="oh-faq-shortcut">
        <VIcon icon="mdi-help-circle-outline" size="28" color="primary" aria-hidden="true" />
        <div class="oh-faq-shortcut__text">
          <h2 class="text-h6 font-weight-bold mb-1">{{ t('pages.contact.faqShortcut.title') }}</h2>
          <p class="text-body-2 oh-faq-shortcut__message mb-0">{{ t('pages.contact.faqShortcut.message') }}</p>
        </div>
        <OHButton
          variant="outlined"
          class="oh-faq-shortcut__action"
          :to="ROUTES.ABOUT"
        >
          {{ t('pages.contact.faqShortcut.action') }}
        </OHButton>
      </div>
    </section>
  </DefaultLayout>
</template>

<style scoped>
.oh-contact-head { margin-bottom: var(--oh-space-md); }
.oh-contact-head__lead { margin: 4px 0 0; color: rgb(var(--v-theme-textSecondary)); max-width: 70ch; font-size: 0.95rem; }

.oh-contact-layout { display: grid; grid-template-columns: 1fr; gap: var(--oh-space-md); align-items: start; }
@media (min-width: 960px) { .oh-contact-layout { grid-template-columns: 340px minmax(0, 1fr); } }

.oh-contact-methods { display: grid; grid-template-columns: 1fr; gap: var(--oh-space-sm); }
@media (min-width: 600px) and (max-width: 959px) { .oh-contact-methods { grid-template-columns: repeat(2, 1fr); } }
.oh-contact-method { display: flex; gap: 12px; align-items: flex-start; padding: 14px 16px; }
.oh-icon-well--sm2 { width: 40px; height: 40px; }
.oh-contact-method__text { display: flex; flex-direction: column; min-width: 0; }
.oh-contact-method__label { font-size: 0.7rem; font-weight: 700; letter-spacing: 0.05em; text-transform: uppercase; color: rgb(var(--v-theme-textSecondary)); }
.oh-contact-method__value { font-weight: 700; overflow-wrap: anywhere; }
.oh-contact-method__desc { font-size: 0.8rem; color: rgb(var(--v-theme-textSecondary)); }

.oh-contact-form { max-width: none; }
.oh-fade-enter-active, .oh-fade-leave-active { transition: opacity var(--oh-transition-base); }
.oh-fade-enter-from, .oh-fade-leave-to { opacity: 0; }
@media (prefers-reduced-motion: reduce) { .oh-fade-enter-active, .oh-fade-leave-active { transition: none; } }

.oh-faq-shortcut {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--oh-space-md);
  border-radius: var(--oh-radius-lg);
  border: 1px solid rgb(var(--v-theme-border));
  background: rgb(var(--v-theme-surfaceVariant));
  padding: var(--oh-space-md) var(--oh-space-lg);
  margin-block: var(--oh-space-md);
}
.oh-faq-shortcut__text { flex: 1 1 260px; }
.oh-faq-shortcut__action { flex-shrink: 0; }
</style>
