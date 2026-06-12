<template>
  <section class="profile-page">
    <div class="toolbar">
      <el-select v-model="filters.projectId" placeholder="选择项目" @change="loadData">
        <el-option v-for="item in projects" :key="item.id" :label="item.project_name" :value="item.id" />
      </el-select>
      <el-button type="primary" :icon="Aim" :disabled="!filters.projectId" @click="startProfileDraw">
        绘制剖线
      </el-button>
      <el-button :icon="Check" :disabled="profileVertices.length < 2" :loading="profileSampling" @click="finishProfileDraw">
        生成剖面
      </el-button>
      <el-button :icon="Location" :disabled="!productRasterItems.length" :loading="seriesSampling" @click="togglePickPoint">
        {{ pickingPoint ? '退出选点' : '选点时序' }}
      </el-button>
      <el-button :icon="Refresh" @click="resetAnalysis">重置</el-button>
    </div>

    <div class="profile-layout">
      <aside class="profile-sidebar">
        <div class="panel">
          <div class="panel-header">
            <h2 class="panel-title">分析对象</h2>
          </div>
          <div class="panel-body">
            <el-descriptions :column="1" size="small" border>
              <el-descriptions-item label="项目">{{ currentProject?.project_name || '-' }}</el-descriptions-item>
              <el-descriptions-item label="监测点">{{ points.length }}</el-descriptions-item>
              <el-descriptions-item label="成果图层">{{ products.length }}</el-descriptions-item>
              <el-descriptions-item label="DEM图层">{{ demItems.length }}</el-descriptions-item>
            </el-descriptions>

            <div class="layer-block">
              <div class="layer-title-row">
                <div class="layer-title">形变成果</div>
                <el-checkbox
                  v-if="sortedProducts.length"
                  :model-value="allProductsSelected"
                  :indeterminate="productsSelectionIndeterminate"
                  @change="toggleAllProducts"
                >
                  全选
                </el-checkbox>
              </div>
              <el-checkbox-group v-model="selectedProductIds">
                <el-checkbox v-for="item in sortedProducts" :key="item.id" :label="item.id">
                  {{ item.product_name }}
                </el-checkbox>
              </el-checkbox-group>
              <el-empty v-if="!products.length" description="暂无成果图层" :image-size="54" />
            </div>

            <div class="layer-block">
              <div class="layer-title">DEM数据</div>
              <el-checkbox-group v-model="selectedDemIds">
                <el-checkbox v-for="item in demItems" :key="item.id" :label="item.id">
                  {{ item.dem_name }}
                </el-checkbox>
              </el-checkbox-group>
              <el-empty v-if="!demItems.length" description="暂无DEM数据" :image-size="54" />
            </div>

            <div class="layer-block">
              <div class="layer-title">剖面采样点数</div>
              <div class="sample-count-control">
                <el-input-number v-model="profileSampleCount" :min="2" :max="1000" :step="50" controls-position="right" />
                <el-button :disabled="profileVertices.length < 2 || profileSampling" @click="regenerateProfileSamples">
                  应用
                </el-button>
                <el-button @click="resetProfileSampleCount">默认300</el-button>
              </div>
            </div>

            <div class="layer-block">
              <div class="layer-title">点选时序取样窗口</div>
              <div class="sample-window-control">
                <el-radio-group v-model="pointSampleWindowMode" size="small">
                  <el-radio-button
                    v-for="option in POINT_SAMPLE_WINDOW_OPTIONS"
                    :key="option.value"
                    :label="option.value"
                  >
                    {{ option.label }}
                  </el-radio-button>
                </el-radio-group>
                <el-input-number
                  v-if="pointSampleWindowMode === 'custom'"
                  v-model="customPointSampleWindowSize"
                  size="small"
                  :min="1"
                  :max="25"
                  :step="1"
                  :precision="0"
                  controls-position="right"
                />
                <span class="sample-window-text">{{ pointSampleWindowText }}</span>
              </div>
            </div>

            <div class="layer-block">
              <div class="layer-title">CSV点位时序</div>
              <div class="csv-series-control">
                <input
                  ref="batchSeriesCsvInput"
                  class="csv-file-input"
                  type="file"
                  accept=".csv,text/csv"
                  @change="onBatchSeriesCsvChange"
                />
                <span v-if="batchSeriesCsvFile" class="file-count" :title="batchSeriesCsvFile.name">
                  {{ batchSeriesCsvFile.name }}
                </span>
                <el-button
                  type="primary"
                  :icon="Upload"
                  :disabled="!batchSeriesCsvFile || !productRasterItems.length"
                  :loading="batchSeriesExporting"
                  @click="exportBatchPointSeriesCsv"
                >
                  计算并导出CSV
                </el-button>
              </div>
            </div>
          </div>
        </div>
      </aside>

      <main class="profile-main">
        <div class="panel map-panel-box">
          <div class="panel-header">
            <h2 class="panel-title">地图剖线分析</h2>
            <div class="map-hints">
              <el-tag v-if="drawingProfile" type="success" effect="plain">单击添加节点，双击完成</el-tag>
              <el-tag v-else-if="pickingPoint" type="warning" effect="plain">单击栅格位置提取时序</el-tag>
              <el-tag v-else effect="plain">点选时序可读取形变成果栅格值</el-tag>
            </div>
          </div>
          <div class="profile-map-wrap">
            <div ref="mapEl" class="profile-map"></div>
            <div class="profile-map-tools">
              <button @click="fitProject">全局</button>
              <button :class="{ active: mapLayerState.boundary }" @click="toggleMapLayer('boundary')">边界</button>
              <button :class="{ active: mapLayerState.road }" @click="toggleMapLayer('road')">路网</button>
            </div>
            <div class="map-overlay-info">
              <span>已选形变图层 {{ selectedProductIds.length }}</span>
              <span>已选DEM {{ selectedDemIds.length }}</span>
              <span>可读TIF {{ activeRasterCount }}</span>
              <span>灰度预览 {{ rasterPreviewVisibleCount }}</span>
              <span>剖线节点 {{ profileVertices.length }}</span>
            </div>
          </div>
        </div>

        <div class="result-toolbar">
          <div class="result-summary">
            <span>成果查看</span>
            <strong>剖面 {{ profileSamples.length }} 点 / 时序 {{ selectedSeries.length }} 期</strong>
          </div>
          <div class="result-actions">
            <el-button type="primary" :icon="DataAnalysis" :disabled="!profileSamples.length" @click="openProfileDialog">
              剖面成果
            </el-button>
            <el-button :icon="DataLine" :disabled="!selectedSeries.length" @click="openSeriesDialog">
              点位时序
            </el-button>
          </div>
        </div>
      </main>
    </div>

    <el-dialog
      v-model="profileDialogVisible"
      class="result-window-dialog profile-result-dialog"
      width="820px"
      top="4vh"
      :modal="false"
      :show-close="false"
      :close-on-click-modal="false"
      draggable
      @opened="handleProfileDialogOpened"
    >
      <template #header="{ close }">
        <div class="result-titlebar">
          <span>时序TIFF剖面图</span>
          <button type="button" class="result-close" aria-label="关闭" @click="close">×</button>
        </div>
      </template>
      <h3 class="result-chart-title">时序TIFF剖面图</h3>
      <div class="dialog-chart-header">
        <div class="chart-actions">
          <el-button size="small" @click="toggleProfileFit">{{ profileFitEnabled ? '关闭平滑' : '开启平滑' }}</el-button>
          <el-button size="small" :disabled="!profileSamples.length" @click="exportProfileChart">导出图表</el-button>
          <el-button size="small" :disabled="!profileSamples.length" @click="exportProfileCsv">导出CSV</el-button>
          <el-button size="small" :disabled="!profileSamples.length" @click="setProfileYAxisMaxMultiplier(2)">右轴最大值 ×2</el-button>
          <el-input-number
            v-model="profileYAxisMaxInput"
            size="small"
            :precision="2"
            :step="0.01"
            :min="0"
            controls-position="right"
          />
          <el-button size="small" :disabled="!profileSamples.length" @click="applyProfileYAxisMax">应用右轴最大值</el-button>
        </div>
      </div>
      <div ref="profileChartEl" class="dialog-chart"></div>
      <div class="profile-dialog-footer">
        <div class="result-chart-caption">时序TIFF剖面图</div>
        <div class="profile-inline-stats">
          <span>剖面长度：{{ profileLengthKm.toFixed(2) }} km</span>
          <span>采样点：{{ profileSamples.length }}</span>
          <span>最大值：{{ profileStats.maxText }}</span>
          <span>最小值：{{ profileStats.minText }}</span>
        </div>
      </div>
    </el-dialog>

    <el-dialog
      v-model="seriesDialogVisible"
      class="result-window-dialog series-result-dialog"
      width="760px"
      top="8vh"
      :modal="false"
      :show-close="false"
      :close-on-click-modal="false"
      draggable
      @opened="handleSeriesDialogOpened"
    >
      <template #header="{ close }">
        <div class="result-titlebar">
          <span>{{ selectedPointTitle }}</span>
          <button type="button" class="result-close" aria-label="关闭" @click="close">×</button>
        </div>
      </template>
      <h3 class="result-chart-title">{{ selectedPointTitle }}</h3>
      <div class="dialog-chart-header">
        <div class="chart-actions">
          <span v-if="pickedSeriesPoint" class="series-meta">
            {{ pickedSeriesPoint.sampleWindowText || pointSampleWindowText }}
          </span>
          <el-button size="small" :disabled="!selectedSeries.length" @click="toggleSeriesFit">
            {{ seriesFitEnabled ? '关闭拟合平滑' : '开启拟合平滑' }}
          </el-button>
          <el-button size="small" :disabled="!selectedSeries.length" @click="exportSeriesChart">导出图表</el-button>
        </div>
      </div>
      <div v-if="pickedSeriesPoint && pointSeriesStats" class="series-stats">
        <span>有效期数 <strong>{{ pointSeriesStats.validCount }}/{{ pointSeriesStats.totalCount }}</strong></span>
        <span>最小值 <strong>{{ pointSeriesStats.minText }}</strong></span>
        <span>最大值 <strong>{{ pointSeriesStats.maxText }}</strong></span>
      </div>
      <div ref="seriesChartEl" class="dialog-chart"></div>
    </el-dialog>
  </section>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { fromArrayBuffer as loadGeoTiffFromArrayBuffer, Pool as GeoTiffPool } from 'geotiff'
import * as echarts from 'echarts'
import { Aim, Check, DataAnalysis, DataLine, Location, Refresh, Upload } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import Feature from 'ol/Feature'
import Map from 'ol/Map'
import View from 'ol/View'
import LineString from 'ol/geom/LineString'
import Point from 'ol/geom/Point'
import Polygon from 'ol/geom/Polygon'
import ImageLayer from 'ol/layer/Image'
import VectorLayer from 'ol/layer/Vector'
import ImageStatic from 'ol/source/ImageStatic'
import VectorSource from 'ol/source/Vector'
import { fromLonLat, toLonLat } from 'ol/proj'
import { Fill, Circle as CircleStyle, Stroke, Style, Text } from 'ol/style'
import { demApi, pointApi, productApi, profileAnalysisApi, projectApi } from '../api/insar'
import { createTiandituBoundaryLayer, createTiandituImageLayer, createTiandituRoadLayer } from '../map/tianditu'

