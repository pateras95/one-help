<script setup>
import { computed } from 'vue'
import { branding } from '@/config/branding'

/**
 * The OneHelp mark: a person whose body is a heart — one head, two halves
 * (you + someone else) joined at a single point. Reads immediately as
 * "a caring human", not as an animal, leaf or abstract shape.
 *
 * variant:
 * - 'primary'     mark + wordmark, stacked — hero/auth-page usage
 * - 'horizontal'  mark + wordmark, side by side — header/footer usage
 * - 'icon'        mark only — compact/mobile/favicon-style contexts
 * - 'monochrome'  mark + wordmark, single currentColor — tinted/dark surfaces
 */
const props = defineProps({
  variant: {
    type: String,
    default: 'horizontal',
    validator: (value) => ['primary', 'horizontal', 'icon', 'monochrome'].includes(value)
  },
  size: {
    type: Number,
    default: 32
  },
  // Animates the handoff spark traveling between the two wing tips —
  // used only by LoadingState, so a page full of static logos never
  // has motion competing with it.
  animated: {
    type: Boolean,
    default: false
  }
})

const showWordmark = computed(() => props.variant !== 'icon')
const isStacked = computed(() => props.variant === 'primary')
const isMonochrome = computed(() => props.variant === 'monochrome')
</script>

<template>
  <span
    class="oh-brand-logo"
    :class="[`oh-brand-logo--${variant}`, isStacked && 'oh-brand-logo--stacked', animated && 'oh-brand-logo--animated']"
  >
    <svg
      class="oh-brand-logo__mark"
      :class="{ 'oh-brand-logo__mark--mono': isMonochrome }"
      :width="size"
      :height="size"
      viewBox="-60 -60 120 120"
      :role="showWordmark ? undefined : 'img'"
      :aria-hidden="showWordmark ? 'true' : undefined"
      :aria-label="showWordmark ? undefined : branding.appName"
    >
      <path
        class="oh-brand-logo__wing oh-brand-logo__wing--1"
        d="M-1.5 52C-30 33-50 12-50-8c0-15 11-26 25-26 11 0 19 6 23.5 15Z"
      />
      <path
        class="oh-brand-logo__wing oh-brand-logo__wing--2"
        d="M1.5 52C30 33 50 12 50-8c0-15-11-26-25-26-11 0-19 6-23.5 15Z"
      />
      <g class="oh-brand-logo__spark-track">
        <circle class="oh-brand-logo__spark" cx="0" cy="-42" r="11" />
      </g>
    </svg>

    <span v-if="showWordmark" class="oh-brand-logo__wordmark">
      <span class="oh-brand-logo__wordmark-one">One</span><span class="oh-brand-logo__wordmark-help">Help</span>
    </span>
  </span>
</template>

<style scoped>
.oh-brand-logo {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  color: inherit;
}

.oh-brand-logo--stacked {
  flex-direction: column;
  gap: 12px;
  text-align: center;
}

.oh-brand-logo__mark {
  flex-shrink: 0;
  overflow: visible;
}

.oh-brand-logo__wing--1 { fill: rgb(var(--v-theme-primary)); }
.oh-brand-logo__wing--2 { fill: rgb(var(--v-theme-secondary)); }

.oh-brand-logo__spark {
  fill: rgb(var(--v-theme-accent));
}

/* Monochrome: both wings + spark in one currentColor at layered
   opacities, so the handoff silhouette still reads on any single
   background without needing per-shape background-matched fills. */
.oh-brand-logo__mark--mono .oh-brand-logo__wing--1,
.oh-brand-logo__mark--mono .oh-brand-logo__wing--2,
.oh-brand-logo__mark--mono .oh-brand-logo__spark {
  fill: currentColor;
}
.oh-brand-logo__mark--mono .oh-brand-logo__wing--1 { opacity: 1; }
.oh-brand-logo__mark--mono .oh-brand-logo__wing--2 { opacity: 0.78; }
.oh-brand-logo__mark--mono .oh-brand-logo__spark { opacity: 1; }

.oh-brand-logo__wordmark {
  font-weight: 800;
  letter-spacing: -0.01em;
  line-height: 1;
  white-space: nowrap;
}

.oh-brand-logo__wordmark-one { color: rgb(var(--v-theme-primary)); }
.oh-brand-logo__wordmark-help { color: rgb(var(--v-theme-secondary)); }

.oh-brand-logo--monochrome .oh-brand-logo__wordmark-one,
.oh-brand-logo--monochrome .oh-brand-logo__wordmark-help {
  color: currentColor;
}

.oh-brand-logo--stacked .oh-brand-logo__wordmark {
  font-size: 1.6rem;
}

/* Loading: the head gently bobs, like a heartbeat — used only when `animated`
   (LoadingState), never a passive page-load pulse. */
.oh-brand-logo--animated .oh-brand-logo__spark-track {
  animation: oh-logo-bob 1.2s ease-in-out infinite;
}

@keyframes oh-logo-bob {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-6px); }
}

@media (prefers-reduced-motion: reduce) {
  .oh-brand-logo--animated .oh-brand-logo__spark-track {
    animation: none;
  }
}
</style>
