<template>
  <section class="table-page">
    <div class="toolbar">
      <el-button type="primary" :icon="Plus" @click="openDialog()">新增项目</el-button>
      <el-button :icon="Refresh" @click="load">刷新</el-button>
    </div>

    <div class="panel">
      <div class="panel-body">
        <el-table :data="projects" stripe>
          <el-table-column label="照片" width="96">
            <template #default="{ row }">
              <el-image
                v-if="row.project_photo"
                class="project-thumb"
                :src="row.project_photo"
                fit="cover"
                :preview-src-list="[row.project_photo]"
                preview-teleported
              />
              <span v-else class="project-thumb empty">暂无</span>
            </template>
          </el-table-column>
          <el-table-column prop="project_code" label="项目编号" width="180" />
          <el-table-column prop="project_name" label="项目名称" min-width="220" />
          <el-table-column prop="project_type" label="项目类型" min-width="140" />
          <el-table-column prop="location" label="位置" min-width="180" />
          <el-table-column label="监测周期" min-width="180">
            <template #default="{ row }">{{ periodText(row) }}</template>
          </el-table-column>
          <el-table-column prop="data_source" label="数据来源" min-width="150" />
          <el-table-column prop="center_lon" label="中心经度" width="120" />
          <el-table-column prop="center_lat" label="中心纬度" width="120" />
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button text type="primary" :icon="Edit" @click="openDialog(row)">编辑</el-button>
              <el-button text type="danger" :icon="Delete" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="visible" :title="form.id ? '编辑项目' : '新增项目'" width="820px">
      <el-form :model="form" label-width="104px">
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="项目名称"><el-input v-model="form.project_name" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="项目编号"><el-input v-model="form.project_code" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="项目类型">
              <el-select v-model="form.project_type" filterable allow-create default-first-option style="width:100%">
                <el-option v-for="item in projectTypes" :key="item" :label="item" :value="item" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12"><el-form-item label="项目位置"><el-input v-model="form.location" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="监测开始">
              <el-date-picker v-model="form.monitor_start" type="date" value-format="YYYY-MM-DD" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="监测结束">
              <el-date-picker v-model="form.monitor_end" type="date" value-format="YYYY-MM-DD" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="数据来源"><el-input v-model="form.data_source" placeholder="如 Sentinel-1A 升轨、Sentinel-1A/B 双轨、无人机 LiDAR" /></el-form-item>
        <el-form-item label="项目照片">
          <el-upload
            v-model:file-list="photoUploadList"
            class="photo-uploader"
            accept="image/*"
            multiple
            :auto-upload="false"
            :show-file-list="false"
            :on-change="onPhotoChange"
          >
            <img v-if="photoPreview || form.project_photo" class="photo-preview" :src="photoPreview || form.project_photo" alt="项目照片" />
            <div v-else class="photo-placeholder">
              <el-icon><Upload /></el-icon>
              <span>点击选择照片，可多选</span>
            </div>
          </el-upload>
          <span v-if="photoFiles.length" class="file-count">已选 {{ photoFiles.length }} 张，保存后最后一张作为封面</span>
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="中心经度"><el-input-number v-model="form.center_lon" :precision="8" :step="0.01" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="中心纬度"><el-input-number v-model="form.center_lat" :precision="8" :step="0.01" style="width:100%" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="最小经度"><el-input-number v-model="form.min_lon" :precision="8" :step="0.01" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="最大经度"><el-input-number v-model="form.max_lon" :precision="8" :step="0.01" style="width:100%" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="最小纬度"><el-input-number v-model="form.min_lat" :precision="8" :step="0.01" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="最大纬度"><el-input-number v-model="form.max_lat" :precision="8" :step="0.01" style="width:100%" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="项目描述"><el-input v-model="form.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh, Upload } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { projectApi } from '../api/insar'

const projects = ref([])
const visible = ref(false)
const saving = ref(false)
const photoFiles = ref([])
const photoUploadList = ref([])
const photoPreview = ref('')

const projectTypes = ['隧道及周边边坡', '滑坡监测', '矿区沉降', '城市沉降', '铁路沿线', '水库库岸']
const emptyForm = {
  project_name: '',
  project_code: '',
  project_type: '隧道及周边边坡',
  location: '',
  monitor_start: '',
  monitor_end: '',
  data_source: 'Sentinel-1A 升轨',
  project_photo: '',
  center_lon: 110.52,
  center_lat: 30.78,
  min_lon: 110.08,
  max_lon: 110.98,
  min_lat: 30.42,
  max_lat: 31.12,
  description: ''
}
const form = reactive({ ...emptyForm })

async function load() {
  projects.value = await projectApi.list()
}

function openDialog(row) {
  clearPhotoSelection()
  Object.assign(form, emptyForm, row || {})
  visible.value = true
}

async function save() {
  if (!form.project_name || !form.project_code) {
    ElMessage.warning('项目名称和项目编号不能为空')
    return
  }
  saving.value = true
  try {
    const saved = form.id ? await projectApi.update(form.id, form) : await projectApi.create(form)
    if (photoFiles.value.length) {
      for (const item of photoFiles.value) {
        const formData = new FormData()
        formData.append('file', item)
        await projectApi.uploadPhoto(saved.id || form.id, formData)
      }
    }
    ElMessage.success('保存成功')
    visible.value = false
    clearPhotoSelection()
    await load()
  } finally {
    saving.value = false
  }
}

async function remove(row) {
  await ElMessageBox.confirm(`确定删除项目 ${row.project_name}？`, '删除确认', { type: 'warning' })
  await projectApi.remove(row.id)
  ElMessage.success('删除成功')
  await load()
}

function onPhotoChange(file, fileList) {
  const imageFiles = fileList.filter((item) => item.raw?.type?.startsWith('image/'))
  if (imageFiles.length !== fileList.length) {
    ElMessage.warning('请选择图片文件')
  }
  photoUploadList.value = imageFiles
  setPhotoFiles(imageFiles.map((item) => item.raw))
}

function setPhotoFiles(rawFiles) {
  if (photoPreview.value) {
    URL.revokeObjectURL(photoPreview.value)
  }
  photoFiles.value = rawFiles
  const coverFile = rawFiles[rawFiles.length - 1]
  photoPreview.value = coverFile ? URL.createObjectURL(coverFile) : ''
}

function clearPhotoSelection() {
  if (photoPreview.value) {
    URL.revokeObjectURL(photoPreview.value)
  }
  photoFiles.value = []
  photoUploadList.value = []
  photoPreview.value = ''
}

function periodText(row) {
  if (row.monitor_start && row.monitor_end) return `${row.monitor_start} ~ ${row.monitor_end}`
  return row.monitor_start || row.monitor_end || '-'
}

onMounted(load)
onBeforeUnmount(clearPhotoSelection)
</script>

<style scoped>
.project-thumb {
  display: inline-grid;
  place-items: center;
  width: 58px;
  height: 38px;
  border-radius: 5px;
  color: #8a98a8;
  background: #f3f6fa;
  font-size: 12px;
}

.photo-uploader {
  width: 260px;
}

.file-count {
  margin-left: 10px;
  color: var(--muted);
  font-size: 12px;
}

.photo-preview,
.photo-placeholder {
  width: 260px;
  height: 150px;
  border: 1px dashed var(--el-border-color);
  border-radius: 6px;
}

.photo-preview {
  object-fit: cover;
  display: block;
}

.photo-placeholder {
  display: grid;
  place-items: center;
  color: #8a98a8;
  background: #f8fafc;
}

.photo-placeholder span {
  display: block;
  margin-top: 6px;
  font-size: 13px;
}
</style>
