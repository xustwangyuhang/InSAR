<template>
  <section class="table-page">
    <div class="panel">
      <div class="panel-header">
        <h2 class="panel-title">DEM数据上传</h2>
      </div>
      <div class="panel-body">
        <el-form :model="form" inline>
          <el-form-item label="项目">
            <el-select v-model="form.projectId" style="width:260px" @change="load">
              <el-option v-for="item in projects" :key="item.id" :label="item.project_name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="DEM名称"><el-input v-model="form.demName" placeholder="例如 三峡库区DEM" /></el-form-item>
          <el-form-item label="文件">
            <input ref="fileInput" type="file" accept=".tif,.tiff,.zip" multiple @change="onFilesChange" />
            <span v-if="files.length" class="file-count">已选 {{ files.length }} 个文件</span>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :icon="Upload" :loading="uploading" @click="upload">上传入库</el-button>
            <el-button :icon="Refresh" @click="load">刷新</el-button>
          </el-form-item>
        </el-form>
      </div>
    </div>

    <div class="panel">
      <div class="panel-body">
        <el-table :data="items" stripe>
          <el-table-column prop="dem_name" label="DEM名称" min-width="220" />
          <el-table-column prop="coordinate_system" label="坐标系" width="180" />
          <el-table-column prop="resolution" label="分辨率" width="120" />
          <el-table-column prop="min_elevation" label="最低高程" width="120" />
          <el-table-column prop="max_elevation" label="最高高程" width="120" />
          <el-table-column prop="dem_path" label="文件路径" min-width="260" />
          <el-table-column label="操作" width="210" fixed="right">
            <template #default="{ row }">
              <el-button text type="primary" :icon="Grid" @click="markTiles(row)">登记切片</el-button>
              <el-button text type="danger" :icon="Delete" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </section>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Delete, Grid, Refresh, Upload } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { demApi, projectApi } from '../api/insar'

const projects = ref([])
const items = ref([])
const files = ref([])
const fileInput = ref()
const uploading = ref(false)
const form = reactive({
  projectId: undefined,
  demName: ''
})

async function loadProjects() {
  projects.value = await projectApi.list()
  if (!form.projectId && projects.value.length) form.projectId = projects.value[0].id
}

async function load() {
  if (!form.projectId) return
  items.value = await demApi.list(form.projectId)
}

async function upload() {
  if (!files.value.length) {
    ElMessage.warning('请选择文件')
    return
  }
  uploading.value = true
  const failed = []
  try {
    for (const item of files.value) {
      const data = new FormData()
      data.append('file', item)
      data.append('projectId', form.projectId)
      data.append('demName', uploadName(item, files.value.length, form.demName))
      try {
        await demApi.upload(data)
      } catch (error) {
        failed.push(item.name)
      }
    }
    const successCount = files.value.length - failed.length
    if (failed.length) {
      ElMessage.warning(`上传完成：成功 ${successCount} 个，失败 ${failed.length} 个`)
    } else {
      ElMessage.success(files.value.length > 1 ? `批量上传成功：${files.value.length} 个文件` : '上传成功')
    }
    clearSelectedFiles()
    await load()
  } finally {
    uploading.value = false
  }
}

function onFilesChange(event) {
  files.value = Array.from(event.target.files || [])
}

function clearSelectedFiles() {
  files.value = []
  if (fileInput.value) fileInput.value.value = ''
}

function uploadName(file, total, fallback) {
  if (total === 1) return fallback || file.name
  if (!fallback) return file.name
  return `${fallback}-${file.name.replace(/\.[^.]+$/, '')}`
}

async function markTiles(row) {
  const result = await demApi.tiles(row.id)
  ElMessage.success(result.message || '切片路径已登记')
  await load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确定删除 DEM ${row.dem_name}？`, '删除确认', { type: 'warning' })
  await demApi.remove(row.id)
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
  margin-left: 8px;
  color: var(--muted);
  font-size: 12px;
}
</style>
