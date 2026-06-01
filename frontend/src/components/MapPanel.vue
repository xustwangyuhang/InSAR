<template>
  <div class="map-panel">
    <div ref="mapEl" class="map-canvas"></div>
    <div class="map-legend">
      <span><i style="background:#21885b"></i>正常</span>
      <span><i style="background:#c49a1a"></i>关注</span>
      <span><i style="background:#d9822b"></i>预警</span>
      <span><i style="background:#d13d3d"></i>危险</span>
    </div>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import Feature from 'ol/Feature'
import Map from 'ol/Map'
import View from 'ol/View'
import Point from 'ol/geom/Point'
import VectorLayer from 'ol/layer/Vector'
import VectorSource from 'ol/source/Vector'
import { Fill, Circle as CircleStyle, Stroke, Style } from 'ol/style'
import { fromLonLat } from 'ol/proj'
import { createTiandituBoundaryLayer, createTiandituImageLayer, createTiandituRoadLayer } from '../map/tianditu'

const props = defineProps({
  points: {
    type: Array,
    default: () => []
  },
  project: Object,
  showBoundary: {
    type: Boolean,
    default: false
  },
  showRoad: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['select'])
const mapEl = ref()
let map
let source
let boundaryLayer
let roadLayer

const colors = {
  NORMAL: '#21885b',
  ATTENTION: '#c49a1a',
  WARNING: '#d9822b',
  DANGER: '#d13d3d'
}

function styleFor(level) {
  const color = colors[level] || '#607080'
  return new Style({
    image: new CircleStyle({
      radius: level === 'DANGER' ? 9 : 7,
      fill: new Fill({ color }),
      stroke: new Stroke({ color: '#ffffff', width: 2 })
    })
  })
}

function renderPoints() {
  if (!source) return
  source.clear()
  props.points.forEach((point) => {
    if (!point.lon || !point.lat) return
    const feature = new Feature({
      geometry: new Point(fromLonLat([Number(point.lon), Number(point.lat)])),
      point
    })
    feature.setStyle(styleFor(point.risk_level))
    source.addFeature(feature)
  })
}

function focusProject() {
  if (!map || !props.project?.center_lon || !props.project?.center_lat) return
  map.getView().animate({
    center: fromLonLat([Number(props.project.center_lon), Number(props.project.center_lat)]),
    zoom: 10,
    duration: 350
  })
}

onMounted(() => {
  source = new VectorSource()
  boundaryLayer = createTiandituBoundaryLayer({ visible: props.showBoundary })
  roadLayer = createTiandituRoadLayer({ visible: props.showRoad })
  map = new Map({
    target: mapEl.value,
    layers: [
      createTiandituImageLayer(),
      boundaryLayer,
      roadLayer,
      new VectorLayer({ source, zIndex: 10 })
    ],
    view: new View({
      center: fromLonLat([110.52, 30.78]),
      zoom: 10
    })
  })
  map.on('singleclick', (event) => {
    const feature = map.forEachFeatureAtPixel(event.pixel, (item) => item)
    if (feature) {
      emit('select', feature.get('point'))
    }
  })
  renderPoints()
  focusProject()
})

onBeforeUnmount(() => {
  map?.setTarget(undefined)
})

watch(() => props.points, renderPoints, { deep: true })
watch(() => props.project, focusProject, { deep: true })
watch(() => props.showBoundary, (visible) => {
  boundaryLayer?.setVisible(visible)
})
watch(() => props.showRoad, (visible) => {
  roadLayer?.setVisible(visible)
})
</script>

<style scoped>
.map-panel {
  position: relative;
  height: 100%;
  overflow: hidden;
  border-radius: 8px;
}

.map-canvas {
  width: 100%;
  height: 100%;
}

.map-legend {
  position: absolute;
  right: 12px;
  bottom: 12px;
  display: flex;
  gap: 10px;
  padding: 8px 10px;
  background: rgba(255, 255, 255, 0.92);
  border: 1px solid var(--line);
  border-radius: 8px;
  font-size: 12px;
}

.map-legend span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.map-legend i {
  width: 9px;
  height: 9px;
  border-radius: 50%;
}
</style>
