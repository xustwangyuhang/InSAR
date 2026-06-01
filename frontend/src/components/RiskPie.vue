<template>
  <div ref="el" class="chart small-chart"></div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'

const props = defineProps({
  data: {
    type: Array,
    default: () => []
  }
})

const el = ref()
let chart
let resizeHandler

const labels = {
  NORMAL: '正常',
  ATTENTION: '关注',
  WARNING: '预警',
  DANGER: '危险'
}

const colors = {
  NORMAL: '#21885b',
  ATTENTION: '#c49a1a',
  WARNING: '#d9822b',
  DANGER: '#d13d3d'
}

function render() {
  if (!chart) return
  const seriesData = props.data.map((item) => ({
    name: labels[item.risk_level] || item.risk_level,
    value: item.count,
    itemStyle: { color: colors[item.risk_level] || '#607080' }
  }))
  chart.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, icon: 'circle' },
    series: [
      {
        type: 'pie',
        radius: ['48%', '72%'],
        center: ['50%', '45%'],
        avoidLabelOverlap: true,
        label: { formatter: '{b}: {c}' },
        data: seriesData
      }
    ]
  })
}

onMounted(() => {
  chart = echarts.init(el.value)
  resizeHandler = () => chart?.resize()
  render()
  window.addEventListener('resize', resizeHandler)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeHandler)
  chart?.dispose()
})

watch(() => props.data, render, { deep: true })
</script>