const DEFAULT_POINT_SAMPLE_WINDOW_SIZE = 3
const POINT_SAMPLE_WINDOW_OPTIONS = [
  { label: '3×3均值', value: '3' },
  { label: '6×6均值', value: '6' },
  { label: '9×9均值', value: '9' },
  { label: '自定义', value: 'custom' }
]
const MAX_RASTER_PREVIEW_PER_KIND = 1
const DEFORMATION_UNIT = 'm'

const projects = ref([])
const products = ref([])
const demItems = ref([])
const points = ref([])
const selectedProductIds = ref([])
const selectedDemIds = ref([])
const selectedPoint = ref(null)
const selectedSeries = ref([])
const pickedSeriesPoint = ref(null)
const profileVertices = ref([])
const profileSamples = ref([])
const profileSampleCount = ref(300)
const profileFitEnabled = ref(true)
const seriesFitEnabled = ref(true)
const pointSampleWindowMode = ref(String(DEFAULT_POINT_SAMPLE_WINDOW_SIZE))
const customPointSampleWindowSize = ref(6)
const profileYAxisMaxInput = ref(0)
const profileYAxisMax = ref(null)
const profileSampling = ref(false)
const seriesSampling = ref(false)
const batchSeriesCsvFile = ref(null)
const batchSeriesCsvInput = ref()
const batchSeriesExporting = ref(false)
const rasterPreviewVisibleCount = ref(0)
const drawingProfile = ref(false)
const pickingPoint = ref(false)
const profileDialogVisible = ref(false)
const seriesDialogVisible = ref(false)
const mapEl = ref()
const profileChartEl = ref()
const seriesChartEl = ref()
const filters = reactive({
  projectId: undefined
})
const mapLayerState = reactive({
  boundary: false,
  road: false
})

let map
let pointSource
let contextSource
let profileSource
let boundaryLayer
let roadLayer
let rasterExtents = []
let rasterPreviewLayers = []
let rasterPreviewTimer
let rasterLayerRevision = 0
let rasterDecodePool
const rasterSampleCache = new globalThis.Map()
const rasterPreviewCache = new globalThis.Map()
const rasterAvailabilityCache = new globalThis.Map()
const PROFILE_PRODUCT_SG_WINDOW_SIZE = 7
const PROFILE_DEM_SG_WINDOW_SIZE = 9
const SERIES_SG_WINDOW_SIZE = 5
const PROFILE_SG_POLYNOMIAL_ORDER = 2
let profileChart
let seriesChart
let resizeHandler
let profileChartResizeObserver
let seriesChartResizeObserver

const riskColors = {
  NORMAL: '#21885b',
  ATTENTION: '#c49a1a',
  WARNING: '#d9822b',
  DANGER: '#d13d3d'
}

const currentProject = computed(() => projects.value.find((item) => item.id === filters.projectId))
const sortedProducts = computed(() => sortProductsByNameTime(products.value))
const sortedProductIds = computed(() => sortedProducts.value.map((item) => item.id))
const activeProducts = computed(() => sortedProducts.value.filter((item) => selectedProductIds.value.includes(item.id)))
const activeDems = computed(() => demItems.value.filter((item) => selectedDemIds.value.includes(item.id)))
const productRasterItems = computed(() => activeProducts.value
  .filter((item) => rasterUrl(item, 'product'))
  .map((item, order) => ({ item, kind: 'product', order })))
const selectedProductCount = computed(() => sortedProductIds.value.filter((id) => selectedProductIds.value.includes(id)).length)
const allProductsSelected = computed(() => sortedProductIds.value.length > 0 && selectedProductCount.value === sortedProductIds.value.length)
const productsSelectionIndeterminate = computed(() => selectedProductCount.value > 0 && selectedProductCount.value < sortedProductIds.value.length)
const activeRasterCount = computed(() => profileRasterItems().length)
const profileLength = computed(() => calculateLineLength(profileVertices.value))
const profileLengthKm = computed(() => metersToKilometers(profileLength.value))
const selectedPointTitle = computed(() => {
  if (pickedSeriesPoint.value) {
    return `点选时序 ${pickedSeriesPoint.value.lon.toFixed(6)}, ${pickedSeriesPoint.value.lat.toFixed(6)}`
  }
  if (!selectedPoint.value) return '点位时序曲线'
  return `${selectedPoint.value.point_code || ''} 时序曲线`
})
const profileStats = computed(() => {
  const productLayers = collectProfileLayers(profileSamples.value, 'productValues')
  const values = productLayers.length
    ? profileSamples.value
      .flatMap((sample) => productLayers.map((layer) => profileLayerValue(sample, 'productValues', layer.key)))
      .filter(Number.isFinite)
    : profileSamples.value.map((item) => item.deformation).filter(Number.isFinite)
  if (!values.length) {
    return { minText: '-', maxText: '-' }
  }
  return {
    minText: `${Math.min(...values).toFixed(2)} ${DEFORMATION_UNIT}`,
    maxText: `${Math.max(...values).toFixed(2)} ${DEFORMATION_UNIT}`
  }
})
const pointSeriesStats = computed(() => {
  const rasterRows = selectedSeries.value.filter((item) => Object.prototype.hasOwnProperty.call(item, 'rasterValue'))
  if (!rasterRows.length) return null
  const values = rasterRows.map((item) => item.rasterValue).filter(Number.isFinite)
  const unit = DEFORMATION_UNIT
  return {
    totalCount: rasterRows.length,
    validCount: values.length,
    minText: values.length ? `${Math.min(...values).toFixed(2)} ${unit}` : '-',
    maxText: values.length ? `${Math.max(...values).toFixed(2)} ${unit}` : '-'
  }
})
const pointSampleWindowSize = computed(() => {
  const value = pointSampleWindowMode.value === 'custom'
    ? customPointSampleWindowSize.value
    : pointSampleWindowMode.value
  return normalizePointSampleWindowSize(value)
})
const pointSampleWindowText = computed(() => `${pointSampleWindowSize.value}×${pointSampleWindowSize.value} 像元均值`)

onMounted(async () => {
  initMap()
  resizeHandler = () => {
    map?.updateSize()
    profileChart?.resize()
    seriesChart?.resize()
  }
  window.addEventListener('resize', resizeHandler)
  await loadProjects()
  await loadData()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeHandler)
  profileChartResizeObserver?.disconnect()
  seriesChartResizeObserver?.disconnect()
  profileChart?.dispose()
  seriesChart?.dispose()
  rasterLayerRevision += 1
  clearRasterPreviewLayers()
  rasterDecodePool?.destroy?.()
  map?.setTarget(undefined)
})

watch([points, profileVertices, selectedPoint], renderMapFeatures, { deep: true })
watch([selectedProductIds, selectedDemIds, products, demItems], () => {
  renderMapFeatures()
  renderRasterLayers()
  if (profileVertices.value.length >= 2) generateProfileSamples()
  if (!profileVertices.value.length) nextTick(fitProject)
}, { deep: true })
watch(profileSamples, () => nextTick(renderProfileChart), { deep: true })
watch(profileFitEnabled, () => nextTick(renderProfileChart))
watch(selectedSeries, () => nextTick(renderSeriesChart), { deep: true })
watch(seriesFitEnabled, () => nextTick(renderSeriesChart))
watch(currentProject, () => nextTick(fitProject), { deep: true })
watch(() => mapLayerState.boundary, (visible) => {
  boundaryLayer?.setVisible(visible)
})
watch(() => mapLayerState.road, (visible) => {
  roadLayer?.setVisible(visible)
})

async function loadProjects() {
  projects.value = await projectApi.list()
  if (!filters.projectId && projects.value.length) {
    filters.projectId = projects.value[0].id
  }
}

async function loadData() {
  if (!filters.projectId) return
  const [pointData, productData, demData] = await Promise.all([
    pointApi.list({ projectId: filters.projectId }),
    productApi.list(filters.projectId),
    demApi.list(filters.projectId)
  ])
  points.value = pointData
  products.value = productData
  demItems.value = demData
  selectedProductIds.value = []
  selectedDemIds.value = []
  selectedProductIds.value = await defaultSelectedProductIds(productData)
  selectedPoint.value = null
  pickedSeriesPoint.value = null
  selectedSeries.value = []
  profileVertices.value = []
  profileSamples.value = []
  profileYAxisMaxInput.value = 0
  profileYAxisMax.value = null
  drawingProfile.value = false
  pickingPoint.value = false
  await nextTick()
  renderMapFeatures()
  renderRasterLayers()
  renderProfileChart()
  renderSeriesChart()
  fitProject()
}

function initMap() {
  pointSource = new VectorSource()
  contextSource = new VectorSource()
  profileSource = new VectorSource()
  boundaryLayer = createTiandituBoundaryLayer({ visible: mapLayerState.boundary, zIndex: 6 })
  roadLayer = createTiandituRoadLayer({ visible: mapLayerState.road, zIndex: 7 })

  map = new Map({
    target: mapEl.value,
    layers: [
      createTiandituImageLayer(),
      boundaryLayer,
      roadLayer,
      new VectorLayer({ source: contextSource, style: contextStyle, zIndex: 10 }),
      new VectorLayer({ source: profileSource, style: profileStyle, zIndex: 11 }),
      new VectorLayer({ source: pointSource, style: pointStyle, zIndex: 12 })
    ],
    view: new View({
      center: fromLonLat([110.52, 30.78]),
      zoom: 10
    })
  })

  map.on('singleclick', handleMapClick)
  map.on('dblclick', handleMapDoubleClick)
}

function handleMapClick(event) {
  if (drawingProfile.value) {
    profileVertices.value = [...profileVertices.value, toLonLat(event.coordinate)]
    profileSamples.value = []
    renderMapFeatures()
    return
  }

  if (pickingPoint.value) {
    pickRasterTimeSeries(toLonLat(event.coordinate))
    return
  }

  const feature = map.forEachFeatureAtPixel(event.pixel, (item) => item)
  if (feature?.get('kind') === 'point') {
    loadPointSeries(feature.get('point'))
  }
}

function handleMapDoubleClick(event) {
  if (!drawingProfile.value) return
  event.preventDefault()
  finishProfileDraw()
}

function startProfileDraw() {
  profileVertices.value = []
  profileSamples.value = []
  profileYAxisMaxInput.value = 0
  profileYAxisMax.value = null
  drawingProfile.value = true
  pickingPoint.value = false
  ElMessage.success('进入剖线绘制模式')
}

async function finishProfileDraw() {
  if (profileVertices.value.length < 2) {
    ElMessage.warning('至少绘制两个节点')
    return
  }
  drawingProfile.value = false
  await generateProfileSamples()
  if (profileSamples.value.length) openProfileDialog()
}

function togglePickPoint() {
  if (!productRasterItems.value.length) {
    ElMessage.warning('当前项目没有可用于点选时序的形变成果 TIF')
    return
  }
  pickingPoint.value = !pickingPoint.value
  drawingProfile.value = false
  if (pickingPoint.value) {
    ElMessage.success('已进入点选时序模式，请在地图上单击一个栅格位置')
  }
}

