<template>
  <span class="risk-tag" :class="className">
    <i class="risk-dot" :style="{ background: color }"></i>
    {{ label }}
  </span>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  level: String
})

const map = {
  NORMAL: ['正常', '#21885b', 'risk-normal'],
  ATTENTION: ['关注', '#c49a1a', 'risk-attention'],
  WARNING: ['预警', '#d9822b', 'risk-warning'],
  DANGER: ['危险', '#d13d3d', 'risk-danger']
}

const current = computed(() => map[props.level] || ['未知', '#607080', ''])
const label = computed(() => current.value[0])
const color = computed(() => current.value[1])
const className = computed(() => current.value[2])
</script>
