<template>
  <section class="table-page">
    <div class="panel">
      <div class="panel-header">
        <h2 class="panel-title">GeoTIFF成果上传</h2>
      </div>
      <div class="panel-body">
        <el-form :model="form" inline>
          <el-form-item label="项目">
            <el-select v-model="form.projectId" placeholder="选择项目" style="width:260px" @change="load">
              <el-option v-for="item in projects" :key="item.id" :label="item.project_name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="产品名称"><el-input v-model="form.productName" placeholder="例如 2025年度形变速率" /></el-form-item>
          <el-form-item label="产品类型">
            <el-select v-model="form.productType" style="width:180px">
              <el-option label="形变速率" value="VELOCITY" />
              <el-option label="累计形变" value="CUMULATIVE" />
              <el-option label="单期形变" value="SINGLE_PERIOD" />
              <el-option label="相干性" value="COHERENCE" />
              <el-option label="风险分区" value="WARNING_ZONE" />
            </el-select>
          </el-form-item>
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
        <el-table :data="products" stripe>
          <el-table-column prop="product_name" label="产品名称" min-width="220" />
          <el-table-column prop="product_type" label="类型" width="150" />
          <el-table-column prop="satellite" label="卫星" width="140" />
          <el-table-column prop="unit" label="单位" width="100" />
          <el-table-column prop="min_value" label="最小值" width="110" />
          <el-table-column prop="max_value" label="最大值" width="110" />
          <el-table-column prop="tif_path" label="文件路径" min-width="260" />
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
import { productApi, projectApi } from '../api/insar'

const projects = ref([])
const products = ref([])
const files = ref([])
const fileInput = ref()
const uploading = ref(false)
const form = reactive({
  projectId: undefined,
  productName: '',
  productType: 'VELOCITY'
})

async function loadProjects() {
  projects.value = await projectApi.list()
  if (!form.projectId && projects.value.length) form.projectId = projects.value[0].id
}

async function load() {
  if (!form.projectId) return
  products.value = await productApi.list(form.projectId)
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
      data.append('productName', uploadName(item, files.value.length, form.productName))
      data.append('productType', form.productType)
      try {
        await productApi.upload(data)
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
  const result = await productApi.tiles(row.id)
  ElMessage.success(result.message || '切片路径已登记')
  await load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确定删除成果 ${row.product_name}？`, '删除确认', { type: 'warning' })
  await productApi.remove(row.id)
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
