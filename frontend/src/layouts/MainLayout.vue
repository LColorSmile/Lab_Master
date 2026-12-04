<template>
  <el-container class="main-layout" :class="{ 'mobile-nav-open': mobileNavOpen }">
    <button v-if="isMobile && mobileNavOpen" class="nav-backdrop" aria-label="关闭导航" @click="closeMobileNav" />
    <!-- 侧边栏 -->
    <el-aside id="app-navigation" :width="isCollapse ? '76px' : '232px'" class="sidebar" :class="{ collapsed: isCollapse }" :inert="isMobile && !mobileNavOpen" aria-label="主导航">
      <router-link to="/dashboard" class="logo-area" aria-label="LabMaster 工作台">
        <svg class="logo-icon" viewBox="0 0 32 36" fill="none" aria-hidden="true">
          <path d="M11 3h10M13 3v10L4 29a3 3 0 0 0 2.6 4.5h18.8A3 3 0 0 0 28 29l-9-16V3M9 23h14" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
        <span v-if="!isCollapse" class="logo-text"><strong>LabMaster</strong><small>实验室管理平台</small></span>
      </router-link>
      <el-menu
        :default-active="activeMenu"
        :collapse="isCollapse"
        :collapse-transition="false"
        router
        class="navigation-menu"
        background-color="transparent"
        text-color="#bdcadd"
        active-text-color="#ffffff"
        @select="closeMobileNav"
      >
        <template v-for="menu in menuList" :key="menu.path">
          <!-- 无子菜单 -->
          <el-menu-item v-if="!menu.children || !menu.children.length" :index="menu.path" :class="{ 'section-start': menu.sectionStart }">
            <el-icon><component :is="menu.meta?.icon === 'Tools' ? RepairIcon : menu.meta?.icon || 'Document'" /></el-icon>
            <template #title>{{ menu.meta?.title || menu.name }}</template>
          </el-menu-item>
          <!-- 有子菜单 -->
          <el-sub-menu v-else :index="menu.path" :class="{ 'section-start': menu.sectionStart }">
            <template #title>
              <el-icon><component :is="menu.meta?.icon || 'Folder'" /></el-icon>
              <span>{{ menu.meta?.title || menu.name }}</span>
            </template>
            <el-menu-item
              v-for="child in menu.children.filter(c => !c.meta?.hidden)"
              :key="child.path"
              :index="resolvePath(child.path)"
            >
              <el-icon><component :is="child.meta?.icon || 'Document'" /></el-icon>
              <template #title>{{ child.meta?.title }}</template>
            </el-menu-item>
          </el-sub-menu>
        </template>
      </el-menu>
      <el-dropdown trigger="click" placement="top-start" class="sidebar-account" @command="handleCommand">
        <button class="account-button" :class="{ compact: isCollapse }" :aria-label="`${displayName}，账户菜单`">
          <el-avatar :size="38" :src="userStore.userInfo?.avatar">{{ displayName[0] }}</el-avatar>
          <span v-if="!isCollapse" class="account-copy"><strong>{{ displayName }}</strong><small>{{ roleLabel }}</small></span>
          <el-icon v-if="!isCollapse" class="account-arrow"><ArrowDown /></el-icon>
        </button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="profile">个人中心</el-dropdown-item>
            <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </el-aside>

    <!-- 主体 -->
    <el-container class="workspace">
      <!-- 顶部栏 -->
      <el-header class="header">
        <div class="header-left">
          <button class="collapse-btn" :aria-label="isMobile ? '打开导航' : isCollapse ? '展开导航' : '收起导航'" :aria-expanded="isMobile ? mobileNavOpen : !isCollapse" aria-controls="app-navigation" @click="toggleNavigation">
            <el-icon><Fold v-if="!isCollapse && !isMobile" /><Expand v-else /></el-icon>
          </button>
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/dashboard' }">首页</el-breadcrumb-item>
            <el-breadcrumb-item
              v-for="(item, idx) in breadcrumbs"
              :key="idx"
            >{{ item.meta?.title }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="header-right">
          <ReservationReminders :blocked="noticesLoading || blacklistRecords.length > 0 || approvalNotices.length > 0" />
          <span class="header-date"><el-icon><Calendar /></el-icon>{{ currentDate }}</span>
          <el-dropdown trigger="click" @command="handleCommand">
            <button class="user-info" aria-label="账户菜单">
              <el-icon><User /></el-icon>
              <span class="nickname">{{ displayName }}</span>
              <el-icon><ArrowDown /></el-icon>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">
                  <el-icon><User /></el-icon>个人中心
                </el-dropdown-item>
                <el-dropdown-item divided command="logout">
                  <el-icon><SwitchButton /></el-icon>退出登录
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <!-- 内容区 -->
      <el-main class="main-content">
        <router-view v-slot="{ Component }">
          <transition name="fade" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </el-main>
    </el-container>

    <!-- 预约通过提醒弹窗（登录进入系统后弹出，自动消失，也可手动关闭） -->
    <ApprovalNotice
      :notices="approvalNotices"
      :duration="approvalNoticeDuration"
      @close="handleNoticeClose"
    />

    <!-- 黑名单提醒弹窗（登录后强制确认，只能手动关闭，优先级高于预约通过提醒） -->
    <BlacklistNotice
      :records="blacklistRecords"
      @learn="openLearning"
      @close="handleBlacklistClose"
    />
  </el-container>
</template>

<script setup>
import { ref, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import { ArrowDown, Calendar, Expand, Fold, SwitchButton, User, House } from '@element-plus/icons-vue'
import RepairIcon from '@/components/RepairIcon.vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { getMyApprovalNotices } from '@/api/reservation'
import { getMyBlacklist } from '@/api/system'
import ApprovalNotice from '@/components/ApprovalNotice.vue'
import BlacklistNotice from '@/components/BlacklistNotice.vue'
import ReservationReminders from '@/components/ReservationReminders.vue'

const noticesLoading = ref(true)
function openLearning() { handleBlacklistClose(); router.push('/profile/learning') }

const userStore = useUserStore()
const route = useRoute()
const router = useRouter()

const isCollapse = ref(false)
const mobileMedia = window.matchMedia('(max-width: 767px)')
const isMobile = ref(mobileMedia.matches)
const mobileNavOpen = ref(false)
const displayName = computed(() => userStore.userInfo?.nickname || userStore.userInfo?.username || '用户')
const roleLabel = computed(() => ({ SYS_ADMIN: '系统管理员', ADMIN: '实验室管理员', TEACHER: '教师', STUDENT: '学生' }[userRole.value] || '用户'))
const currentDate = new Intl.DateTimeFormat('zh-CN', { year: 'numeric', month: 'long', day: 'numeric' }).format(new Date())

function closeMobileNav() { mobileNavOpen.value = false }
function toggleNavigation() {
  if (isMobile.value) mobileNavOpen.value = !mobileNavOpen.value
  else isCollapse.value = !isCollapse.value
}
function syncViewport(event) {
  isMobile.value = event.matches
  if (event.matches) isCollapse.value = false
  closeMobileNav()
}
function handleEscape(event) { if (event.key === 'Escape') closeMobileNav() }
watch(() => route.fullPath, closeMobileNav)
onMounted(() => {
  mobileMedia.addEventListener('change', syncViewport)
  window.addEventListener('keydown', handleEscape)
})
onBeforeUnmount(() => {
  mobileMedia.removeEventListener('change', syncViewport)
  window.removeEventListener('keydown', handleEscape)
})

// ========== 预约通过提醒 ==========
// 用户登录进入系统后拉取「已通过」的预约；同一用户的多条预约合并成一条公告弹出
const approvalNotices = ref([])

// 展示时长：单段时间段为 3 秒；合并的时间段越多文案越长，适当延长（上限 8 秒）
const approvalNoticeDuration = ref(3000)
const NOTICE_BASE_DURATION = 3000
const NOTICE_PER_EXTRA_SEGMENT = 800
const NOTICE_MAX_DURATION = 8000

// 文案里最多展示的时间段数量，超出部分用「等等」概括，避免弹窗文案过长
const NOTICE_MAX_VISIBLE_SEGMENTS = 2

/** 已弹过窗的预约 id：按用户 id 记在 localStorage，避免每次登录重复弹 */
const NOTICE_STORAGE_KEY = 'approvalNoticedIds'
const NOTICE_KEEP_MAX = 300

function currentUid() {
  return String(userStore.userInfo?.id ?? 'anonymous')
}

function readNoticedIds() {
  try {
    const all = JSON.parse(localStorage.getItem(NOTICE_STORAGE_KEY) || '{}')
    const ids = all[currentUid()]
    return Array.isArray(ids) ? ids : []
  } catch {
    return []
  }
}

function writeNoticedIds(ids) {
  try {
    const all = JSON.parse(localStorage.getItem(NOTICE_STORAGE_KEY) || '{}')
    all[currentUid()] = ids.slice(-NOTICE_KEEP_MAX)
    localStorage.setItem(NOTICE_STORAGE_KEY, JSON.stringify(all))
  } catch {
    // 本地存储不可用时忽略，最多下次登录重复提示
  }
}

/** 后端返回 "yyyy-MM-dd HH:mm:ss"，这里统一裁到分钟 */
function toMinute(value) {
  return String(value || '').replace('T', ' ').slice(0, 16)
}

/**
 * 把多条预约的时间段合并成一段文本
 * 规则：按开始时间升序 → 去掉完全重复的时间段 → 真正重叠的区间合并为一段
 *（首尾相接的两段视为两次独立预约，保持分开），最后用 "+" 连接
 */
function mergeTimeRanges(list) {
  const ranges = list
    .map(item => ({ start: toMinute(item.startTime), end: toMinute(item.endTime) }))
    .filter(r => r.start && r.end)
    // "yyyy-MM-dd HH:mm" 定长字符串，字典序即时间序
    .sort((a, b) => a.start.localeCompare(b.start))

  const merged = []
  for (const cur of ranges) {
    const last = merged[merged.length - 1]
    if (!last) {
      merged.push({ ...cur })
      continue
    }
    // 完全重复的时间段直接忽略
    if (cur.start === last.start && cur.end === last.end) continue
    // 与上一段有重叠 → 合并
    if (cur.start < last.end) {
      if (cur.end > last.end) last.end = cur.end
      continue
    }
    merged.push({ ...cur })
  }
  return merged
}

/**
 * 弹窗文案模板：时间段之间用 + 连接
 * 超过 2 段时只展示前 2 段，其余用「等等」概括，避免文案过长撑爆弹窗
 *   1 段 → 你在A的预约…
 *   2 段 → 你在A+B的预约…
 *   3 段及以上 → 你在A+B等等的预约…
 */
function buildNoticeText(name, ranges) {
  const shown = ranges
    .slice(0, NOTICE_MAX_VISIBLE_SEGMENTS)
    .map(r => `${r.start}~${r.end}`)
    .join('+')
  const more = ranges.length > NOTICE_MAX_VISIBLE_SEGMENTS ? '等等' : ''
  return `亲爱的${name}，你在${shown}${more}的预约成功通过，祝您实验顺利。`
}

async function loadApprovalNotices() {
  if (!userStore.token) return
  try {
    const list = await getMyApprovalNotices()
    if (!Array.isArray(list) || list.length === 0) return

    const noticedIds = readNoticedIds()
    const fresh = list.filter(item => !noticedIds.includes(item.id))
    if (fresh.length === 0) return

    const fallbackName = userStore.userInfo?.nickname || userStore.userInfo?.username || '用户'
    const ranges = mergeTimeRanges(fresh)
    if (ranges.length === 0) return

    // 同一用户无论有几条预约通过，都只弹一条公告，时间段合并展示
    approvalNotices.value = [{
      id: `merged-${fresh.map(item => item.id).join('-')}`,
      text: buildNoticeText(fresh[0].userName || fallbackName, ranges)
    }]
    // 停留时长按「实际展示出来的」段数算：超过 2 段也只显示 2 段，文案不再变长，不必继续加时间
    const visibleSegments = Math.min(ranges.length, NOTICE_MAX_VISIBLE_SEGMENTS)
    approvalNoticeDuration.value = Math.min(
      NOTICE_BASE_DURATION + Math.max(0, visibleSegments - 1) * NOTICE_PER_EXTRA_SEGMENT,
      NOTICE_MAX_DURATION
    )

    // 立即登记为已提示，防止刷新页面后重复弹出
    writeNoticedIds([...noticedIds, ...fresh.map(item => item.id)])
  } catch (e) {
    // 通知属于附加能力，失败不影响系统正常使用
    console.warn('[approvalNotice] 加载预约通过通知失败', e)
  }
}

function handleNoticeClose(id) {
  approvalNotices.value = approvalNotices.value.filter(item => item.id !== id)
}

// ========== 黑名单提醒 ==========
// 与预约通过提醒不同：这里不做「已提示」去重，每次登录都会重新拉取并弹出，
// 只要记录仍在生效期内就会持续提醒，直到管理员解除或到期自动失效。
const blacklistRecords = ref([])

/** @returns {boolean} 是否存在生效中的黑名单记录 */
async function loadBlacklistNotice() {
  if (!userStore.token) return false
  try {
    const list = await getMyBlacklist()
    if (!Array.isArray(list) || list.length === 0) return false
    blacklistRecords.value = list
    return true
  } catch (e) {
    // 提醒属于附加能力，失败不影响系统正常使用
    console.warn('[blacklistNotice] 加载我的黑名单失败', e)
    return false
  }
}

function handleBlacklistClose() {
  blacklistRecords.value = []
}

onMounted(async () => {
  // 弹窗优先级：黑名单提醒 > 预约通过提醒。
  // 命中黑名单时本次直接跳过预约通过提醒，且不写入 localStorage，
  // 这些「已通过」的预约会留到解除黑名单后的下次登录再提示。
  const banned = await loadBlacklistNotice()
  if (!banned) {
    await loadApprovalNotices()
  }
  noticesLoading.value = false
})

// 当前激活菜单路径
const activeMenu = computed(() => {
  if (route.path === '/reservation/create') return '/reservation/list'
  if (route.path === '/repair/create' || route.path.startsWith('/repair/detail/')) return '/repair/list'
  return route.path
})

// 把路由的相对 path 转成绝对路径（Vue Router children.path 通常不带前导 /）
function resolvePath(p) {
  if (!p) return '/'
  return p.startsWith('/') ? p : '/' + p
}

// 面包屑
const breadcrumbs = computed(() => {
  return route.matched.filter(r => r.meta?.title)
})

// 当前用户角色
const userRole = computed(() => userStore.userInfo?.role || 'STUDENT')
// 当前用户状态（DISABLED 用户隐藏 AI 功能）
const isDisabled = computed(() => userStore.userInfo?.status === 'DISABLED')

// 判断路由项是否对当前角色可见
function isRouteVisible(route) {
  if (!route.meta?.roles) return true
  return route.meta.roles.includes(userRole.value)
}

// 根据路由配置自动生成菜单（过滤 hidden + 角色）
const menuList = computed(() => {
  const root = router.options.routes.find(r => r.path === '/')
  if (!root || !root.children) return []

  // 高频页面直接进入；只有包含多个配置页的管理模块使用子菜单。
  // 发起预约/报修仍可从工作台和相应列表页进入。
  const groups = [
    { title: '工作台', icon: House, items: ['dashboard'] },
    { title: '设备管理', icon: 'Monitor', items: ['equipment/list'] },
    { title: '预约管理', icon: 'Calendar', items: ['reservation/list'] },
    { title: '预约日历', icon: 'Calendar', items: ['reservation/calendar'] },
    { title: '报修管理', icon: 'Tools', items: ['repair/list'] },
    { title: '数据统计', icon: 'DataAnalysis', items: ['statistics'] },
    ...(isDisabled.value ? [] : [{ title: 'AI 助手', icon: 'ChatDotRound', items: ['ai-chat'] }]),
    ...(isDisabled.value ? [] : [{ title: '管理员工作助手', icon: 'MagicStick', items: ['admin-assistant'] }]),
    { title: '用户管理', icon: 'UserFilled', items: ['system/users'], sectionStart: true },
    { title: '设备分类', icon: 'Menu', items: ['equipment/category'] },
    { title: '系统管理', icon: 'Setting', items: ['system/reservation-rule', 'system/ai-knowledge', 'system/audit-log'] },
    { title: '黑名单管理', icon: 'CircleClose', items: ['system/blacklist', 'system/blacklist-rule', 'system/learning-course'] },
    { title: '个人中心', icon: 'User', items: ['profile'], sectionStart: !['ADMIN', 'SYS_ADMIN'].includes(userRole.value) }
  ]

  return groups
    .map(g => {
      const children = g.items
        .map(p => root.children.find(c => c.path === p))
        .filter(c => c && !c.meta?.hidden && isRouteVisible(c))
      if (children.length === 0) return null
      return {
        path: '/' + children[0].path,
        meta: { title: g.title, icon: g.icon },
        children: children.length > 1 ? children : [],
        sectionStart: g.sectionStart
      }
    })
    .filter(Boolean)
})

function handleCommand(cmd) {
  if (cmd === 'profile') {
    router.push('/profile')
  } else if (cmd === 'logout') {
    userStore.logout().finally(() => {
      router.push('/login')
    })
  }
}
</script>

<style scoped>
.main-layout { height: 100vh; height: 100dvh; overflow: hidden; }
.workspace { min-width: 0; }
.sidebar {
  background: #14243b; color: #bdcadd; display: flex; flex-direction: column;
  flex-shrink: 0; overflow: hidden; transition: width .2s ease;
}
.logo-area { height: 92px; flex-shrink: 0; display: flex; align-items: center; gap: 14px; padding: 0 24px; text-decoration: none; color: #fff; white-space: nowrap; }
.logo-icon { width: 32px; height: 38px; flex-shrink: 0; }
.sidebar.collapsed .logo-area { padding: 0; justify-content: center; }
.logo-text { display: flex; flex-direction: column; gap: 5px; }
.logo-text strong { font-size: 23px; letter-spacing: .3px; font-weight: 650; }
.logo-text small { font-size: 12px; color: #9fb0c8; letter-spacing: 1.2px; }
.navigation-menu { flex: 1; min-height: 0; overflow: auto; padding: 4px 12px 14px; }
.navigation-menu:not(.el-menu--collapse) { width: 232px; }
.navigation-menu.el-menu--collapse { width: 76px; }
.navigation-menu :deep(.el-menu-item), .navigation-menu :deep(.el-sub-menu__title) {
  height: 46px; line-height: 46px; margin-bottom: 5px; border-radius: 8px;
  padding-left: 14px !important; font-size: 14px; letter-spacing: .2px;
}
.navigation-menu :deep(.el-icon) { font-size: 21px; margin-right: 13px; }
.navigation-menu :deep(.el-sub-menu__icon-arrow) { font-size: 12px; margin-right: 0; }
.navigation-menu :deep(.el-menu-item:hover), .navigation-menu :deep(.el-sub-menu__title:hover) { background: #20334e; color: #fff; }
.navigation-menu :deep(.el-menu-item.is-active) { background: #3269e8; color: #fff; box-shadow: 0 3px 10px #071d4e25; }
.navigation-menu :deep(.el-menu) { background: transparent; }
.navigation-menu :deep(.el-sub-menu .el-menu-item) { padding-left: 24px !important; min-width: 0; height: 40px; line-height: 40px; font-size: 13px; }
.navigation-menu :deep(.el-sub-menu .el-menu-item .el-icon) { font-size: 16px; }
.navigation-menu :deep(.section-start) { margin-top: 22px; position: relative; }
.navigation-menu :deep(.section-start)::before { content: ''; position: absolute; top: -12px; left: 10px; right: 10px; border-top: 1px solid #ffffff16; }
.navigation-menu::-webkit-scrollbar { width: 4px; }
.navigation-menu::-webkit-scrollbar-thumb { background: #ffffff26; }
.sidebar-account { display: block; padding: 14px 16px; border-top: 1px solid #ffffff0d; }
.account-button { width: 100%; display: flex; align-items: center; gap: 11px; border: 0; border-radius: 8px; background: none; color: #fff; cursor: pointer; text-align: left; padding: 5px 0; }
.account-button.compact { justify-content: center; }
.account-button .el-avatar { background: #dce7fa; color: #3269e8; font-weight: 600; flex-shrink: 0; }
.account-copy { min-width: 0; display: flex; flex-direction: column; gap: 5px; }
.account-copy strong { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 14px; font-weight: 500; }
.account-copy small { font-size: 11px; color: #94a7c0; }
.account-arrow { margin-left: auto; font-size: 12px; }
.header { height: 64px; flex-shrink: 0; background: #fff; display: flex; justify-content: space-between; align-items: center; border-bottom: 1px solid var(--app-border); padding: 0 28px; gap: 16px; }
.header-left, .header-right { display: flex; align-items: center; gap: 18px; min-width: 0; }
.header-left :deep(.el-breadcrumb__inner) { color: #7b889b; font-weight: 400; }
.header-left :deep(.el-breadcrumb__item:last-child .el-breadcrumb__inner) { color: #172b45; font-weight: 600; }
.collapse-btn { display: inline-flex; align-items: center; justify-content: center; border: 0; background: transparent; border-radius: 6px; width: 28px; height: 32px; color: #687891; cursor: pointer; font-size: 19px; }
.collapse-btn:hover { background: #edf3ff; color: #3269e8; }
.header-date { display: flex; align-items: center; gap: 8px; font-size: 13px; color: #687891; white-space: nowrap; padding-right: 20px; border-right: 1px solid var(--app-border); }
.header-date .el-icon { font-size: 17px; }
.user-info { display: flex; align-items: center; gap: 9px; cursor: pointer; padding: 8px 0 8px 4px; border: 0; background: transparent; color: #526078; border-radius: 6px; }
.user-info:hover { color: #3269e8; }
.nickname { font-size: 13px; max-width: 110px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.main-content { background: var(--app-background); padding: 0; overflow: auto; min-width: 0; }
.fade-enter-active, .fade-leave-active { transition: opacity .12s ease; }
.fade-enter-from, .fade-leave-to { opacity: 0; }
.nav-backdrop { display: none; }
@media (max-width: 1050px) { .header-date { display: none; } }
@media (max-width: 767px) {
  /* 低于 Element Plus 弹层的 2000 起始层级，账户菜单可显示在导航上方。 */
  .sidebar { position: fixed; z-index: 1999; left: 0; top: 0; bottom: 0; transform: translateX(-100%); transition: transform .2s ease; }
  .mobile-nav-open .sidebar { transform: translateX(0); }
  .nav-backdrop { display: block; position: fixed; z-index: 1998; inset: 0; width: 100%; height: 100%; background: #10223d66; border: 0; cursor: pointer; }
  .header { padding: 0 16px; height: 60px; }
  .header-left { gap: 10px; }
  .nickname { max-width: 70px; }
  .header-right { gap: 0; }
}
</style>
