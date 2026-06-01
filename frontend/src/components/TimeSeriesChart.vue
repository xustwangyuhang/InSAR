<template>
  <div ref="el" class="chart"></div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'

const props = defineProps({
  series: {
    type: Array,
    default: () => []
  }
})

const el = ref()
let chart
let resizeHandler

function render() {
  if (!chart) return
  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { top: 0, right: 10 },
    grid: { left: 42, right: 20, top: 34, bottom: 34 },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: props.series.map((item) => item.date)
    },
    yAxis: { type: 'value', name: 'm' },
    series: [
      {
        name: 'LOS',
        type: 'line',
        smooth: true,
        data: props.series.map((item) => item.los),
        itemStyle: { color: '#3568b8' }
      },
      {
        name: '累计形变',
        type: 'line',
        smooth: true,
        data: props.series.map((item) => item.cumulative),
        itemStyle: { color: '#d13d3d' }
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

watch(() => props.series, render, { deep: true })
</script>