async function resetAnalysis() {
  profileVertices.value = []
  profileSamples.value = []
  pickedSeriesPoint.value = null
  selectedPoint.value = null
  selectedSeries.value = []
  drawingProfile.value = false
  pickingPoint.value = false
  selectedProductIds.value = []
  selectedDemIds.value = []
  selectedProductIds.value = await defaultSelectedProductIds(products.value)
  mapLayerState.boundary = false
  mapLayerState.road = false
  profileYAxisMaxInput.value = 0
  profileYAxisMax.value = null
  profileDialogVisible.value = false
  seriesDialogVisible.value = false
  batchSeriesCsvFile.value = null
  if (batchSeriesCsvInput.value) {
    batchSeriesCsvInput.value.value = ''
  }
  renderProfileChart()
  renderMapFeatures()
}

async function regenerateProfileSamples() {
  await generateProfileSamples()
  if (profileSamples.value.length) openProfileDialog()
}

async function resetProfileSampleCount() {
  profileSampleCount.value = 300
  if (profileVertices.value.length >= 2) {
    await regenerateProfileSamples()
  }
}

function onBatchSeriesCsvChange(event) {
  batchSeriesCsvFile.value = event.target?.files?.[0] || null
}

async function exportBatchPointSeriesCsv() {
  if (!batchSeriesCsvFile.value) {
    ElMessage.warning('请选择CSV点位文件')
    return
  }
  const rasterItems = productRasterItems.value
  if (!rasterItems.length) {
    ElMessage.warning('请先选择形变成果 TIF')
    return
  }

  batchSeriesExporting.value = true
  try {
    const formData = new FormData()
    formData.append('file', batchSeriesCsvFile.value)
    formData.append('productIds', rasterItems.map(({ item }) => item.id).join(','))
    formData.append('windowSize', String(pointSampleWindowSize.value))
    const payload = await profileAnalysisApi.pointTimeSeriesCsv(formData)
    const blob = payload instanceof Blob
      ? payload
      : new Blob([payload], { type: 'text/csv;charset=utf-8;' })
    const url = URL.createObjectURL(blob)
    downloadUrl(url, `point-timeseries-${Date.now()}.csv`)
    setTimeout(() => URL.revokeObjectURL(url), 0)
    ElMessage.success('点位时序CSV已生成')
  } catch (error) {
    console.error(error)
    ElMessage.error(await resolveRequestErrorMessage(error, '点位时序CSV生成失败'))
  } finally {
    batchSeriesExporting.value = false
  }
}

async function resolveRequestErrorMessage(error, fallback) {
  const data = error?.response?.data
  if (data instanceof Blob) {
    try {
      const text = await data.text()
      const payload = JSON.parse(text)
      return payload?.message || fallback
    } catch {
      return fallback
    }
  }
  return error?.message || fallback
}

function toggleMapLayer(key) {
  mapLayerState[key] = !mapLayerState[key]
}

async function defaultSelectedProductIds(items) {
  for (const product of sortProductsByNameTime(items)) {
    const url = rasterUrl(product, 'product')
    if (url && await isRasterUrlReadable(url)) {
      return [product.id]
    }
  }
  return []
}

async function isRasterUrlReadable(url) {
  if (rasterAvailabilityCache.has(url)) return rasterAvailabilityCache.get(url)
  try {
    const response = await fetch(url, { method: 'HEAD', cache: 'no-store' })
    const available = response.ok
    rasterAvailabilityCache.set(url, available)
    return available
  } catch {
    rasterAvailabilityCache.set(url, false)
    return false
  }
}

async function loadPointSeries(point) {
  pickedSeriesPoint.value = null
  selectedPoint.value = point
  const result = await pointApi.timeseries(point.id)
  selectedSeries.value = sortTimeSeriesByProductDate(result.series || [])
  pickingPoint.value = false
  if (selectedSeries.value.length) openSeriesDialog()
}

async function pickRasterTimeSeries(coordinate) {
  if (seriesSampling.value) return
  const rasterItems = productRasterItems.value
  if (!rasterItems.length) {
    ElMessage.warning('当前项目没有可用于点选时序的形变成果 TIF')
    return
  }

  seriesSampling.value = true
  try {
    const result = await profileAnalysisApi.pointTimeSeries({
      lon: coordinate[0],
      lat: coordinate[1],
      productIds: rasterItems.map(({ item }) => item.id),
      productId: rasterItems[0]?.item?.id ?? null,
      windowSize: pointSampleWindowSize.value
    })
    const rows = normalizeRasterTimeSeriesRows(Array.isArray(result?.series) ? result.series : [])
    const validRows = rows.filter((item) => Number.isFinite(item.rasterValue))
    pickedSeriesPoint.value = {
      lon: coordinate[0],
      lat: coordinate[1],
      sampleWindowSize: result?.windowSize || pointSampleWindowSize.value,
      sampleWindowText: result?.sampleWindowText || pointSampleWindowText.value
    }
    selectedPoint.value = null
    selectedSeries.value = sortTimeSeriesByProductDate(rows)
    pickingPoint.value = false
    renderMapFeatures()

    if (validRows.length) {
      ElMessage.success(`已提取 ${validRows.length} 期形变成果`)
      openSeriesDialog()
    } else {
      ElMessage.warning('该位置未落在任何形变成果 TIF 的有效像元内')
    }
  } catch (error) {
    console.error(error)
    ElMessage.error(error?.message || '点选时序栅格取样失败')
  } finally {
    seriesSampling.value = false
  }
}

function openProfileDialog() {
  profileDialogVisible.value = true
}

function openSeriesDialog() {
  seriesDialogVisible.value = true
}

function toggleProfileFit() {
  profileFitEnabled.value = !profileFitEnabled.value
}

function toggleSeriesFit() {
  seriesFitEnabled.value = !seriesFitEnabled.value
}

function toggleAllProducts(checked) {
  selectedProductIds.value = checked ? [...sortedProductIds.value] : []
}

function normalizePointSampleWindowSize(value) {
  const number = Math.round(Number(value))
  if (!Number.isFinite(number)) return DEFAULT_POINT_SAMPLE_WINDOW_SIZE
  return Math.max(1, Math.min(25, number))
}

function setProfileYAxisMaxMultiplier(multiplier) {
  const max = calculateProfileRightAxisMax()
  if (!Number.isFinite(max) || max <= 0) return
  profileYAxisMaxInput.value = Number((max * multiplier).toFixed(2))
  applyProfileYAxisMax()
}

function applyProfileYAxisMax() {
  const value = Number(profileYAxisMaxInput.value)
  profileYAxisMax.value = Number.isFinite(value) && value > 0 ? value : null
  nextTick(renderProfileChart)
}

function calculateProfileRightAxisMax() {
  const samples = profileSamples.value
  const demLayers = collectProfileLayers(samples, 'demValues')
  const layers = demLayers.length ? demLayers : collectProfileLayers(samples, 'productValues')
  const field = demLayers.length ? 'demValues' : 'productValues'
  const values = samples
    .flatMap((sample) => layers.map((layer) => profileLayerValue(sample, field, layer.key)))
    .filter(Number.isFinite)
    .map(Math.abs)
  return values.length ? Math.max(...values) : null
}

function handleProfileDialogOpened() {
  renderProfileChart()
  profileChart?.resize()
  profileChartResizeObserver?.disconnect()
  profileChartResizeObserver = observeChartResize(profileChartEl, () => profileChart?.resize())
}

function handleSeriesDialogOpened() {
  renderSeriesChart()
  seriesChart?.resize()
  seriesChartResizeObserver?.disconnect()
  seriesChartResizeObserver = observeChartResize(seriesChartEl, () => seriesChart?.resize())
}

function observeChartResize(target, callback) {
  if (!target.value || typeof ResizeObserver === 'undefined') return null
  const observer = new ResizeObserver(() => {
    nextTick(callback)
  })
  observer.observe(target.value)
  return observer
}

function normalizeRasterTimeSeriesRows(rows) {
  return rows.map((row) => {
    const value = row.rasterValue === null || typeof row.rasterValue === 'undefined'
      ? null
      : finiteOrNull(row.rasterValue)
    const dateInfo = extractRasterTimeInfo(row)
    const fallbackDate = row.acquisition_date || row.acquisitionDate || row.observation_end || row.observationEnd || row.create_time || row.createTime
    const fallbackDateInfo = extractDateInfo(fallbackDate)
    return {
      ...row,
      date: dateInfo?.shortLabel || fallbackDateInfo?.shortLabel || formatDateYYMMDD(row.date) || '',
      timeSortKey: dateInfo?.key ?? fallbackDateInfo?.key ?? extractDateSortKey(row.date),
      rasterValue: value,
      cumulative: value,
      unit: DEFORMATION_UNIT,
      sampleWindowSize: row.sampleWindowSize || pointSampleWindowSize.value,
      sampleWindowText: row.sampleWindowText || pointSampleWindowText.value
    }
  })
}

function extractRasterTimeInfo(row) {
  const candidates = [
    row.product_name,
    row.productName,
    row.file_name,
    row.fileName,
    row.tif_path,
    row.tifPath
  ]
  for (const value of candidates) {
    const info = extractDateInfo(value)
    if (info) return info
  }
  return null
}

function renderMapFeatures() {
  if (!pointSource || !contextSource || !profileSource) return
  pointSource.clear()
  contextSource.clear()
  profileSource.clear()

  addExtentFeature(currentProject.value, 'project', currentProject.value?.project_name)
  activeProducts.value.forEach((item) => addExtentFeature(item, 'product', item.product_name))
  activeDems.value.forEach((item) => addExtentFeature(item, 'dem', item.dem_name))

  points.value.forEach((point) => {
    const lon = Number(point.lon)
    const lat = Number(point.lat)
    if (!Number.isFinite(lon) || !Number.isFinite(lat)) return
    const feature = new Feature({
      geometry: new Point(fromLonLat([lon, lat])),
      kind: 'point',
      point
    })
    pointSource.addFeature(feature)
  })

  if (profileVertices.value.length) {
    const line = new Feature({
      geometry: new LineString(profileVertices.value.map((item) => fromLonLat(item))),
      kind: 'profile-line'
    })
    profileSource.addFeature(line)
    profileVertices.value.forEach((item, index) => {
      profileSource.addFeature(new Feature({
        geometry: new Point(fromLonLat(item)),
        kind: 'profile-vertex',
        index: index + 1
      }))
    })
  }

  if (pickedSeriesPoint.value) {
    profileSource.addFeature(new Feature({
      geometry: new Point(fromLonLat([pickedSeriesPoint.value.lon, pickedSeriesPoint.value.lat])),
      kind: 'picked-series'
    }))
  }
}

function renderRasterLayers() {
  if (!map) return
  rasterLayerRevision += 1
  const revision = rasterLayerRevision
  clearRasterPreviewLayers()
  rasterExtents = []
  const rasterItems = profileRasterItems()
  rasterItems.forEach(({ item, kind }) => {
    collectMetadataRasterExtent(item, revision)
  })
  scheduleRasterPreviewLayers(rasterPreviewItems(rasterItems), revision)
}

function clearRasterPreviewLayers() {
  if (rasterPreviewTimer) {
    clearTimeout(rasterPreviewTimer)
    rasterPreviewTimer = undefined
  }
  if (map) {
    rasterPreviewLayers.forEach((layer) => map.removeLayer(layer))
  }
  rasterPreviewLayers = []
  rasterPreviewVisibleCount.value = 0
}

