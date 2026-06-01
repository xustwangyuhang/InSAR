<template>
  <div class="stat-tile">
    <div class="stat-icon" :style="{ background: color }">
      <component :is="icon" />
    </div>
    <div>
      <span>{{ label }}</span>
      <strong>{{ value ?? '-' }}</strong>
      <small v-if="unit">{{ unit }}</small>
    </div>
  </div>
</template>

<script setup>
defineProps({
  label: String,
  value: [String, Number],
  unit: String,
  color: {
    type: String,
    default: '#0f7b6c'
  },
  icon: {
    type: Object,
    required: true
  }
})
</script>

<style scoped>
.stat-tile {
  display: grid;
  grid-template-columns: 44px 1fr;
  gap: 10px;
  min-height: 78px;
  padding: 12px;
  background: var(--surface-strong);
  border: 1px solid var(--line);
  border-radius: 8px;
}

.stat-icon {
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  color: white;
  border-radius: 8px;
}

span,
small {
  display: block;
  color: var(--muted);
  font-size: 12px;
}

strong {
  display: inline-block;
  margin-top: 3px;
  font-size: 22px;
  line-height: 1.15;
}

small {
  display: inline-block;
  margin-left: 4px;
}
</style>
