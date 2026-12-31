<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppIcon from '../../shared/components/AppIcon.vue'
import { useSessionStore } from './stores/session'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()

const isStudent = computed(() => session.role === 'STUDENT')
const isStaff = computed(() => session.role === 'DORM_ADMIN' || session.role === 'REPAIR_WORKER')
const showShell = computed(() => route.meta.shell === 'student' && isStudent.value)
const showBare = computed(() => !showShell.value && (route.meta.shell === 'bare' || !session.role))

const navItems = [
  { to: '/home', label: '首页', icon: 'home' },
  { to: '/repair', label: '报修', icon: 'plus' },
  { to: '/orders', label: '我的报修', icon: 'list' },
]

const staffLinks = computed(() => {
  if (session.role === 'DORM_ADMIN') {
    return [
      { to: '/staff/workbench', label: '工作台', icon: 'shield' },
      { to: '/staff/locations', label: '地点维护', icon: 'map-pin' },
    ]
  }
  return [{ to: '/staff/tasks', label: '我的任务', icon: 'wrench' }]
})

const currentTitle = computed(() => (route.meta.title as string | undefined) ?? '校园宿舍报修')

function isActive(to: string): boolean {
  if (to === '/orders') return route.path === '/orders' || route.path.startsWith('/orders/')
  if (to === '/home') return route.path === '/home'
  return route.path === to
}

async function handleLogout(): Promise<void> {
  await session.logout()
  await router.replace('/login')
}
</script>

<template>
  <div class="app-shell">
    <!-- 学生端：顶部毛玻璃导航 + 移动端底部标签栏 -->
    <template v-if="showShell">
      <header class="top-nav">
        <div class="top-nav__inner">
          <RouterLink to="/home" class="brand" aria-label="校园宿舍报修首页">
            <span class="brand__mark"><AppIcon name="wrench" :size="19" /></span>
            <span class="brand__text">校园宿舍报修</span>
          </RouterLink>

          <nav class="top-nav__links" aria-label="主导航">
            <RouterLink
              v-for="item in navItems"
              :key="item.to"
              :to="item.to"
              class="top-nav__link"
              :class="{ 'top-nav__link--active': isActive(item.to) }"
            >
              <AppIcon :name="item.icon" :size="16" />
              <span>{{ item.label }}</span>
            </RouterLink>
          </nav>

          <div class="top-nav__right">
            <RouterLink to="/repair" class="btn btn--primary btn--sm top-nav__cta">
              <AppIcon name="plus" :size="15" :stroke-width="2.4" />
              <span>提交报修</span>
            </RouterLink>
            <span class="top-nav__user" :title="`当前账号 ${session.accountId ?? ''}`">
              <AppIcon name="user" :size="15" />
              <span>学生</span>
            </span>
            <button type="button" class="btn btn--ghost btn--sm btn--icon" aria-label="退出登录" title="退出登录" @click="handleLogout">
              <AppIcon name="logout" :size="16" />
            </button>
          </div>
        </div>
      </header>

      <main class="app-main">
        <RouterView v-slot="{ Component }">
          <Transition name="page" mode="out-in">
            <component :is="Component" :key="route.path" />
          </Transition>
        </RouterView>
      </main>

      <nav class="tab-bar" aria-label="底部导航">
        <RouterLink
          v-for="item in navItems"
          :key="item.to"
          :to="item.to"
          class="tab-bar__item"
          :class="{ 'tab-bar__item--active': isActive(item.to) }"
        >
          <AppIcon :name="item.icon" :size="20" />
          <span>{{ item.label }}</span>
        </RouterLink>
      </nav>
    </template>

    <template v-else-if="showBare">
      <!-- 登录页等裸页面 -->
      <RouterView v-slot="{ Component }">
        <Transition name="page" mode="out-in">
          <component :is="Component" :key="route.path" />
        </Transition>
      </RouterView>
    </template>

    <template v-else>
      <!-- 工作台壳层（成员二页面直接复用） -->
      <header class="top-nav top-nav--staff">
        <div class="top-nav__inner">
          <RouterLink :to="staffLinks[0]?.to ?? '/staff/workbench'" class="brand">
            <span class="brand__mark brand__mark--staff"><AppIcon name="wrench" :size="19" /></span>
            <span class="brand__text">校园宿舍报修 · {{ currentTitle }}</span>
          </RouterLink>
          <nav class="top-nav__links" aria-label="工作台导航">
            <RouterLink
              v-for="item in staffLinks"
              :key="item.to"
              :to="item.to"
              class="top-nav__link"
              :class="{ 'top-nav__link--active': route.path === item.to }"
            >
              <AppIcon :name="item.icon" :size="16" />
              <span>{{ item.label }}</span>
            </RouterLink>
          </nav>
          <div class="top-nav__right">
            <span class="top-nav__user">
              <AppIcon name="user" :size="15" />
              <span>{{ session.role === 'DORM_ADMIN' ? '宿舍管理员' : '维修人员' }}</span>
            </span>
            <button type="button" class="btn btn--ghost btn--sm btn--icon" aria-label="退出登录" title="退出登录" @click="handleLogout">
              <AppIcon name="logout" :size="16" />
            </button>
          </div>
        </div>
      </header>
      <main class="app-main app-main--staff">
        <RouterView v-slot="{ Component }">
          <Transition name="page" mode="out-in">
            <component :is="Component" :key="route.path" />
          </Transition>
        </RouterView>
      </main>
    </template>
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.app-main {
  flex: 1;
  width: 100%;
  max-width: 1120px;
  margin: 0 auto;
  padding: 28px 24px 56px;
}

