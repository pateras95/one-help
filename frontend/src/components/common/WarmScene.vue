<script setup>
/**
 * A hand-built illustration of the idea behind OneHelp: one person handing
 * a heart to another, on a sunlit hillside. Purely decorative (aria-hidden)
 * and fully theme-driven, so it follows light/dark automatically.
 *
 * `variant="mini"` drops the second hill layer and flowers for small spots.
 */
defineProps({
  variant: {
    type: String,
    default: 'full',
    validator: (value) => ['full', 'mini'].includes(value)
  }
})
</script>

<template>
  <svg class="oh-scene" viewBox="0 0 600 480" role="presentation" aria-hidden="true" focusable="false">
    <defs>
      <clipPath id="oh-scene-frame"><rect x="6" y="6" width="588" height="468" rx="96" /></clipPath>
    </defs>
    <g clip-path="url(#oh-scene-frame)">
    <!-- sky -->
    <rect class="oh-scene__blob" x="0" y="0" width="600" height="480" />

    <!-- sun with rings -->
    <g class="oh-scene__sun">
      <circle cx="438" cy="142" r="118" class="oh-scene__sun-ring oh-scene__sun-ring--3" />
      <circle cx="438" cy="142" r="88" class="oh-scene__sun-ring oh-scene__sun-ring--2" />
      <circle cx="438" cy="142" r="62" class="oh-scene__sun-core" />
    </g>

    <!-- distant birds -->
    <g class="oh-scene__bird" fill="none" stroke-linecap="round" stroke-width="3">
      <path d="M120 120q10-12 20 0q10-12 20 0" />
      <path d="M176 92q8-9 16 0q8-9 16 0" />
    </g>

    <!-- hills -->
    <path class="oh-scene__hill oh-scene__hill--far" d="M0 372C90 318 170 330 262 348s180-30 338-8v140H0Z" />
    <path class="oh-scene__hill oh-scene__hill--mid" d="M0 410C120 350 230 372 330 388s190-8 270-34v126H0Z" />
    <path class="oh-scene__hill oh-scene__hill--near" d="M0 446C140 400 260 428 380 436s150-18 220-40v84H0Z" />

    <g v-if="variant === 'full'" class="oh-scene__flowers">
      <circle cx="68" cy="430" r="6" class="f1" /><circle cx="92" cy="442" r="5" class="f2" />
      <circle cx="520" cy="418" r="6" class="f2" /><circle cx="548" cy="432" r="5" class="f1" />
      <circle cx="318" cy="452" r="5" class="f1" /><circle cx="342" cy="446" r="4" class="f2" />
      <path d="M68 436v14M92 447v10M520 424v14M548 437v10" class="oh-scene__stem" />
    </g>

    <!-- person A: giving -->
    <g class="oh-scene__person">
      <path class="oh-scene__body oh-scene__body--a" d="M152 396c0-58 10-96 38-96s38 38 38 96Z" />
      <path class="oh-scene__arm" d="M206 322q36-4 66-30" />
      <circle cx="190" cy="272" r="23" class="oh-scene__skin oh-scene__skin--a" />
      <path class="oh-scene__hair" d="M166 270c-2-30 48-34 48 0-8-12-38-14-48 0Z" />
    </g>

    <!-- person B: receiving -->
    <g class="oh-scene__person">
      <path class="oh-scene__body oh-scene__body--b" d="M370 404c0-48 9-78 32-78s32 30 32 78Z" />
      <path class="oh-scene__arm oh-scene__arm--b" d="M386 344q-52-8-92-48" />
      <circle cx="402" cy="304" r="20" class="oh-scene__skin oh-scene__skin--b" />
      <g class="oh-scene__hair oh-scene__hair--b">
        <circle cx="390" cy="289" r="9" /><circle cx="402" cy="285" r="10" /><circle cx="414" cy="289" r="9" />
      </g>
    </g>

    <!-- the heart -->
    <g class="oh-scene__heart-wrap">
      <circle cx="284" cy="268" r="40" class="oh-scene__heart-glow" />
      <path class="oh-scene__heart" transform="translate(284 270) scale(0.9)" d="M0 -8C-14 -28 -42 -8 0 28 42 -8 14 -28 0 -8Z" />
      <path class="oh-scene__spark" d="M326 226l3 9 9 3-9 3-3 9-3-9-9-3 9-3Z" />
      <path class="oh-scene__spark oh-scene__spark--2" d="M244 220l2 6 6 2-6 2-2 6-2-6-6-2 6-2Z" />
    </g>
    </g>
  </svg>