function rasterUrl(item, kind) {
  const raw = kind === 'dem' ? item?.dem_path : item?.tif_path
  if (!raw || !/\.tiff?($|[?#])/i.test(String(raw))) return null
  return normalizeAssetUrl(raw)
}

function normalizeAssetUrl(path) {
  const text = String(path || '').trim()
  if (!text) return ''
  if (/^https?:\/\//i.test(text)) return text
  return text.startsWith('/') ? text : `/${text}`
}

function collectMetadataRasterExtent(item, revision) {
  if (revision !== rasterLayerRevision) return
  const metadataExtent = geographicExtentFromItem(item)
  if (metadataExtent) {
    rasterExtents.push(projectGeographicExtent(metadataExtent))
    if (!profileVertices.value.length) fitProject()
  }
}

function scheduleRasterPreviewLayers(items, revision) {
  rasterPreviewTimer = setTimeout(() => {
    rasterPreviewTimer = undefined
    renderRasterPreviewLayers(items, revision)
  }, 800)
}

function rasterPreviewItems(items) {
  const counts = new globalThis.Map()
  return items.filter((item) => {
    const count = counts.get(item.kind) || 0
    if (count >= MAX_RASTER_PREVIEW_PER_KIND) return false
    counts.set(item.kind, count + 1)
    return true
  })
}

async function renderRasterPreviewLayers(items, revision) {
  for (const rasterItem of items) {
    if (revision !== rasterLayerRevision) return
    await waitForPreviewIdle()
    await collectRasterPreviewLayer(rasterItem, revision)
  }
}

async function collectRasterPreviewLayer({ item, kind, order = 0 }, revision) {
  try {
    const preview = await loadRasterPreview(item, kind)
    if (revision !== rasterLayerRevision || !map || !preview?.url || !preview?.extent) return
    const layer = new ImageLayer({
      source: new ImageStatic({
        url: preview.url,
        imageExtent: preview.extent
      }),
      opacity: kind === 'dem' ? 0.52 : 0.72,
      zIndex: kind === 'dem' ? 20 : 1000 - order
    })
    layer.set('kind', `${kind}-preview`)
    layer.set('rasterKind', kind)
    layer.set('rasterId', item.id)
    rasterPreviewLayers.push(layer)
    map.addLayer(layer)
    rasterPreviewVisibleCount.value = rasterPreviewLayers.length
    rasterExtents.push(preview.extent)
    if (!profileVertices.value.length && !contextProjectedExtent()) {
      fitProject()
    }
  } catch (error) {
    console.warn('GeoTIFF preview unavailable:', error)
  }
}

async function loadRasterPreview(item, kind) {
  const url = rasterUrl(item, kind)
  if (!url) return null
  const key = `${kind}-preview-${url}`
  if (rasterPreviewCache.has(key)) return rasterPreviewCache.get(key)

  const previewPromise = loadRasterPreviewFromSampler({ item, kind })
    .catch((error) => {
      rasterPreviewCache.delete(key)
      throw error
    })

  rasterPreviewCache.set(key, previewPromise)
  return previewPromise
}

async function loadRasterPreviewFromSampler(rasterItem) {
  const sampler = await loadRasterSampler(rasterItem)
  if (!sampler?.image || !sampler?.extent) return null
  const size = previewRasterSize(sampler.width, sampler.height, 192)
  const values = await sampler.image.readRasters({
    samples: [0],
    interleave: true,
    width: size.width,
    height: size.height,
    resampleMethod: 'bilinear',
    pool: getRasterDecodePool()
  })
  const pixels = buildRasterPreviewPixels(values, size.width, size.height, sampler.noData)
  if (!pixels) return null
  return {
    url: buildRasterPreviewDataUrl(pixels.buffer, size.width, size.height),
    extent: projectGeographicExtent(sampler.extent)
  }
}

function waitForPreviewIdle() {
  return new Promise((resolve) => setTimeout(resolve, 80))
}

function getRasterDecodePool() {
  if (!rasterDecodePool) {
    rasterDecodePool = new GeoTiffPool(1)
  }
  return rasterDecodePool
}

function buildRasterPreviewDataUrl(pixelBuffer, width, height) {
  if (!pixelBuffer || width <= 0 || height <= 0) return null
  const canvas = document.createElement('canvas')
  canvas.width = width
  canvas.height = height
  const context = canvas.getContext('2d')
  const imageData = new ImageData(new Uint8ClampedArray(pixelBuffer), width, height)
  context.putImageData(imageData, 0, 0)
  return canvas.toDataURL('image/png')
}

function previewRasterSize(width, height, maxSize) {
  const safeWidth = Math.max(1, Number(width) || 1)
  const safeHeight = Math.max(1, Number(height) || 1)
  const scale = Math.min(1, maxSize / Math.max(safeWidth, safeHeight))
  return {
    width: Math.max(1, Math.round(safeWidth * scale)),
    height: Math.max(1, Math.round(safeHeight * scale))
  }
}

function buildRasterPreviewPixels(values, width, height, noData) {
  if (!values?.length || width <= 0 || height <= 0) return null
  const stats = []
  const stride = Math.max(1, Math.floor(values.length / 50000))
  for (let index = 0; index < values.length; index += stride) {
    const value = normalizeRasterValue(values[index], noData)
    if (Number.isFinite(value)) stats.push(value)
  }
  if (!stats.length) return null

  stats.sort((a, b) => a - b)
  const low = percentile(stats, 0.02)
  let high = percentile(stats, 0.98)
  if (!Number.isFinite(low) || !Number.isFinite(high)) return null
  if (high <= low) high = low + 1

  const pixels = new Uint8ClampedArray(width * height * 4)
  const range = high - low
  for (let index = 0; index < width * height; index += 1) {
    const target = index * 4
    const value = normalizeRasterValue(values[index], noData)
    if (!Number.isFinite(value)) {
      pixels[target + 3] = 0
      continue
    }
    const ratio = Math.max(0, Math.min(1, (value - low) / range))
    const gray = Math.round(ratio * 255)
    pixels[target] = gray
    pixels[target + 1] = gray
    pixels[target + 2] = gray
    pixels[target + 3] = 205
  }
  return pixels
}

function percentile(sortedValues, ratio) {
  if (!sortedValues.length) return null
  const index = Math.max(0, Math.min(sortedValues.length - 1, Math.round((sortedValues.length - 1) * ratio)))
  return sortedValues[index]
}

function addExtentFeature(item, kind, label) {
  const coords = extentCoordinates(item)
  if (!coords) return
  const feature = new Feature({
    geometry: new Polygon([coords.map((coord) => fromLonLat(coord))]),
    kind,
    label
  })
  contextSource.addFeature(feature)
}

function extentCoordinates(item) {
  if (!item) return null
  const minLon = Number(item.min_lon)
  const maxLon = Number(item.max_lon)
  const minLat = Number(item.min_lat)
  const maxLat = Number(item.max_lat)
  if (![minLon, maxLon, minLat, maxLat].every(Number.isFinite) || minLon >= maxLon || minLat >= maxLat) {
    return null
  }
  return [
    [minLon, minLat],
    [maxLon, minLat],
    [maxLon, maxLat],
    [minLon, maxLat],
    [minLon, minLat]
  ]
}

function pointStyle(feature) {
  const point = feature.get('point')
  const selected = selectedPoint.value?.id === point?.id
  const color = riskColors[point?.risk_level] || '#607080'
  return new Style({
    image: new CircleStyle({
      radius: selected ? 9 : 7,
      fill: new Fill({ color }),
      stroke: new Stroke({ color: '#ffffff', width: selected ? 3 : 2 })
    }),
    text: selected
      ? new Text({
          text: point?.point_code || '',
          offsetY: -18,
          fill: new Fill({ color: '#1d2b36' }),
          stroke: new Stroke({ color: '#ffffff', width: 3 }),
          font: '12px Microsoft YaHei, Arial'
        })
      : undefined
  })
}

function contextStyle(feature) {
  const kind = feature.get('kind')
  const styleMap = {
    project: { stroke: '#0f7b6c', fill: 'rgba(15, 123, 108, 0.06)', width: 3 },
    product: { stroke: '#d9822b', fill: 'rgba(217, 130, 43, 0.08)', width: 2 },
    dem: { stroke: '#2f80ed', fill: 'rgba(47, 128, 237, 0.06)', width: 2 }
  }
  const style = styleMap[kind] || styleMap.project
  return new Style({
    stroke: new Stroke({ color: style.stroke, width: style.width, lineDash: kind === 'project' ? undefined : [8, 5] }),
    fill: new Fill({ color: style.fill }),
    text: new Text({
      text: feature.get('label') || '',
      overflow: true,
      offsetY: kind === 'project' ? -12 : 12,
      fill: new Fill({ color: style.stroke }),
      stroke: new Stroke({ color: '#ffffff', width: 3 }),
      font: '12px Microsoft YaHei, Arial'
    })
  })
}

function profileStyle(feature) {
  if (feature.get('kind') === 'picked-series') {
    return new Style({
      image: new CircleStyle({
        radius: 8,
        fill: new Fill({ color: '#ffffff' }),
        stroke: new Stroke({ color: '#7c3aed', width: 3 })
      }),
      text: new Text({
        text: '时序点',
        offsetY: -18,
        fill: new Fill({ color: '#3b2176' }),
        stroke: new Stroke({ color: '#ffffff', width: 3 }),
        font: '12px Microsoft YaHei, Arial'
      })
    })
  }
  if (feature.get('kind') === 'profile-vertex') {
    return new Style({
      image: new CircleStyle({
        radius: 7,
        fill: new Fill({ color: '#ffffff' }),
        stroke: new Stroke({ color: '#0f7b6c', width: 3 })
      }),
      text: new Text({
        text: String(feature.get('index')),
        fill: new Fill({ color: '#0f7b6c' }),
        font: 'bold 11px Arial'
      })
    })
  }
  return new Style({
    stroke: new Stroke({ color: '#0f7b6c', width: 4 })
  })
}

function fitProject() {
  if (!map) return
  const rasterExtent = mergeExtents(rasterExtents)
  if (rasterExtent) {
    fitExtent(rasterExtent)
    return
  }

  const contextExtent = contextProjectedExtent()
  if (contextExtent) {
    fitExtent(contextExtent)
    return
  }

  const firstPoint = points.value.find((item) => Number.isFinite(Number(item.lon)) && Number.isFinite(Number(item.lat)))
  if (firstPoint) {
    map.getView().animate({
      center: fromLonLat([Number(firstPoint.lon), Number(firstPoint.lat)]),
      zoom: 11,
      duration: 350
    })
  }
}

function contextProjectedExtent() {
  return projectedExtentFromItem(currentProject.value) ||
    mergeExtents([
      ...activeProducts.value.map(projectedExtentFromItem),
      ...activeDems.value.map(projectedExtentFromItem)
    ].filter(Boolean))
}

function projectedExtentFromItem(item) {
  const coords = extentCoordinates(item)
  if (!coords) return null
  return projectGeographicExtent([coords[0][0], coords[0][1], coords[2][0], coords[2][1]])
}

function projectGeographicExtent(extent) {
  if (!extent) return null
  const [minLon, minLat, maxLon, maxLat] = extent
  const projected = [
    [minLon, minLat],
    [maxLon, minLat],
    [maxLon, maxLat],
    [minLon, maxLat]
  ].map((coord) => fromLonLat(coord))
  const xs = projected.map((item) => item[0])
  const ys = projected.map((item) => item[1])
  return [Math.min(...xs), Math.min(...ys), Math.max(...xs), Math.max(...ys)]
}

function mergeExtents(extents) {
  const valid = extents.filter((extent) => Array.isArray(extent) && extent.length === 4 && extent.every(Number.isFinite))
  if (!valid.length) return null
  return [
    Math.min(...valid.map((item) => item[0])),
    Math.min(...valid.map((item) => item[1])),
    Math.max(...valid.map((item) => item[2])),
    Math.max(...valid.map((item) => item[3]))
  ]
}

function fitExtent(extent) {
  map.getView().fit(extent, {
    padding: [50, 50, 50, 50],
    duration: 350,
    maxZoom: 13
  })
}

async function generateProfileSamples() {
  if (profileVertices.value.length < 2 || profileSampling.value) return
  const rasterItems = profileRasterItems()
  if (!rasterItems.length) {
    profileSamples.value = []
    ElMessage.warning('请先选择可读取的形变 GeoTIFF 或 DEM 文件')
    return
  }

  profileSampling.value = true
  try {
    const backendSampled = await generateBackendProfileSamples()
    if (backendSampled) {
      return
    }

    const lineSamples = buildLineSamplePoints()
    const samplers = (await Promise.all(rasterItems.map(loadRasterSampler))).filter(Boolean)
    if (!lineSamples.length || !samplers.length) {
      profileSamples.value = []
      ElMessage.warning('当前剖线没有可用的栅格采样数据')
      return
    }

    const sampledRasters = await Promise.all(samplers.map(async (sampler) => ({
      sampler,
      values: await sampleRasterValues(sampler, lineSamples)
    })))
    const rows = []
    for (let index = 0; index < lineSamples.length; index += 1) {
      const sample = lineSamples[index]
      const productValues = []
      const demValues = []
      sampledRasters.forEach(({ sampler, values }) => {
        const value = values[index]
        const target = sampler.kind === 'dem' ? demValues : productValues
        target.push({
          key: sampler.key,
          label: sampler.label,
          unit: sampler.unit,
          value
        })
      })
      const deformation = averageRasterValue(productValues)
      const elevation = averageRasterValue(demValues)
      rows.push({
        sampleCode: `S${String(index + 1).padStart(3, '0')}`,
        offset: sample.offset,
        lon: sample.coordinate[0],
        lat: sample.coordinate[1],
        productValues,
        demValues,
        deformation,
        elevation,
        distanceText: formatDistance(sample.offset),
        deformationText: formatRasterValue(deformation, DEFORMATION_UNIT),
        elevationText: formatRasterValue(elevation, 'm')
      })
    }

    const hasValue = rows.some((item) => (
      item.productValues.some((value) => Number.isFinite(value.value)) ||
      item.demValues.some((value) => Number.isFinite(value.value))
    ))
    profileSamples.value = rows
    if (hasValue) {
      ElMessage.success('剖面已按栅格数据生成')
    } else {
      ElMessage.warning('剖线未穿过已选 GeoTIFF/DEM 的有效像元')
    }
  } catch (error) {
    console.error(error)
    profileSamples.value = []
    ElMessage.error(error?.message || '剖面栅格取样失败')
  } finally {
    profileSampling.value = false
  }
}

async function generateBackendProfileSamples() {
  const selectedProducts = activeProducts.value.filter((item) => rasterUrl(item, 'product'))
  const selectedDems = activeDems.value.filter((item) => rasterUrl(item, 'dem'))
  if (!selectedProducts.length && !selectedDems.length) return false

  try {
    const result = await profileAnalysisApi.sample({
      line: profileVertices.value,
      productIds: selectedProducts.map((item) => item.id),
      demIds: selectedDems.map((item) => item.id),
      productId: selectedProducts[0]?.id ?? null,
      demId: selectedDems[0]?.id ?? null,
      sampleCount: profileSampleCount.value
    })
    const samples = Array.isArray(result?.samples) ? result.samples : []
    if (!samples.length) return false

    profileSamples.value = samples.map((sample, index) => {
      const deformation = finiteOrNull(sample.deformation)
      const elevation = finiteOrNull(sample.elevation)
      const productValues = normalizeBackendLayerValues(sample.productValues, selectedProducts, 'product', deformation)
      const demValues = normalizeBackendLayerValues(sample.demValues, selectedDems, 'dem', elevation)
      return {
        sampleCode: `S${String(index + 1).padStart(3, '0')}`,
        offset: Number(sample.distance) || 0,
        lon: Number(sample.lon),
        lat: Number(sample.lat),
        productValues,
        demValues,
        deformation,
        elevation,
        distanceText: formatDistance(Number(sample.distance) || 0),
        deformationText: formatRasterValue(deformation, DEFORMATION_UNIT),
        elevationText: formatRasterValue(elevation, 'm')
      }
    })

    const hasValue = profileSamples.value.some((item) => (
      item.productValues.some((value) => Number.isFinite(value.value)) ||
      item.demValues.some((value) => Number.isFinite(value.value))
    ))
    if (hasValue) {
      ElMessage.success(`剖面已生成：${selectedProducts.length} 个成果TIF，${selectedDems.length} 个DEM`)
    } else {
      ElMessage.warning('后端采样完成，但剖线未穿过已选 GeoTIFF/DEM 的有效像元')
    }
    return true
  } catch (error) {
    console.warn('后端剖面采样不可用，回退到前端采样:', error)
    return false
  }
}

function normalizeBackendLayerValues(values, selectedItems, kind, fallbackValue) {
  if (Array.isArray(values) && values.length) {
    return values.map((item, index) => {
      const selected = selectedItems.find((target) => String(target.id) === String(item.id)) || selectedItems[index]
      return {
        key: item.key || `${kind}-${item.id ?? selected?.id ?? index}`,
        label: profileLayerDisplayName(kind, selected, item.label || `${kind}${item.id ?? index + 1}`, index),
        unit: kind === 'dem' ? 'm' : DEFORMATION_UNIT,
        value: finiteOrNull(item.value)
      }
    })
  }
  if (!selectedItems.length) return []
  const selected = selectedItems[0]
  return [{
    key: `${kind}-${selected.id}`,
    label: profileLayerDisplayName(kind, selected, `${kind}${selected.id}`, 0),
    unit: kind === 'dem' ? 'm' : DEFORMATION_UNIT,
    value: fallbackValue
  }]
}

function profileLayerDisplayName(kind, item, fallback, index = 0) {
  if (kind === 'dem') return index ? `dem${index + 1}` : 'dem'
  const candidates = [
    item?.file_name,
    item?.fileName,
    item?.product_name,
    item?.productName,
    item?.tif_path,
    item?.tifPath,
    fallback
  ]
  for (const value of candidates) {
    const shortLabel = extractDateInfo(value)?.shortLabel
    if (shortLabel) return shortLabel
  }
  return String(fallback || `tif${index + 1}`)
}

function profileRasterItems() {
  return [
    ...activeProducts.value.map((item, order) => ({ item, kind: 'product', order })),
    ...activeDems.value.map((item, order) => ({ item, kind: 'dem', order }))
  ].filter(({ item, kind }) => rasterUrl(item, kind))
}

function buildLineSamplePoints() {
  const length = profileLength.value
  if (!Number.isFinite(length) || length <= 0) return []
  const count = profileSampleCount.value
  return Array.from({ length: count }, (_, index) => {
    const offset = count === 1 ? 0 : (length * index) / (count - 1)
    return {
      offset,
      coordinate: interpolateLineCoordinate(profileVertices.value, offset)
    }
  })
}

function interpolateLineCoordinate(line, distance) {
  const originLat = line[0][1]
  let accumulated = 0
  for (let index = 0; index < line.length - 1; index += 1) {
    const start = line[index]
    const end = line[index + 1]
    const a = toLocalMeters(start, originLat)
    const b = toLocalMeters(end, originLat)
    const segmentLength = Math.hypot(b.x - a.x, b.y - a.y)
    if (!segmentLength) continue
    if (accumulated + segmentLength >= distance) {
      const ratio = Math.max(0, Math.min(1, (distance - accumulated) / segmentLength))
      return [
        start[0] + (end[0] - start[0]) * ratio,
        start[1] + (end[1] - start[1]) * ratio
      ]
    }
    accumulated += segmentLength
  }
  return line[line.length - 1]
}

async function loadRasterSampler({ item, kind, order = 0 }, options = {}) {
  const url = rasterUrl(item, kind)
  if (!url) return null
  const key = `${kind}-${url}`
  if (rasterSampleCache.has(key)) return rasterSampleCache.get(key)

  const samplerPromise = fetchGeoTiff(url)
    .then(async (tiff) => {
      const image = await tiff.getImage()
      const width = image.getWidth()
      const height = image.getHeight()
      const extent = sampleExtentForImage(item, image)
      if (!extent) {
        throw new Error(`${item.product_name || item.dem_name || url} 缺少可用于剖面采样的经纬度范围`)
      }
      const noData = Number(image.getGDALNoData?.())
      const sampler = {
        key,
        kind,
        label: profileLayerDisplayName(kind, item, item.product_name || item.dem_name || key, order),
        unit: kind === 'dem' ? 'm' : DEFORMATION_UNIT,
        image,
        width,
        height,
        extent,
        noData: Number.isFinite(noData) ? noData : null,
        values: null
      }
      return sampler
    })
    .catch((error) => {
      rasterSampleCache.delete(key)
      throw error
    })
  rasterSampleCache.set(key, samplerPromise)
  const sampler = await samplerPromise
  return options.metadataOnly ? sampler : sampler
}

async function fetchGeoTiff(url) {
  const response = await fetch(url, { cache: 'force-cache' })
  if (!response.ok) {
    throw new Error(`GeoTIFF 文件读取失败：${response.status} ${response.statusText}`)
  }
  const buffer = await response.arrayBuffer()
  return loadGeoTiffFromArrayBuffer(buffer)
}

function sampleExtentForImage(item, image) {
  const itemExtent = geographicExtentFromItem(item)
  if (itemExtent) return itemExtent
  try {
    const imageExtent = image.getBoundingBox()
    if (isGeographicExtent(imageExtent)) return imageExtent
  } catch (error) {
    console.warn('GeoTIFF bounding box unavailable:', error)
  }
  return null
}

function geographicExtentFromItem(item) {
  if (!item) return null
  const minLon = Number(item.min_lon)
  const maxLon = Number(item.max_lon)
  const minLat = Number(item.min_lat)
  const maxLat = Number(item.max_lat)
  const extent = [minLon, minLat, maxLon, maxLat]
  return isGeographicExtent(extent) && minLon < maxLon && minLat < maxLat ? extent : null
}

function isGeographicExtent(extent) {
  if (!Array.isArray(extent) || extent.length !== 4 || !extent.every(Number.isFinite)) return false
  const [minX, minY, maxX, maxY] = extent
  return minX >= -180 && maxX <= 180 && minY >= -90 && maxY <= 90 && minX < maxX && minY < maxY
}

async function sampleRasterValues(sampler, lineSamples) {
  const pixels = lineSamples.map((sample) => rasterPixelFromCoordinate(sampler, sample.coordinate))
  const validPixels = pixels.filter(Boolean)
  if (!validPixels.length) return lineSamples.map(() => null)

  const minCol = Math.min(...validPixels.map((item) => item.col))
  const maxCol = Math.max(...validPixels.map((item) => item.col))
  const minRow = Math.min(...validPixels.map((item) => item.row))
  const maxRow = Math.max(...validPixels.map((item) => item.row))
  const width = maxCol - minCol + 1
  const height = maxRow - minRow + 1
  const windowCells = width * height

  if (windowCells > 0 && windowCells <= 5000000) {
    const values = await sampler.image.readRasters({
      window: [minCol, minRow, maxCol + 1, maxRow + 1],
      samples: [0],
      interleave: true,
      pool: getRasterDecodePool()
    })
    return pixels.map((pixel) => {
      if (!pixel) return null
      const index = (pixel.row - minRow) * width + (pixel.col - minCol)
      return normalizeRasterValue(values[index], sampler.noData)
    })
  }

  const result = []
  for (const pixel of pixels) {
    result.push(pixel ? await sampleRasterPixel(sampler, pixel) : null)
  }
  return result
}

async function sampleRasterPixel(sampler, pixel) {
  let value
  if (sampler.values) {
    value = sampler.values[pixel.row * sampler.width + pixel.col]
  } else {
    const values = await sampler.image.readRasters({
      window: [pixel.col, pixel.row, pixel.col + 1, pixel.row + 1],
      samples: [0],
      interleave: true,
      pool: getRasterDecodePool()
    })
    value = values?.[0]
  }
  return normalizeRasterValue(value, sampler.noData)
}

function rasterPixelFromCoordinate(sampler, coordinate) {
  const [minLon, minLat, maxLon, maxLat] = sampler.extent
  const lon = Number(coordinate[0])
  const lat = Number(coordinate[1])
  if (!Number.isFinite(lon) || !Number.isFinite(lat)) return null
  if (lon < minLon || lon > maxLon || lat < minLat || lat > maxLat) return null
  const col = Math.min(sampler.width - 1, Math.max(0, Math.floor(((lon - minLon) / (maxLon - minLon)) * sampler.width)))
  const row = Math.min(sampler.height - 1, Math.max(0, Math.floor(((maxLat - lat) / (maxLat - minLat)) * sampler.height)))
  return { col, row }
}

function normalizeRasterValue(value, noData) {
  const number = Number(value)
  if (!Number.isFinite(number) || Math.abs(number) > 1e30) return null
  if (Number.isFinite(noData) && Math.abs(number - noData) < 1e-9) return null
  return number
}

function finiteOrNull(value) {
  if (value === null || typeof value === 'undefined' || value === '') return null
  const number = Number(value)
  return Number.isFinite(number) ? number : null
}

function averageRasterValue(values) {
  const finite = values.map((item) => item.value).filter(Number.isFinite)
  if (!finite.length) return null
  return finite.reduce((sum, item) => sum + item, 0) / finite.length
}

function formatRasterValue(value, unit) {
  if (!Number.isFinite(value)) return '-'
  return `${value.toFixed(2)} ${unit}`
}

function metersToKilometers(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number / 1000 : 0
}

function profileDistanceValue(value) {
  return Number(metersToKilometers(value).toFixed(4))
}

function calculateLineLength(line) {
  if (!line || line.length < 2) return 0
  const originLat = line[0][1]
  let total = 0
  for (let i = 0; i < line.length - 1; i++) {
    const a = toLocalMeters(line[i], originLat)
    const b = toLocalMeters(line[i + 1], originLat)
    total += Math.hypot(b.x - a.x, b.y - a.y)
  }
  return total
}

function toLocalMeters(coord, originLat) {
  const lon = Number(coord[0])
  const lat = Number(coord[1])
  const cosLat = Math.cos((Number(originLat) * Math.PI) / 180)
  return {
    x: lon * 111320 * cosLat,
    y: lat * 110540
  }
}

function ensureChart(target, chart) {
  if (!target.value) return null
  return chart || echarts.init(target.value)
}

function buildSavitzkyGolayLayerSeries(samples, field, key) {
  const source = samples.map((item, index) => ({
    index,
    x: Number(item.offset),
    y: profileLayerValue(item, field, key)
  }))
  const interpolated = interpolateProfileSeries(source)
  const finite = interpolated.filter((item) => Number.isFinite(item.x) && Number.isFinite(item.y))
  const windowSize = savitzkyGolayWindowSize(finite.length, profileSavitzkyGolayWindowSize(field))
  if (!windowSize) return []

  return interpolated.map((item) => {
    if (!Number.isFinite(item.x) || !Number.isFinite(item.y)) return [profileDistanceValue(item.x), null]
    const neighbors = finite
      .map((neighbor) => ({
        ...neighbor,
        distance: Math.abs(neighbor.index - item.index)
      }))
      .sort((a, b) => a.distance - b.distance || a.index - b.index)
      .slice(0, windowSize)
      .sort((a, b) => a.index - b.index)
    const smoothed = savitzkyGolayValue(neighbors, item.x)
    return [profileDistanceValue(item.x), Number.isFinite(smoothed) ? smoothed : item.y]
  })
}

function interpolateProfileSeries(source) {
  const result = source.map((item) => ({ ...item }))
  let previousFiniteIndex = -1

  for (let index = 0; index < result.length; index += 1) {
    const current = result[index]
    if (!Number.isFinite(current.x)) continue
    if (Number.isFinite(current.y)) {
      if (previousFiniteIndex >= 0 && index - previousFiniteIndex > 1) {
        fillProfileGap(result, previousFiniteIndex, index)
      }
      previousFiniteIndex = index
    }
  }

  return result
}

function fillProfileGap(series, startIndex, endIndex) {
  const start = series[startIndex]
  const end = series[endIndex]
  if (
    !Number.isFinite(start?.x) ||
    !Number.isFinite(start?.y) ||
    !Number.isFinite(end?.x) ||
    !Number.isFinite(end?.y) ||
    end.x === start.x
  ) {
    return
  }

  for (let index = startIndex + 1; index < endIndex; index += 1) {
    const item = series[index]
    if (!Number.isFinite(item.x) || Number.isFinite(item.y)) continue
    const ratio = (item.x - start.x) / (end.x - start.x)
    item.y = start.y + (end.y - start.y) * ratio
    item.interpolated = true
  }
}

function buildSavitzkyGolayValueSeries(values, preferredSize = SERIES_SG_WINDOW_SIZE) {
  const source = values.map((value, index) => ({
    index,
    x: index,
    y: finiteOrNull(value)
  }))
  const interpolated = interpolateProfileSeries(source)
  const finite = interpolated.filter((item) => Number.isFinite(item.x) && Number.isFinite(item.y))
  const windowSize = savitzkyGolayWindowSize(finite.length, preferredSize)
  if (!windowSize) return values.map(finiteOrNull)

  return interpolated.map((item) => {
    if (!Number.isFinite(item.x) || !Number.isFinite(item.y)) return null
    const neighbors = finite
      .map((neighbor) => ({
        ...neighbor,
        distance: Math.abs(neighbor.index - item.index)
      }))
      .sort((a, b) => a.distance - b.distance || a.index - b.index)
      .slice(0, windowSize)
      .sort((a, b) => a.index - b.index)
    const smoothed = savitzkyGolayValue(neighbors, item.x)
    return Number.isFinite(smoothed) ? smoothed : item.y
  })
}

function profileSavitzkyGolayWindowSize(field) {
  return field === 'demValues' ? PROFILE_DEM_SG_WINDOW_SIZE : PROFILE_PRODUCT_SG_WINDOW_SIZE
}

function savitzkyGolayWindowSize(length, preferredSize) {
  if (length < 3) return 0
  const preferredOddSize = preferredSize % 2 ? preferredSize : preferredSize - 1
  const maxOddSize = length % 2 ? length : length - 1
  const size = Math.min(preferredOddSize, maxOddSize)
  return size >= 3 ? size : 0
}

function collectProfileLayers(samples, field) {
  const map = new globalThis.Map()
  samples.forEach((sample) => {
    ;(sample[field] || []).forEach((item) => {
      if (!map.has(item.key)) {
        map.set(item.key, {
          key: item.key,
          label: item.label,
          unit: item.unit
        })
      }
    })
  })
  return [...map.values()]
}

function profileLayerValue(sample, field, key) {
  const target = (sample[field] || []).find((item) => item.key === key)
  return Number.isFinite(target?.value) ? target.value : null
}

function savitzkyGolayValue(points, targetX) {
  if (points.length < 3) return null
  const degree = Math.min(PROFILE_SG_POLYNOMIAL_ORDER, points.length - 1)
  const size = degree + 1
  const matrix = Array.from({ length: size }, () => Array(size).fill(0))
  const vector = Array(size).fill(0)

  points.forEach((item) => {
    const x = item.x - targetX
    const powers = Array(size * 2).fill(1)
    for (let index = 1; index < powers.length; index += 1) {
      powers[index] = powers[index - 1] * x
    }
    for (let row = 0; row < size; row += 1) {
      for (let col = 0; col < size; col += 1) {
        matrix[row][col] += powers[row + col]
      }
      vector[row] += item.y * powers[row]
    }
  })

  const coefficients = solveLinearSystem(matrix, vector)
  return coefficients ? coefficients[0] : null
}

function solveLinearSystem(matrix, vector) {
  const size = vector.length
  const augmented = matrix.map((row, index) => [...row, vector[index]])

  for (let col = 0; col < size; col += 1) {
    let pivot = col
    for (let row = col + 1; row < size; row += 1) {
      if (Math.abs(augmented[row][col]) > Math.abs(augmented[pivot][col])) pivot = row
    }
    if (Math.abs(augmented[pivot][col]) < 1e-10) return null
    if (pivot !== col) {
      const swap = augmented[col]
      augmented[col] = augmented[pivot]
      augmented[pivot] = swap
    }
    const divisor = augmented[col][col]
    for (let item = col; item <= size; item += 1) {
      augmented[col][item] /= divisor
    }
    for (let row = 0; row < size; row += 1) {
      if (row === col) continue
      const factor = augmented[row][col]
      for (let item = col; item <= size; item += 1) {
        augmented[row][item] -= factor * augmented[col][item]
      }
    }
  }

  return augmented.map((row) => row[size])
}

function verticalAxisName(text) {
  const value = String(text || '')
  const unitMatch = value.match(/([（(][^（）()]+[）)])$/)
  if (!unitMatch) return value.split('').join('\n')
  const label = value.slice(0, unitMatch.index)
  return [...label, unitMatch[1]].filter(Boolean).join('\n')
}

function applyAxisValuePadding(axis, values) {
  const finite = values.filter(Number.isFinite)
  if (!finite.length) return
  const min = Math.min(...finite)
  const max = Math.max(...finite)
  const spread = max - min
  const padding = spread > 0
    ? spread * 0.2
    : Math.max(Math.abs(max), Math.abs(min), 0.01) * 0.1
  axis.min = min - padding
  axis.max = max + padding
  axis.scale = true
}

function formatAxisLabelTwoDecimals(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number.toFixed(2) : value
}

function renderProfileChart() {
  profileChart = ensureChart(profileChartEl, profileChart)
  if (!profileChart) return
  const samples = profileSamples.value
  const productLayers = collectProfileLayers(samples, 'productValues')
  const demLayers = collectProfileLayers(samples, 'demValues')
  const hasDem = demLayers.length > 0
  const demAxisIndex = hasDem ? 1 : 0
  const yAxis = hasDem
    ? [
        {
          type: 'value',
          name: verticalAxisName('形变量（m）'),
          position: 'left',
          nameLocation: 'middle',
          nameRotate: 0,
          nameGap: 54,
          nameTextStyle: { align: 'center', verticalAlign: 'middle', lineHeight: 15 },
          axisLabel: { formatter: formatAxisLabelTwoDecimals },
          axisLine: { show: true }
        },
        {
          type: 'value',
          name: verticalAxisName('高程值（m）'),
          position: 'right',
          nameLocation: 'middle',
          nameRotate: 0,
          nameGap: 54,
          nameTextStyle: { align: 'center', verticalAlign: 'middle', lineHeight: 15 },
          axisLine: { show: true }
        }
      ]
    : [{
        type: 'value',
        name: verticalAxisName(productLayers.length ? '形变量（m）' : '高程值（m）'),
        position: 'left',
        nameLocation: 'middle',
        nameRotate: 0,
        nameGap: 54,
        nameTextStyle: { align: 'center', verticalAlign: 'middle', lineHeight: 15 },
        axisLabel: { formatter: formatAxisLabelTwoDecimals },
        axisLine: { show: true }
      }]
  const y1Max = Number(profileYAxisMax.value)
  const yZoomAxisIndexes = hasDem ? [0, 1] : [0]
  const palette = ['#0f7b6c', '#d9822b', '#7c3aed', '#c2410c', '#0891b2', '#4f46e5', '#be185d']
  const chartSeries = []
  const productChartValues = []

  productLayers.forEach((layer, index) => {
    const color = palette[index % palette.length]
    const smoothed = buildSavitzkyGolayLayerSeries(samples, 'productValues', layer.key)
    const useSmoothed = profileFitEnabled.value && smoothed.length
    const data = useSmoothed
      ? smoothed
      : samples.map((item) => [profileDistanceValue(item.offset), profileLayerValue(item, 'productValues', layer.key)])
    productChartValues.push(...data.map((item) => item[1]).filter(Number.isFinite))
    chartSeries.push({
      name: useSmoothed ? `${layer.label}平滑` : layer.label,
      type: 'line',
      yAxisIndex: 0,
      smooth: false,
      showSymbol: !useSmoothed,
      symbolSize: useSmoothed ? 0 : 6,
      data,
      lineStyle: { color, width: 2 },
      itemStyle: { color },
      z: 4
    })
  })

  demLayers.forEach((layer, index) => {
    const smoothed = buildSavitzkyGolayLayerSeries(samples, 'demValues', layer.key)
    const useSmoothed = profileFitEnabled.value && smoothed.length
    chartSeries.push({
      name: useSmoothed
        ? `${demLayers.length > 1 ? `dem${index + 1}` : 'dem'}平滑`
        : (demLayers.length > 1 ? `dem${index + 1}` : 'dem'),
      type: 'line',
      yAxisIndex: demAxisIndex,
      smooth: false,
      showSymbol: false,
      symbolSize: 0,
      data: useSmoothed
        ? smoothed
        : samples.map((item) => [profileDistanceValue(item.offset), profileLayerValue(item, 'demValues', layer.key)]),
      lineStyle: { color: 'rgba(107, 114, 128, 0)', width: 0, opacity: 0 },
      itemStyle: { color: '#9ca3af' },
      areaStyle: { color: 'rgba(107, 114, 128, 0.24)', origin: 'start' },
      z: 1
    })
  })

  if (!chartSeries.length) {
    chartSeries.push({
      name: '剖面',
      type: 'line',
      data: []
    })
  }
  if (productChartValues.length) {
    applyAxisValuePadding(yAxis[0], productChartValues)
  }
  if (Number.isFinite(y1Max) && y1Max > 0) {
    const targetAxis = hasDem ? yAxis[1] : yAxis[0]
    targetAxis.max = y1Max
  }
  profileChart.setOption({
    tooltip: {
      trigger: 'axis',
      formatter(params) {
        const sourceParam = params[0]
        const index = sourceParam?.dataIndex ?? 0
        const row = samples[index]
        if (!row) return ''
        const values = params
          .filter((item) => Array.isArray(item.data) && Number.isFinite(item.data[1]))
          .map((item) => `${item.marker}${item.seriesName}：${Number(item.data[1]).toFixed(2)}`)
        return [
          row.sampleCode || '-',
          `里程：${row.distanceText}`,
          `经度：${row.lon.toFixed(6)}`,
          `纬度：${row.lat.toFixed(6)}`,
          ...values
        ].join('<br />')
      }
    },
    legend: { top: 0 },
    grid: { left: 84, right: 84, top: 38, bottom: 58 },
    xAxis: {
      type: 'value',
      name: '剖线长度（km）',
      nameLocation: 'middle',
      nameGap: 34,
      axisLabel: { formatter: (value) => Number(value).toFixed(2) }
    },
    yAxis,
    dataZoom: [
      {
        type: 'inside',
        xAxisIndex: 0,
        filterMode: 'none',
        zoomOnMouseWheel: true,
        moveOnMouseMove: true
      },
      {
        type: 'inside',
        yAxisIndex: yZoomAxisIndexes,
        filterMode: 'none',
        zoomOnMouseWheel: true,
        moveOnMouseMove: true
      }
    ],
    series: chartSeries
  }, true)
}

function renderSeriesChart() {
  seriesChart = ensureChart(seriesChartEl, seriesChart)
  if (!seriesChart) return
  const series = sortTimeSeriesByProductDate(selectedSeries.value)
  const isRasterSeries = series.some((item) => Object.prototype.hasOwnProperty.call(item, 'rasterValue'))
  if (isRasterSeries) {
    const unit = DEFORMATION_UNIT
    const rawRasterValues = series.map((item) => finiteOrNull(item.rasterValue))
    const rasterData = seriesFitEnabled.value
      ? buildSavitzkyGolayValueSeries(rawRasterValues)
      : rawRasterValues
    const yAxis = { type: 'value', name: `形变值（${unit}）`, axisLabel: { formatter: formatAxisLabelTwoDecimals } }
    const rasterValues = rasterData.filter(Number.isFinite)
    applyAxisValuePadding(yAxis, rasterValues)
    seriesChart.setOption({
      tooltip: {
        trigger: 'axis',
        formatter(params) {
          const item = params[0]
          const row = series[item?.dataIndex ?? 0]
          if (!row) return ''
          return [
            row.product_name || row.file_name || row.tif_path || '-',
            `时间：${row.date || '-'}`,
            `经度：${Number(row.lon).toFixed(6)}`,
            `纬度：${Number(row.lat).toFixed(6)}`,
            `取样：${row.sampleWindowText || pointSampleWindowText.value}`,
            `形变值：${formatRasterValue(row.rasterValue, unit)}`
          ].join('<br />')
        }
      },
      legend: { top: 0 },
      grid: { left: 58, right: 28, top: 34, bottom: 52 },
      xAxis: {
        type: 'category',
        boundaryGap: false,
        name: '时间',
        nameLocation: 'middle',
        nameGap: 30,
        data: series.map((item) => item.date)
      },
      yAxis,
      dataZoom: [
        {
          type: 'inside',
          xAxisIndex: 0,
          filterMode: 'none',
          zoomOnMouseWheel: true,
          moveOnMouseMove: true
        },
        {
          type: 'inside',
          yAxisIndex: 0,
          filterMode: 'none',
          zoomOnMouseWheel: true,
          moveOnMouseMove: true
        }
      ],
      series: [
        {
          name: seriesFitEnabled.value ? '点位形变值平滑' : '点位形变值',
          type: 'line',
          smooth: false,
          showSymbol: !seriesFitEnabled.value,
          symbolSize: seriesFitEnabled.value ? 0 : 7,
          data: rasterData,
          lineStyle: { color: '#7c3aed', width: 2 },
          itemStyle: { color: '#7c3aed' }
        }
      ]
    }, true)
    return
  }
  const losData = seriesFitEnabled.value
    ? buildSavitzkyGolayValueSeries(series.map((item) => item.los))
    : series.map((item) => finiteOrNull(item.los))
  const verticalData = seriesFitEnabled.value
    ? buildSavitzkyGolayValueSeries(series.map((item) => item.vertical))
    : series.map((item) => finiteOrNull(item.vertical))
  const cumulativeData = seriesFitEnabled.value
    ? buildSavitzkyGolayValueSeries(series.map((item) => item.cumulative))
    : series.map((item) => finiteOrNull(item.cumulative))
  const yAxis = { type: 'value', name: DEFORMATION_UNIT }
  applyAxisValuePadding(yAxis, [...losData, ...verticalData, ...cumulativeData].filter(Number.isFinite))

  seriesChart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { top: 0 },
    grid: { left: 46, right: 18, top: 34, bottom: 50 },
    xAxis: { type: 'category', boundaryGap: false, data: series.map((item) => item.date) },
    yAxis,
    dataZoom: [
      {
        type: 'inside',
        xAxisIndex: 0,
        filterMode: 'none',
        zoomOnMouseWheel: true,
        moveOnMouseMove: true
      },
      {
        type: 'inside',
        yAxisIndex: 0,
        filterMode: 'none',
        zoomOnMouseWheel: true,
        moveOnMouseMove: true
      }
    ],
    series: [
      {
        name: seriesFitEnabled.value ? 'LOS形变平滑' : 'LOS形变',
        type: 'line',
        smooth: false,
        showSymbol: !seriesFitEnabled.value,
        symbolSize: seriesFitEnabled.value ? 0 : 6,
        data: losData,
        lineStyle: { color: '#2f80ed', width: 2 },
        itemStyle: { color: '#2f80ed' }
      },
      {
        name: seriesFitEnabled.value ? '垂向形变平滑' : '垂向形变',
        type: 'line',
        smooth: false,
        showSymbol: !seriesFitEnabled.value,
        symbolSize: seriesFitEnabled.value ? 0 : 6,
        data: verticalData,
        lineStyle: { color: '#0f7b6c', width: 2 },
        itemStyle: { color: '#0f7b6c' }
      },
      {
        name: seriesFitEnabled.value ? '累计形变平滑' : '累计形变',
        type: 'line',
        smooth: false,
        showSymbol: !seriesFitEnabled.value,
        symbolSize: seriesFitEnabled.value ? 0 : 6,
        data: cumulativeData,
        lineStyle: { color: '#d9822b', width: 2 },
        itemStyle: { color: '#d9822b' }
      }
    ]
  }, true)
}

function sortProductsByNameTime(items) {
  return [...items].sort((a, b) => {
    const aKey = productNameTimeSortKey(a)
    const bKey = productNameTimeSortKey(b)
    const aHasTime = Number.isFinite(aKey)
    const bHasTime = Number.isFinite(bKey)
    if (aHasTime && bHasTime && aKey !== bKey) return bKey - aKey
    if (aHasTime !== bHasTime) return aHasTime ? -1 : 1
    return String(a.product_name || a.file_name || a.tif_path || '').localeCompare(
      String(b.product_name || b.file_name || b.tif_path || ''),
      'zh-Hans-CN',
      { numeric: true, sensitivity: 'base' }
    )
  })
}

function productNameTimeSortKey(item) {
  const candidates = [
    item.product_name,
    item.productName,
    item.file_name,
    item.fileName,
    item.tif_path,
    item.tifPath
  ]
  for (const value of candidates) {
    const key = extractDateSortKey(value)
    if (Number.isFinite(key)) return key
  }
  return null
}

function sortTimeSeriesByProductDate(series) {
  return [...series].sort((a, b) => {
    const aKey = timeSeriesSortKey(a)
    const bKey = timeSeriesSortKey(b)
    if (aKey !== bKey) return aKey - bKey
    return String(a.date || '').localeCompare(String(b.date || ''))
  })
}

function timeSeriesSortKey(item) {
  if (Number.isFinite(item.timeSortKey)) return item.timeSortKey
  const candidates = [
    item.file_name,
    item.fileName,
    item.product_name,
    item.productName,
    item.tif_path,
    item.tifPath,
    item.source_file,
    item.sourceFile,
    item.date,
    item.obs_date,
    item.obsDate
  ]
  for (const value of candidates) {
    const key = extractDateSortKey(value)
    if (Number.isFinite(key)) return key
  }
  return Number.MAX_SAFE_INTEGER
}

function extractDateInfo(value) {
  const text = String(value || '')
  const fullDate = text.match(/(?:^|[^\d])((?:19|20)\d{2})[-_年.]?(\d{2})[-_月.]?(\d{2})(?:日)?(?!\d)/)
  if (fullDate) {
    return validDateInfo(Number(fullDate[1]), Number(fullDate[2]), Number(fullDate[3]))
  }
  const shortDate = text.match(/(?:^|[^\d])(\d{2})(\d{2})(\d{2})(?!\d)/)
  if (shortDate) {
    return validDateInfo(2000 + Number(shortDate[1]), Number(shortDate[2]), Number(shortDate[3]))
  }
  return null
}

function extractDateSortKey(value) {
  return extractDateInfo(value)?.key ?? null
}

function validDateKey(year, month, day) {
  return validDateInfo(year, month, day)?.key ?? null
}

function validDateInfo(year, month, day) {
  const date = new Date(year, month - 1, day)
  if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) {
    return null
  }
  return {
    key: year * 10000 + month * 100 + day,
    label: `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`,
    shortLabel: `${String(year).slice(-2)}${String(month).padStart(2, '0')}${String(day).padStart(2, '0')}`
  }
}

function formatDateLabel(value) {
  if (!value) return ''
  const text = String(value)
  const info = extractDateInfo(text)
  if (info) return info.label
  const date = new Date(text)
  if (Number.isNaN(date.getTime())) return text
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function formatDateYYMMDD(value) {
  if (!value) return ''
  const info = extractDateInfo(value)
  if (info) return info.shortLabel
  const date = new Date(String(value))
  if (Number.isNaN(date.getTime())) return ''
  return `${String(date.getFullYear()).slice(-2)}${String(date.getMonth() + 1).padStart(2, '0')}${String(date.getDate()).padStart(2, '0')}`
}

function exportProfileChart() {
  downloadChartImage(profileChart, 'profile-curve')
}

function exportSeriesChart() {
  const pointCode = pickedSeriesPoint.value
    ? `raster-${pickedSeriesPoint.value.lon.toFixed(6)}-${pickedSeriesPoint.value.lat.toFixed(6)}`
    : selectedPoint.value?.point_code || 'point'
  downloadChartImage(seriesChart, `point-series-${pointCode}`)
}

function downloadChartImage(chart, prefix) {
  if (!chart) return
  const url = chart.getDataURL({
    type: 'png',
    pixelRatio: 2,
    backgroundColor: '#ffffff'
  })
  downloadUrl(url, `${safeFileName(prefix)}-${Date.now()}.png`)
}

function downloadUrl(url, fileName) {
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
}

function safeFileName(value) {
  return String(value || 'chart').replace(/[\\/:*?"<>|]+/g, '-')
}

function exportProfileCsv() {
  if (!profileSamples.value.length) return
  const productLayers = collectProfileLayers(profileSamples.value, 'productValues')
  const demLayers = collectProfileLayers(profileSamples.value, 'demValues')
  const header = [
    'sample_code',
    'distance_km',
    'lon',
    'lat',
    ...productLayers.map((item) => `${item.label}${item.unit ? `_${item.unit}` : ''}`),
    ...demLayers.map((item) => `${item.label}${item.unit ? `_${item.unit}` : ''}`)
  ]
  const rows = profileSamples.value.map((item) => [
    item.sampleCode || '',
    metersToKilometers(item.offset).toFixed(4),
    Number.isFinite(item.lon) ? item.lon.toFixed(8) : '',
    Number.isFinite(item.lat) ? item.lat.toFixed(8) : '',
    ...productLayers.map((layer) => formatCsvNumber(profileLayerValue(item, 'productValues', layer.key))),
    ...demLayers.map((layer) => formatCsvNumber(profileLayerValue(item, 'demValues', layer.key)))
  ])
  const csv = [header, ...rows].map((row) => row.map(csvCell).join(',')).join('\n')
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  downloadUrl(url, `profile-analysis-${Date.now()}.csv`)
  URL.revokeObjectURL(url)
}

function csvCell(value) {
  const text = String(value ?? '')
  return `"${text.replaceAll('"', '""')}"`
}

function formatCsvNumber(value) {
  return Number.isFinite(value) ? Number(value).toFixed(6) : ''
}

function formatDistance(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) return '-'
  return `${metersToKilometers(number).toFixed(2)} km`
}

</script>

<style scoped>
.profile-page {
  display: grid;
  gap: 14px;
}

.profile-layout {
  display: grid;
  grid-template-columns: 340px minmax(0, 1fr);
  gap: 14px;
  align-items: start;
}

.profile-sidebar {
  display: grid;
  gap: 14px;
}

.layer-block {
  display: grid;
  gap: 8px;
  padding-top: 14px;
}

.layer-title {
  color: var(--muted);
  font-size: 13px;
  font-weight: 700;
}

.layer-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.layer-title-row :deep(.el-checkbox) {
  margin-bottom: 0;
}

.layer-block :deep(.el-checkbox) {
  display: flex;
  height: auto;
  margin-right: 0;
  margin-bottom: 7px;
  white-space: normal;
}

.sample-window-control {
  display: grid;
  gap: 8px;
}

.sample-window-control :deep(.el-radio-button__inner) {
  padding: 7px 9px;
}

.sample-window-text {
  color: var(--muted);
  font-size: 12px;
}

.profile-main {
  display: grid;
  gap: 14px;
  min-width: 0;
}

.map-panel-box {
  display: grid;
  grid-template-rows: auto minmax(520px, calc(100vh - 270px));
  min-height: 600px;
}

.map-hints {
  display: flex;
  align-items: center;
  gap: 8px;
}

.profile-map-wrap {
  position: relative;
  min-height: 420px;
}

.profile-map {
  width: 100%;
  height: 100%;
}

.map-overlay-info {
  position: absolute;
  right: 14px;
  bottom: 14px;
  display: flex;
  gap: 8px;
  padding: 8px 10px;
  color: var(--text);
  background: rgba(255, 255, 255, 0.92);
  border: 1px solid var(--line);
  border-radius: 8px;
  font-size: 12px;
}

.profile-map-tools {
  position: absolute;
  left: 14px;
  top: 14px;
  display: flex;
  gap: 8px;
  z-index: 4;
}

.profile-map-tools button {
  height: 30px;
  padding: 0 12px;
  color: var(--text);
  border: 1px solid var(--line);
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.9);
  cursor: pointer;
}

.profile-map-tools button.active {
  color: #ffffff;
  border-color: var(--accent);
  background: var(--accent);
}

.chart-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  min-width: 0;
}

.result-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--surface);
}

