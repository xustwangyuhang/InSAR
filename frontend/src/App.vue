<template>
  <router-view v-if="$route.meta.public" />
  <router-view v-else-if="$route.meta.fullscreen" />
  <div v-else :class="['app-shell', { 'nav-collapsed': isNavCollapsed }]">
    <aside class="side-nav">
      <div class="brand">
        <div class="brand-mark">In</div>
        <div class="brand-copy">
          <strong>InSAR监测</strong>
          <span>形变可视化大屏</span>
        </div>
      </div>
      <el-button
        class="collapse-toggle"
        circle
        :icon="collapseIcon"
        :title="isNavCollapsed ? '展开菜单' : '折叠菜单'"
        :aria-label="isNavCollapsed ? '展开菜单' : '折叠菜单'"
        @click="isNavCollapsed = !isNavCollapsed"
      />
      <el-menu
        :default-active="$route.path"
        :collapse="isNavCollapsed"
        :collapse-transition="false"
        router
        class="nav-menu"
      >
        <el-menu-item v-for="item in visibleMenus" :key="item.path" :index="item.path">
          <el-icon><component :is="icons[item.icon]" /></el-icon>
          <span>{{ item.title }}</span>
        </el-menu-item>
      </el-menu>
    </aside>
    <main class="main-area">
      <header class="topbar">
        <div>
          <span class="page-kicker">InSAR SQL System</span>
          <h1>{{ $route.meta.title || 'InSAR形变监测可视化大屏系统' }}</h1>
        </div>
        <div class="top-actions">
          <el-button :icon="Download" tag="a" href="/downloads/insar_mysql.sql" download>
            下载SQL
          </el-button>
          <span class="role-chip">{{ roleLabel }}</span>
          <span class="user-chip">{{ authState.user?.realName || authState.user?.username }}</span>
          <el-button :icon="SwitchButton" @click="logout">退出</el-button>
        </div>
      </header>
      <router-view />
    </main>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  DataAnalysis,
  Download,
  Expand,
  Folder,
  Fold,
  Location,
  MapLocation,
  Monitor,
  Picture,
  SwitchButton,
  UserFilled,
  Warning
} from '@element-plus/icons-vue'
import { menuRoutes, userCanAccessMenu } from './router'
import { authState, clearSession } from './stores/auth'

const router = useRouter()
const icons = { DataAnalysis, Download, Folder, Location, MapLocation, Monitor, Picture, SwitchButton, UserFilled, Warning }
const isNavCollapsed = ref(false)
const collapseIcon = computed(() => (isNavCollapsed.value ? Expand : Fold))
const roleNames = {
  SUPERADMIN: '超级管理员',
  ADMIN: '管理员',
  USER: '用户'
}
const visibleMenus = computed(() => {
  return menuRoutes.filter((item) => userCanAccessMenu(item.path))
})
const roleLabel = computed(() => roleNames[authState.user?.role] || '用户')

function logout() {
  clearSession()
  router.replace('/login')
}
</script>
