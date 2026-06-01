<template>
  <div ref="el" class="chart"></div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'

const props = defineProps({
  data: {
    type: Array,
    default: () => []
  },
  title: {
    type: String,
    default: '整体形变趋势'
  }
})

const el = ref()
let chart
let resizeHandler

function render() {
  if (!chart) return
  chart.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 38, right: 18, top: 30, bottom: 34 },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: props.data.map((item) => item.obs_date || item.date)
    },
    yAxis: { type: 'value', name: 'mm' },
    series: [
      {
        name: '平均累计形变',
        type: 'line',
        smooth: true,
        symbolSize: 6,
        data: props.data.map((item) => item.avg_cumulative ?? item.cumulative),
        lineStyle: { color: '#0f7b6c', width: 3 },
        itemStyle: { color: '#0f7b6c' },
        areaStyle: { color: 'rgba(15, 123, 108, 0.12)' }
      },
      {
        name: '平均速率',
        type: 'line',
        smooth: true,
        symbolSize: 6,
        data: props.data.map((item) => item.avg_velocity ?? item.velocity),
        lineStyle: { color: '#d9822b', width: 2 },
        itemStyle: { color: '#d9822b' }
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