.result-summary {
  display: grid;
  gap: 4px;
  min-width: 0;
}

.result-summary span {
  color: var(--muted);
  font-size: 12px;
}

.result-summary strong {
  color: var(--text);
  font-size: 14px;
  font-weight: 700;
}

.result-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.dialog-chart-header {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 12px;
  margin-bottom: 8px;
}

.dialog-chart-header .chart-actions {
  justify-content: flex-start;
  flex-wrap: wrap;
}

.dialog-chart-header :deep(.el-button) {
  height: 26px;
  padding: 0 10px;
  border-radius: 2px;
}

.dialog-chart-header :deep(.el-input-number) {
  width: 122px;
}

.dialog-chart-header :deep(.el-input-number .el-input__wrapper) {
  border-radius: 2px;
}

.sample-count-control {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.sample-count-control :deep(.el-input-number) {
  width: 150px;
}

.csv-series-control {
  display: grid;
  gap: 8px;
}

.csv-file-input {
  width: 100%;
  max-width: 100%;
  color: var(--text);
  font-size: 13px;
}

.file-count {
  min-width: 0;
  overflow: hidden;
  color: var(--muted);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.series-meta {
  color: var(--muted);
  font-size: 12px;
  white-space: nowrap;
}

.series-stats {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 10px;
  color: var(--muted);
  font-size: 12px;
}

.series-stats span {
  padding: 6px 8px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: var(--surface-strong);
}

.series-stats strong {
  color: var(--accent-strong);
}

.dialog-chart {
  width: 100%;
  height: auto;
  min-height: 280px;
  flex: 1 1 430px;
  border: 1px solid #555;
  background: #ffffff;
}

.result-titlebar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 32px;
  padding-left: 8px;
  color: #111111;
  background: #f4eded;
  border-bottom: 1px solid #cfcfcf;
  font-size: 14px;
  font-weight: 500;
}

.result-close {
  display: grid;
  place-items: center;
  width: 24px;
  height: 24px;
  margin-right: 8px;
  color: #ffffff;
  border: 0;
  border-radius: 0;
  background: #d9534f;
  font-size: 18px;
  line-height: 1;
  cursor: pointer;
}

.result-close:hover {
  background: #c9302c;
}

.result-chart-title {
  margin: 0 0 8px;
  color: #111111;
  font-size: 14px;
  font-weight: 700;
  line-height: 1.2;
  text-align: center;
}

.profile-dialog-footer {
  display: grid;
  gap: 8px;
  padding-top: 8px;
  color: #111111;
  font-size: 12px;
}

.result-chart-caption {
  font-style: italic;
}

.profile-inline-stats {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  line-height: 1.4;
}

:deep(.result-window-dialog) {
  max-width: calc(100vw - 28px);
  border: 1px solid #777777;
  border-radius: 0;
  background: #f8f8f8;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.22);
}

:deep(.profile-result-dialog) {
  width: 820px;
  height: 620px;
  min-width: 620px;
  min-height: 480px;
  max-height: calc(100vh - 28px);
  resize: both;
  overflow: auto;
}

:deep(.series-result-dialog) {
  width: 760px;
  height: 540px;
  min-width: 560px;
  min-height: 420px;
  max-height: calc(100vh - 28px);
  resize: both;
  overflow: auto;
}

:deep(.result-window-dialog .el-dialog__header) {
  margin: 0;
  padding: 0;
}

:deep(.result-window-dialog .el-dialog__body) {
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 10px;
  color: #111111;
}

:deep(.profile-result-dialog .el-dialog__body) {
  height: calc(100% - 32px);
}

:deep(.series-result-dialog .el-dialog__body) {
  height: calc(100% - 32px);
}
</style>