.app-main--staff {
  max-width: none;
  padding: 20px 24px 40px;
}

/* 顶部导航 */
.top-nav {
  position: sticky;
  top: 0;
  z-index: 50;
  background: rgba(255, 255, 255, 0.56);
  -webkit-backdrop-filter: blur(22px) saturate(170%);
  backdrop-filter: blur(22px) saturate(170%);
  border-bottom: 1px solid rgba(255, 255, 255, 0.72);
  box-shadow: 0 8px 24px -20px rgba(30, 64, 120, 0.35);
}

.top-nav__inner {
  display: flex;
  align-items: center;
  gap: 20px;
  height: var(--nav-height);
  max-width: 1120px;
  margin: 0 auto;
  padding: 0 24px;
}

.top-nav--staff .top-nav__inner {
  max-width: none;
}

.brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font-weight: 800;
  font-size: 15px;
  letter-spacing: 0.01em;
  color: var(--c-text);
  white-space: nowrap;
}

.brand__mark {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border-radius: 12px;
  color: #fff;
  background: linear-gradient(135deg, #3b82f6, #4f46e5);
  box-shadow: 0 10px 18px -10px rgba(37, 99, 235, 0.7), inset 0 1px 0 rgba(255, 255, 255, 0.35);
}

.brand__mark--staff {
  background: linear-gradient(135deg, #0ea5e9, #6366f1);
}

.top-nav__links {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-left: 8px;
}

.top-nav__link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  border-radius: 12px;
  font-size: 14px;
  font-weight: 600;
  color: var(--c-text-2);
  transition:
    background 0.26s var(--ease),
    color 0.26s var(--ease);
}

.top-nav__link:hover {
  color: var(--c-text);
  background: rgba(255, 255, 255, 0.6);
}

.top-nav__link--active {
  color: var(--c-primary-deep);
  background: rgba(255, 255, 255, 0.86);
  box-shadow: 0 8px 16px -12px rgba(30, 64, 120, 0.45);
}

.top-nav__right {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 10px;
}

.top-nav__user {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.6);
  border: 1px solid rgba(255, 255, 255, 0.85);
  font-size: 13px;
  font-weight: 600;
  color: var(--c-text-2);
}

/* 移动端底部标签栏 */
.tab-bar {
  display: none;
}

@media (max-width: 768px) {
  .top-nav__links,
  .top-nav__cta,
  .top-nav__user {
    display: none;
  }

  .top-nav__inner {
    padding: 0 16px;
    gap: 10px;
  }

  .brand__text {
    font-size: 14px;
  }

  .app-main {
    padding: 18px 16px calc(var(--tabbar-height) + 28px);
  }

  .app-main--staff {
    padding: 14px 12px 28px;
  }

  .tab-bar {
    position: fixed;
    inset: auto 0 0 0;
    z-index: 60;
    display: grid;
    grid-template-columns: repeat(3, 1fr);
    height: var(--tabbar-height);
    padding-bottom: env(safe-area-inset-bottom);
    background: rgba(255, 255, 255, 0.72);
    -webkit-backdrop-filter: blur(24px) saturate(170%);
    backdrop-filter: blur(24px) saturate(170%);
    border-top: 1px solid rgba(255, 255, 255, 0.85);
    box-shadow: 0 -10px 28px -22px rgba(30, 64, 120, 0.45);
  }

  .tab-bar__item {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 3px;
    font-size: 11px;
    font-weight: 600;
    color: var(--c-text-3);
    transition: color 0.22s var(--ease);
  }

  .tab-bar__item--active {
    color: var(--c-primary);
  }
}
</style>