</template>

<style scoped>
.oh-scene { width: 100%; height: auto; display: block; overflow: visible; }

.oh-scene__blob { fill: rgb(var(--v-theme-surfaceVariant)); }
.oh-scene { filter: drop-shadow(0 18px 28px rgba(70, 36, 18, 0.16)); }
.oh-scene__sun-core { fill: rgb(var(--v-theme-accent)); }
.oh-scene__sun-ring { fill: rgb(var(--v-theme-accent)); }
.oh-scene__sun-ring--2 { opacity: 0.22; }
.oh-scene__sun-ring--3 { opacity: 0.1; }
.oh-scene__bird { stroke: rgb(var(--v-theme-textSecondary)); opacity: 0.55; }

.oh-scene__hill--far { fill: rgb(var(--v-theme-secondary)); opacity: 0.28; }
.oh-scene__hill--mid { fill: rgb(var(--v-theme-secondary)); opacity: 0.55; }
.oh-scene__hill--near { fill: rgb(var(--v-theme-secondary)); }

.oh-scene__flowers .f1 { fill: rgb(var(--v-theme-accent)); }
.oh-scene__flowers .f2 { fill: rgb(var(--v-theme-primary)); }
.oh-scene__stem { stroke: rgb(var(--v-theme-secondary)); stroke-width: 2.5; stroke-linecap: round; fill: none; }

.oh-scene__body--a { fill: rgb(var(--v-theme-primary)); }
.oh-scene__body--b { fill: #2f6f8f; }
.oh-scene__skin--a { fill: #e7b48c; }
.oh-scene__skin--b { fill: #8a5a3c; }
.oh-scene__hair { fill: #3a2a22; }
.oh-scene__arm { fill: none; stroke: #e7b48c; stroke-width: 10; stroke-linecap: round; }
.oh-scene__arm--b { stroke: #8a5a3c; }

.oh-scene__heart-glow { fill: rgb(var(--v-theme-accent)); opacity: 0.35; }
.oh-scene__heart { fill: rgb(var(--v-theme-primary)); stroke: rgb(var(--v-theme-surface)); stroke-width: 3; stroke-linejoin: round; }
.oh-scene__spark { fill: rgb(var(--v-theme-accent)); }

.oh-scene__heart-wrap { transform-box: fill-box; transform-origin: center; animation: oh-scene-beat 3.4s ease-in-out infinite; }
.oh-scene__spark { transform-box: fill-box; transform-origin: center; animation: oh-scene-twinkle 2.8s ease-in-out infinite; }
.oh-scene__spark--2 { animation-delay: -1.4s; }
.oh-scene__sun { transform-box: fill-box; transform-origin: center; animation: oh-scene-glow 7s ease-in-out infinite; }

@keyframes oh-scene-beat { 0%, 100% { transform: translateY(0) scale(1); } 50% { transform: translateY(-5px) scale(1.04); } }
@keyframes oh-scene-twinkle { 0%, 100% { opacity: 0.35; transform: scale(0.7); } 50% { opacity: 1; transform: scale(1.1); } }
@keyframes oh-scene-glow { 0%, 100% { transform: scale(1); } 50% { transform: scale(1.04); } }

@media (prefers-reduced-motion: reduce) {
  .oh-scene__heart-wrap, .oh-scene__spark, .oh-scene__sun { animation: none; }
}
</style>
