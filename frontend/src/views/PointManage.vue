<template>
  <section class="table-page">
    <div class="panel">
      <div class="panel-body">
        <div class="toolbar">
          <el-select v-model="filters.projectId" placeholder="选择项目" @change="load">
            <el-option v-for="item in projects" :key="item.id" :label="item.project_name" :value="item.id" />
          </el-select>
          <el-select v-model="filters.riskLevel" clearable placeholder="风险等级" @change="load">
            <el-option label="正常" value="NORMAL" />
            <el-option label="关注" value="ATTENTION" />
            <el-option label="预警" value="WARNING" />
            <el-option label="危险" value="DANGER" />
          </el-select>
          <el-input v-model="filters.keyword" clearable placeholder="点位编号或名称" @keyup.enter="load" />
          <el-button :icon="Search" @click="load">查询</el-button>
          <template v-if="canManage">
            <input ref="csvInput" type="file" accept=".csv" multiple @change="onCsvFilesChange" />
            <span v-if="csvFiles.length" class="file-count">已选 {{ csvFiles.length }} 个文件</span>
            <el-button type="primary" :icon="Upload" :loading="uploadingCsv" @click="uploadCsv">导入CSV</el-button>
          </template>
        </div>

        <el-table :data="points" stripe @row-click="openSeries">
          <el-table-column prop="point_code" label="点位编号" width="120" />
          <el-table-column prop="point_name" label="点位名称" min-width="160" />
          <el-table-column prop="lon" label="经度" width="120" />
          <el-table-column prop="lat" label="纬度" width="120" />
          <el-table-column prop="elevation" label="高程" width="100" />
          <el-table-column prop="latest_deformation" label="最新形变(m)" width="140" />
          <el-table-column prop="latest_velocity" label="速率(mm/year)" width="150" />
          <el-table-column label="风险" width="110">
            <template #default="{ row }"><RiskTag :level="row.risk_level" /></template>
          </el-table-column>
          <el-table-column v-if="canManage" label="操作" width="110" fixed="right">
            <template #default="{ row }">
              <el-button text type="danger" :icon="Delete" @click.stop="remove(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <div class="panel">
      <div class="panel-header">
        <h2 class="panel-title">导入记录</h2>
      </div>
      <div class="panel-body">
        <el-table :data="imports" size="small" stripe>
          <el-table-column prop="file_name" label="文件名" min-width="220" />
          <el-table-column prop="import_status" label="状态" width="150" />
          <el-table-column prop="total_count" label="总数" width="90" />
          <el-table-column prop="success_count" label="成功" width="90" />
          <el-table-column prop="fail_count" label="失败" width="90" />
          <el-table-column prop="error_message" label="错误信息" min-width="260" />
        </el-table>
      </div>
    </div>

    <el-drawer v-model="drawer" :title="series.point_code ? `${series.point_code} 时序曲线` : '时序曲线'" size="48%">
      <TimeSeriesChart :series="series.series || []" />
      <el-descriptions :column="2" border>
        <el-descriptions-item label="点位名称">{{ series.point_name }}</el-descriptions-item>
        <el-descriptions-item label="风险等级"><RiskTag :level="series.risk_level" /></el-descriptions-item>
        <el-descriptions-item label="经度">{{ series.lon }}</el-descriptions-item>
        <el-descriptions-item label="纬度">{{ series.lat }}</el-descriptions-item>
        <el-descriptions-item label="最新形变">{{ series.latest_deformation }} m</el-descriptions-item>
        <el-descriptions-item label="最新速率">{{ series.latest_velocity }} mm/year</el-descriptions-item>
      </el-descriptions>
    </el-drawer>
  </section>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { Delete, Search, Upload } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { csvApi, pointApi, projectApi } from '../api/insar'
import RiskTag from '../components/RiskTag.vue'
import TimeSeriesChart from '../components/TimeSeriesChart.vue'
import { authState } from '../stores/auth'

const projects = ref([])
const points = ref([])
const imports = ref([])
const csvFiles = ref([])
const csvInput = ref()
const uploadingCsv = ref(false)
const drawer = ref(false)
const series = ref({})
const filters = reactive({
  projectId: undefined,
  riskLevel: '',
  keyword: ''
})
const canManage = computed(() => ['SUPERADMIN', 'ADMIN'].includes(authState.user?.role))

async function loadProjects() {
  projects.value = await projectApi.list()
  if (!filters.projectId && projects.value.length) filters.projectId = projects.value[0].id
}

async function load() {
  points.value = await pointApi.list(filters)
  imports.value = await csvApi.importRecords(filters.projectId)
}

async function uploadCsv() {
  if (!csvFiles.value.length) {
    ElMessage.warning('请选择CSV文件')
    return
  }
  uploadingCsv.value = true
  const failed = []
  let totalRows = 0
  let successRows = 0
  let failedRows = 0
  try {
    for (const item of csvFiles.value) {
      const data = new FormData()
      data.append('projectId', filters.projectId)
      data.append('file', item)
      try {
        const result = await csvApi.uploadPoints(data)
        totalRows += Number(result.total_count || 0)
        successRows += Number(result.success_count || 0)
        failedRows += Number(result.fail_count || 0)
      } catch (error) {
        failed.push(item.name)
      }
    }
    if (failed.length) {
      ElMessage.warning(`导入完成：文件成功 ${csvFiles.value.length - failed.length} 个，失败 ${failed.length} 个`)
    } else {
      ElMessage.success(`导入完成：${csvFiles.value.length} 个文件，共 ${totalRows} 条，成功 ${successRows} 条，失败 ${failedRows} 条`)
    }
    clearCsvFiles()
    await load()
  } finally {
    uploadingCsv.value = false
  }
}

function onCsvFilesChange(event) {
  csvFiles.value = Array.from(event.target.files || [])
}

function clearCsvFiles() {
  csvFiles.value = []
  if (csvInput.value) csvInput.value.value = ''
}

async function openSeries(row) {
  series.value = await pointApi.timeseries(row.id)
  drawer.value = true
}

async function remove(row) {
  await ElMessageBox.confirm(`确定删除点位 ${row.point_code}？`, '删除确认', { type: 'warning' })
  await pointApi.remove(row.id)
  ElMessage.success('删除成功')
  await load()
}

onMounted(async () => {
  await loadProjects()
  await load()
})
</script>

<style scoped>
.file-count {
  color: var(--muted);
  font-size: 12px;
}
</style>
