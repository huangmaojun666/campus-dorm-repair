<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import AppIcon from '../../../shared/components/AppIcon.vue'
import StatusBadge from '../../../shared/components/StatusBadge.vue'
import EmptyState from '../../../shared/components/EmptyState.vue'
import { formatDateTime, formatLocation } from '../../../shared/display'
import { toErrorMessage } from '../../../shared/http'
import { studentApi } from '../api/studentApi'
import type { WorkOrderListItem } from '../api/types'

const router = useRouter()
const loading = ref(true)
const error = ref('')
const items = ref<WorkOrderListItem[]>([])
const total = ref(0)
const emergencyContact = ref<string | null>(null)

const stats = computed(() => {
  const count = (statuses: WorkOrderListItem['status'][]) =>
    items.value.filter((item) => statuses.includes(item.status)).length
  return {
    active: items.value.filter((item) => !['CLOSED', 'LINKED'].includes(item.status)).length,
    pendingAcceptance: count(['PENDING_ACCEPTANCE']),
    needSupplement: count(['PENDING_SUPPLEMENT']),
    closed: count(['CLOSED']),
  }
})

const recent = computed(() => items.value.slice(0, 4))

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 11) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const [page, options] = await Promise.all([
      studentApi.listWorkOrders({ page: 1, size: 50 }),
      studentApi.getRepairOptions().catch(() => null),
    ])
    items.value = page.items
    total.value = page.total
    emergencyContact.value = options?.emergencyContact ?? null
  } catch (err) {
    error.value = toErrorMessage(err, '加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="home">
    <section class="home-hero glass-card glass-card--lg">
      <div class="home-hero__text">
        <p class="home-hero__eyebrow">{{ greeting }}</p>
        <h1>需要报修什么？</h1>
      </div>
      <div class="home-hero__actions">
        <RouterLink to="/repair" class="btn btn--primary btn--lg">
          <AppIcon name="plus" :size="18" :stroke-width="2.4" />
          <span>提交报修</span>
        </RouterLink>
        <RouterLink to="/orders" class="btn btn--ghost btn--lg">
          <AppIcon name="list" :size="17" />
          <span>我的报修</span>
        </RouterLink>
      </div>
    </section>

    <p v-if="emergencyContact" class="callout callout--warning">
      <AppIcon name="phone" :size="16" class="callout__icon" />
      <span class="callout__body"><strong class="callout__title">紧急故障：</strong>{{ emergencyContact }}</span>
    </p>

    <section class="home-stats" aria-label="报修概览">
      <RouterLink to="/orders" class="stat glass-card glass-card--md glass-card--interactive">
        <span class="stat__label">处理中</span>
        <strong class="stat__value">{{ loading ? '—' : stats.active }}</strong>
        <AppIcon name="clock" :size="18" class="stat__icon" />
      </RouterLink>
      <RouterLink to="/orders?tab=PENDING_ACCEPTANCE" class="stat glass-card glass-card--md glass-card--interactive">
        <span class="stat__label">待验收</span>
        <strong class="stat__value stat__value--accent">{{ loading ? '—' : stats.pendingAcceptance }}</strong>
        <AppIcon name="check-circle" :size="18" class="stat__icon" />
      </RouterLink>
      <RouterLink to="/orders?tab=PENDING_SUPPLEMENT" class="stat glass-card glass-card--md glass-card--interactive">
        <span class="stat__label">待补充</span>
        <strong class="stat__value stat__value--warning">{{ loading ? '—' : stats.needSupplement }}</strong>
        <AppIcon name="edit" :size="18" class="stat__icon" />
      </RouterLink>
      <RouterLink to="/orders?tab=CLOSED" class="stat glass-card glass-card--md glass-card--interactive">
        <span class="stat__label">已关闭</span>
        <strong class="stat__value stat__value--success">{{ loading ? '—' : stats.closed }}</strong>
        <AppIcon name="check" :size="18" class="stat__icon" />
      </RouterLink>
    </section>

    <section class="home-recent glass-card glass-card--md">
      <header class="home-recent__head">
        <h2>最近报修</h2>
        <RouterLink to="/orders" class="link">
          全部 {{ loading ? '' : total }}
          <AppIcon name="chevron-right" :size="14" />
        </RouterLink>
      </header>

      <div v-if="loading" class="home-recent__list">
        <div v-for="n in 3" :key="n" class="skeleton home-recent__skeleton" />
      </div>

      <EmptyState v-else-if="error" icon="alert" tone="danger" title="加载失败" :description="error">
        <button type="button" class="btn btn--ghost btn--sm" @click="load">
          <AppIcon name="refresh" :size="14" />
          <span>重试</span>
        </button>
      </EmptyState>

      <EmptyState v-else-if="!recent.length" icon="inbox" title="暂无报修记录" description="提交后会显示在这里">
        <RouterLink to="/repair" class="btn btn--primary btn--sm">
          <AppIcon name="plus" :size="14" :stroke-width="2.4" />
          <span>提交报修</span>
        </RouterLink>
      </EmptyState>

      <ul v-else class="home-recent__list">
        <li v-for="item in recent" :key="item.orderNo">
          <RouterLink :to="`/orders/${item.orderNo}`" class="recent-item glass-card glass-card--sm glass-card--interactive">
            <div class="recent-item__main">
              <span class="mono recent-item__no">{{ item.orderNo }}</span>
              <span class="recent-item__loc">
                <AppIcon name="map-pin" :size="14" />
                {{ formatLocation(item.location) }}
              </span>
            </div>
            <div class="recent-item__side">
              <StatusBadge :status="item.sharedStatus ?? item.status" :overdue="item.acceptanceOverdue" />
              <span class="recent-item__time">{{ formatDateTime(item.updatedAt) }}</span>
            </div>
            <AppIcon name="chevron-right" :size="16" class="recent-item__arrow" />
          </RouterLink>
        </li>
      </ul>
    </section>
  </div>
</template>

<style scoped>
.home {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.home-hero {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  background:
    radial-gradient(120% 140% at 100% 0%, rgba(59, 130, 246, 0.24), transparent 55%),
    radial-gradient(90% 120% at 0% 100%, rgba(45, 212, 191, 0.18), transparent 60%),
    var(--glass-bg);
}

.home-hero__eyebrow {
  font-size: 13px;
  font-weight: 600;
  color: var(--c-text-3);
}

.home-hero__text h1 {
  margin-top: 4px;
  font-size: clamp(24px, 3vw, 32px);
  font-weight: 800;
  letter-spacing: -0.01em;
}

.home-hero__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.home-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.stat {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-height: 108px;
  color: inherit;
}

.stat__label {
  font-size: 13px;
  font-weight: 600;
  color: var(--c-text-2);
}

.stat__value {
  font-size: 30px;
  font-weight: 800;
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
  color: var(--c-text);
}

.stat__value--accent {
  color: #4338ca;
}

.stat__value--warning {
  color: #b45309;
}

.stat__value--success {
  color: #047857;
}

.stat__icon {
  position: absolute;
  top: 16px;
  right: 16px;
  color: var(--c-text-3);
  opacity: 0.7;
}

.home-recent {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.home-recent__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.home-recent__head h2 {
  font-size: 16px;
  font-weight: 700;
}

.home-recent__list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.home-recent__skeleton {
  height: 64px;
}

.recent-item {
  display: flex;
  align-items: center;
  gap: 14px;
  color: inherit;
}

.recent-item__main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.recent-item__no {
  font-size: 13px;
  font-weight: 700;
  color: var(--c-text);
}

.recent-item__loc {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  color: var(--c-text-2);
}

.recent-item__side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
}

.recent-item__time {
  font-size: 12px;
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

.recent-item__arrow {
  color: var(--c-text-3);
}

@media (max-width: 768px) {
  .home-stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .home-hero__actions {
    width: 100%;
  }

  .home-hero__actions .btn {
    flex: 1;
  }

  .recent-item__arrow {
    display: none;
  }

  .recent-item {
    flex-wrap: wrap;
  }

  .recent-item__side {
    flex-direction: row;
    align-items: center;
    width: 100%;
    justify-content: space-between;
  }
}
</style>
