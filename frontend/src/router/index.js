import { createRouter, createWebHistory } from 'vue-router'
import { authState } from '../stores/auth'

export const menuRoutes = [
  {
    path: '/dashboard',
    title: '可视化大屏',
    icon: 'Monitor',
    roles: ['SUPERADMIN', 'ADMIN', 'USER']
  },
  {
    path: '/projects',
    title: '项目管理',
    icon: 'Folder',
    roles: ['SUPERADMIN', 'ADMIN']
  },
  {
    path: '/products',
    title: '成果管理',
    icon: 'MapLocation',
    roles: ['SUPERADMIN', 'ADMIN']
  },
  {
    path: '/dem',
    title: 'DEM管理',
    icon: 'Picture',
    roles: ['SUPERADMIN', 'ADMIN']
  },
  {
    path: '/profile-analysis',
    title: '剖面分析',
    icon: 'DataAnalysis',
    roles: ['SUPERADMIN', 'ADMIN', 'USER']
  },
  {
    path: '/points',
    title: '监测点',
    icon: 'Location',
    roles: ['SUPERADMIN', 'ADMIN', 'USER']
  },
  {
    path: '/warnings',
    title: '预警记录',
    icon: 'Warning',
    roles: ['SUPERADMIN', 'ADMIN', 'USER']
  },
  {
    path: '/users',
    title: '用户权限',
    icon: 'UserFilled',
    roles: ['SUPERADMIN']
  }
]

export function defaultMenusForRole(role) {
  return menuRoutes
    .filter((item) => item.roles.includes(role || 'USER'))
    .map((item) => item.path)
}

export function userCanAccessMenu(path, user = authState.user) {
  const role = user?.role || 'USER'
  const route = menuRoutes.find((item) => item.path === path)
  if (!route || !route.roles.includes(role)) {
    return false
  }
  if (role === 'SUPERADMIN') {
    return true
  }
  const permissions = Array.isArray(user?.menuPermissions) && user.menuPermissions.length
    ? user.menuPermissions
    : defaultMenusForRole(role)
  return permissions.includes(path)
}

const routes = [
  { path: '/login', component: () => import('../views/Login.vue'), meta: { public: true } },
  { path: '/', redirect: '/dashboard' },
  { path: '/dashboard', component: () => import('../views/Dashboard.vue'), meta: { title: '可视化大屏', fullscreen: true, roles: ['SUPERADMIN', 'ADMIN', 'USER'] } },
  { path: '/projects', component: () => import('../views/ProjectManage.vue'), meta: { title: '项目管理', roles: ['SUPERADMIN', 'ADMIN'] } },
  { path: '/products', component: () => import('../views/ProductManage.vue'), meta: { title: '成果管理', roles: ['SUPERADMIN', 'ADMIN'] } },
  { path: '/dem', component: () => import('../views/DemManage.vue'), meta: { title: 'DEM管理', roles: ['SUPERADMIN', 'ADMIN'] } },
  { path: '/profile-analysis', component: () => import('../views/ProfileAnalysis.vue'), meta: { title: '剖面分析', roles: ['SUPERADMIN', 'ADMIN', 'USER'] } },
  { path: '/points', component: () => import('../views/PointManage.vue'), meta: { title: '监测点管理', roles: ['SUPERADMIN', 'ADMIN', 'USER'] } },
  { path: '/warnings', component: () => import('../views/WarningManage.vue'), meta: { title: '预警管理', roles: ['SUPERADMIN', 'ADMIN', 'USER'] } },
  { path: '/users', component: () => import('../views/UserManage.vue'), meta: { title: '用户权限', roles: ['SUPERADMIN'] } }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach((to) => {
  if (!to.meta.public && !authState.token) {
    return '/login'
  }
  const role = authState.user?.role || 'USER'
  if (to.meta.roles?.length && !to.meta.roles.includes(role)) {
    const firstAllowed = menuRoutes.find((item) => userCanAccessMenu(item.path))
    return firstAllowed?.path || '/login'
  }
  if (!to.meta.public && to.path !== '/' && menuRoutes.some((item) => item.path === to.path) && !userCanAccessMenu(to.path)) {
    const firstAllowed = menuRoutes.find((item) => userCanAccessMenu(item.path))
    return firstAllowed?.path || '/dashboard'
  }
  return true
})

export default router
