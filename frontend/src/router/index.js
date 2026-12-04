import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { isValidUserInfo } from '@/constants/accounts'

/**
 * 角色常量
 * STUDENT    - 学生
 * TEACHER    - 教师/导师
 * ADMIN      - 实验室管理员（运营执行者）
 * SYS_ADMIN  - 系统管理员（配置与合规主权）
 */
const ALL_ROLES = ['STUDENT', 'TEACHER', 'ADMIN', 'SYS_ADMIN']

/**
 * 管理员并集：运营执行层（设备、审批、派单、导出）
 * 注意这里只是「能看到菜单」，真正的写权限以后端 @PreAuthorize 为准，
 * 页面内还需用 canManageUsers / canConfigSystem 区分只读与可写。
 */
const ADMIN_ROLES = ['ADMIN', 'SYS_ADMIN']

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/Login.vue'),
    meta: { title: '登录', requiresAuth: false }
  },
  {
    path: '/forgot-password',
    name: 'ForgotPassword',
    component: () => import('@/views/login/ForgotPassword.vue'),
    meta: { title: '找回密码', requiresAuth: false }
  },
  {
    path: '/',
    component: () => import('@/layouts/MainLayout.vue'),
    redirect: '/dashboard',
    meta: { requiresAuth: true },
    children: [
      { path: 'profile/learning', name: 'BlacklistLearning', component: () => import('@/views/profile/BlacklistLearning.vue'), meta: { title: '学习解除限制', hidden: true, roles: ALL_ROLES } },
      { path: 'system/learning-course', name: 'LearningCourse', component: () => import('@/views/system/LearningCourse.vue'), meta: { title: '学习内容配置', roles: ['SYS_ADMIN'] } },
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/Dashboard.vue'),
        meta: { title: '工作台', icon: 'Odometer', roles: ALL_ROLES }
      },

      // ========== AI 智能助手（全局） ==========
      {
        path: 'ai-chat',
        name: 'AiChat',
        component: () => import('@/views/ai/AiChat.vue'),
        meta: { title: 'AI 智能助手', icon: 'MagicStick', roles: ALL_ROLES }
      },
      {
        path: 'admin-assistant',
        name: 'AdminAssistant',
        component: () => import('@/views/system/AdminAssistant.vue'),
        meta: { title: '管理员工作助手', icon: 'ChatDotRound', roles: ADMIN_ROLES }
      },

      // ========== 基础设备管理 ==========
      {
        path: 'equipment/list',
        name: 'EquipmentList',
        component: () => import('@/views/equipment/EquipmentList.vue'),
        meta: { title: '设备列表', icon: 'Monitor', roles: ALL_ROLES }
      },
      {
        path: 'equipment/category',
        name: 'EquipmentCategory',
        component: () => import('@/views/equipment/EquipmentCategory.vue'),
        meta: { title: '设备分类', icon: 'Menu', roles: ADMIN_ROLES }
      },

      // ========== 预约管理 ==========
      {
        path: 'reservation/list',
        name: 'ReservationList',
        component: () => import('@/views/reservation/ReservationList.vue'),
        meta: { title: '预约记录', icon: 'Calendar', roles: ALL_ROLES }
      },
      {
        path: 'reservation/create',
        name: 'ReservationCreate',
        component: () => import('@/views/reservation/ReservationCreate.vue'),
        meta: { title: '发起预约', icon: 'Plus', roles: ALL_ROLES }
      },
      {
        path: 'reservation/calendar',
        name: 'ReservationCalendar',
        component: () => import('@/views/reservation/ReservationCalendar.vue'),
        meta: { title: '预约日历', icon: 'Calendar', roles: ALL_ROLES }
      },

      // ========== 设备报修 ==========
      {
        path: 'repair/list',
        name: 'RepairList',
        component: () => import('@/views/repair/RepairList.vue'),
        meta: { title: '报修工单', icon: 'Tools', roles: ALL_ROLES }
      },
      {
        path: 'repair/create',
        name: 'RepairCreate',
        component: () => import('@/views/repair/RepairCreate.vue'),
        meta: { title: '发起报修', icon: 'Warning', roles: ALL_ROLES }
      },
      {
        path: 'repair/detail/:id',
        name: 'RepairDetail',
        component: () => import('@/views/repair/RepairDetail.vue'),
        meta: { title: '工单详情', icon: 'Document', hidden: true, roles: ALL_ROLES }
      },

      // ========== 数据统计 ==========
      {
        path: 'statistics',
        name: 'Statistics',
        component: () => import('@/views/statistics/Statistics.vue'),
        meta: { title: '数据统计', icon: 'DataAnalysis', roles: ['ADMIN', 'SYS_ADMIN', 'TEACHER'] }
      },

      // ========== 用户管理（独立一级菜单，位于设备管理上方） ==========
      {
        path: 'system/users',
        name: 'UserManagement',
        component: () => import('@/views/system/UserManagement.vue'),
        meta: { title: '用户管理', icon: 'UserFilled', roles: ADMIN_ROLES, standalone: true }
      },

      // ========== 系统管理（管理员/系统管理员） ==========
      {
        path: 'system/reservation-rule',
        name: 'ReservationRule',
        component: () => import('@/views/system/ReservationRule.vue'),
        meta: { title: '预约规则配置', icon: 'Setting', roles: ['ADMIN', 'SYS_ADMIN'] }
      },
      {
        path: 'system/audit-log',
        name: 'AuditLog',
        component: () => import('@/views/system/AuditLog.vue'),
        meta: { title: '审计日志', icon: 'Document', roles: ADMIN_ROLES }
      },
      {
        path: 'system/ai-knowledge',
        name: 'AiKnowledge',
        component: () => import('@/views/system/AiKnowledge.vue'),
        meta: { title: 'AI 知识库', icon: 'Collection', roles: ['SYS_ADMIN'] }
      },
      // 黑名单管理：与「系统管理」同构的分组菜单，规则配置独立成页
      {
        path: 'system/blacklist',
        name: 'Blacklist',
        component: () => import('@/views/system/Blacklist.vue'),
        meta: { title: '黑名单管理', icon: 'CircleClose', roles: ['SYS_ADMIN'] }
      },
      {
        path: 'system/blacklist-rule',
        name: 'BlacklistRule',
        component: () => import('@/views/system/BlacklistRule.vue'),
        meta: { title: '黑名单规则配置', icon: 'Setting', roles: ['SYS_ADMIN'] }
      },

      // ========== 个人中心 ==========
      {
        path: 'profile',
        name: 'Profile',
        component: () => import('@/views/profile/Profile.vue'),
        meta: { title: '个人中心', icon: 'User', roles: ALL_ROLES }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/error/NotFound.vue'),
    meta: { title: '页面不存在', requiresAuth: false }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// AI 相关路由路径前缀
const AI_ROUTE_PREFIXES = ['/ai-chat', '/admin-assistant', '/reservations/ai/', '/repairs/ai/']

// 路由守卫：认证 + 角色 + userInfo 合法性 + DISABLED 用户 AI 拦截
router.beforeEach((to, from, next) => {
  const userStore = useUserStore()
  const token = userStore.token
  const userRole = userStore.userInfo?.role
  const userStatus = userStore.userInfo?.status

  // --- 拦截 A：token 存在但 userInfo 非法（被篡改 / 非白名单账号） → 强制登出 ---
  if (token && !isValidUserInfo(userStore.userInfo)) {
    console.warn('[路由守卫] 检测到非法 userInfo，强制登出并跳登录页')
    userStore.resetState()
    next({ path: '/login', query: { redirect: to.fullPath } })
    return
  }

  // --- 拦截 B：需要认证但没有 token → 跳登录 ---
  if (to.meta.requiresAuth !== false && !token) {
    next({ path: '/login', query: { redirect: to.fullPath } })
  } else if (to.path === '/login' && token) {
    // 已登录用户访问 /login → 直接进工作台
    next({ path: '/dashboard' })
  } else if (to.meta.roles && userRole && !to.meta.roles.includes(userRole)) {
    // --- 拦截 C：角色不匹配 → 跳工作台 ---
    next({ path: '/dashboard' })
  } else if (userStatus === 'DISABLED' && AI_ROUTE_PREFIXES.some(p => to.path.startsWith(p))) {
    // --- 拦截 D：DISABLED 用户访问 AI 路由 → 跳工作台 ---
    next({ path: '/dashboard', replace: true })
  } else {
    next()
  }
})

export default router
