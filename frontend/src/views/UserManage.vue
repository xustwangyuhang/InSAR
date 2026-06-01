<template>
  <section class="table-page">
    <div class="toolbar">
      <el-button type="primary" :icon="Plus" @click="openDialog()">新增用户</el-button>
      <el-button :icon="Refresh" @click="load">刷新</el-button>
    </div>

    <div class="panel">
      <div class="panel-body">
        <el-table :data="users" stripe>
          <el-table-column prop="username" label="用户名" width="140" />
          <el-table-column prop="real_name" label="姓名" width="140" />
          <el-table-column label="角色" width="150">
            <template #default="{ row }">
              <el-tag :type="roleType(row.role)" effect="plain">{{ roleText(row.role) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="phone" label="手机号" width="150" />
          <el-table-column prop="email" label="邮箱" min-width="180" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'info'" effect="plain">
                {{ row.status === 1 ? '启用' : '禁用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="菜单权限" min-width="280">
            <template #default="{ row }">{{ menuText(row) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button text type="primary" :icon="Edit" @click="openDialog(row)">编辑</el-button>
              <el-button text type="danger" :icon="Delete" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="visible" :title="form.id ? '编辑用户' : '新增用户'" width="560px">
      <el-form :model="form" label-width="88px">
        <el-form-item label="用户名"><el-input v-model="form.username" :disabled="Boolean(form.id)" /></el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" show-password :placeholder="form.id ? '留空则不修改密码' : '请输入密码'" />
        </el-form-item>
        <el-form-item label="姓名"><el-input v-model="form.real_name" /></el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.role" style="width:100%" @change="resetMenusByRole">
            <el-option label="超级管理员" value="SUPERADMIN" />
            <el-option label="项目管理员" value="ADMIN" />
            <el-option label="大屏用户" value="USER" />
          </el-select>
        </el-form-item>
        <el-form-item label="菜单权限">
          <el-checkbox-group v-model="form.menuPermissions" :disabled="form.role === 'SUPERADMIN'">
            <el-checkbox
              v-for="item in availableMenuOptions"
              :key="item.path"
              :label="item.path"
              border
            >
              {{ item.title }}
            </el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item label="手机号"><el-input v-model="form.phone" /></el-form-item>
        <el-form-item label="邮箱"><el-input v-model="form.email" /></el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio-button :label="1">启用</el-radio-button>
            <el-radio-button :label="0">禁用</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { userApi } from '../api/insar'
import { defaultMenusForRole, menuRoutes } from '../router'

const users = ref([])
const visible = ref(false)
const emptyForm = {
  username: '',
  password: '',
  real_name: '',
  role: 'USER',
  phone: '',
  email: '',
  status: 1,
  menuPermissions: defaultMenusForRole('USER')
}
const form = reactive({ ...emptyForm })

const roleNames = {
  SUPERADMIN: '超级管理员',
  ADMIN: '项目管理员',
  USER: '大屏用户'
}

const availableMenuOptions = computed(() => {
  return menuRoutes.filter((item) => item.roles.includes(form.role))
})

async function load() {
  users.value = await userApi.list()
}

function openDialog(row) {
  const role = row?.role || emptyForm.role
  const menuPermissions = row
    ? parseMenuPermissions(row.menuPermissions || row.menu_permission_list || row.menu_permissions, role)
    : defaultMenusForRole(role)
  Object.assign(form, emptyForm, row || {}, { password: '', menuPermissions })
  visible.value = true
}

async function save() {
  if (!form.id && !form.password) {
    ElMessage.warning('新用户必须设置密码')
    return
  }
  const payload = { ...form }
  if (!payload.menuPermissions.length) {
    ElMessage.warning('至少选择一个菜单权限')
    return
  }
  payload.menu_permissions = payload.menuPermissions
  if (!payload.password) delete payload.password
  if (form.id) {
    await userApi.update(form.id, payload)
  } else {
    await userApi.create(payload)
  }
  ElMessage.success('保存成功')
  visible.value = false
  await load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确定删除用户 ${row.username}？`, '删除确认', { type: 'warning' })
  await userApi.remove(row.id)
  ElMessage.success('删除成功')
  await load()
}

function roleText(role) {
  return roleNames[role] || role
}

function menuText(row) {
  return parseMenuPermissions(row.menuPermissions || row.menu_permission_list || row.menu_permissions, row.role)
    .map((path) => menuRoutes.find((item) => item.path === path)?.title || path)
    .join('、')
}

function roleType(role) {
  if (role === 'SUPERADMIN') return 'danger'
  if (role === 'ADMIN') return 'warning'
  return 'info'
}

onMounted(load)

function resetMenusByRole(role) {
  form.menuPermissions = defaultMenusForRole(role)
}

function parseMenuPermissions(value, role) {
  if (Array.isArray(value) && value.length) {
    return value
  }
  if (typeof value === 'string' && value.trim()) {
    return value.split(',').map((item) => item.trim()).filter(Boolean)
  }
  return defaultMenusForRole(role)
}
</script>
