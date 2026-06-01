<template>
  <section class="table-page">
    <div class="panel">
      <div class="panel-body">
        <div class="toolbar">
          <el-select v-model="filters.projectId" placeholder="选择项目" @change="load">
            <el-option v-for="item in projects" :key="item.id" :label="item.project_name" :value="item.id" />
          </el-select>
          <el-select v-model="filters.level" clearable placeholder="预警等级" @change="load">
            <el-option label="预警" value="WARNING" />
            <el-option label="危险" value="DANGER" />
            <el-option label="关注" value="ATTENTION" />
          </el-select>
          <el-button :icon="Refresh" @click="load">刷新</el-button>
        </div>

        <el-table :data="warnings" stripe>
          <el-table-column prop="point_code" label="点位编号" width="130" />
          <el-table-column label="等级" width="120">
            <template #default="{ row }"><RiskTag :level="row.warning_level" /></template>
          </el-table-column>
          <el-table-column prop="warning_type" label="类型" width="130" />
          <el-table-column prop="warning_value" label="触发值" width="120" />
          <el-table-column prop="warning_content" label="预警内容" min-width="300" />
          <el-table-column prop="warning_time" label="预警时间" width="180" />
          <el-table-column label="处理状态" width="110">
            <template #default="{ row }">
              <el-tag :type="row.handle_status ? 'success' : 'danger'" effect="plain">
                {{ row.handle_status ? '已处理' : '未处理' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="canManage" label="操作" width="130" fixed="right">
            <template #default="{ row }">
              <el-button text type="primary" :icon="Check" :disabled="row.handle_status === 1" @click="handle(row)">处理</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </section>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { Check, Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { projectApi, warningApi } from '../api/insar'
import RiskTag from '../components/RiskTag.vue'
import { authState } from '../stores/auth'

const projects = ref([])
const warnings = ref([])
const filters = reactive({
  projectId: undefined,
  level: ''
})
const canManage = computed(() => ['SUPERADMIN', 'ADMIN'].includes(authState.user?.role))

async function loadProjects() {
  projects.value = await projectApi.list()
  if (!filters.projectId && projects.value.length) filters.projectId = projects.value[0].id
}

async function load() {
  warnings.value = await warningApi.list({ projectId: filters.projectId, level: filters.level, limit: 200 })
}

async function handle(row) {
  const { value } = await ElMessageBox.prompt('请输入处理说明', `处理 ${row.point_code} 预警`, {
    inputValue: '已核查并纳入重点监测。',
    confirmButtonText: '确认处理',
    cancelButtonText: '取消'
  })
  await warningApi.handle(row.id, { handle_remark: value })
  ElMessage.success('处理完成')
  await load()
}

onMounted(async () => {
  await loadProjects()
  await load()
})
</script>
