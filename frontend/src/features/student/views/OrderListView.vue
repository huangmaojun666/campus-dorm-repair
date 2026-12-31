<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppIcon from '../../../shared/components/AppIcon.vue'
import EmptyState from '../../../shared/components/EmptyState.vue'
import StatusBadge from '../../../shared/components/StatusBadge.vue'
import { STATUS_LABELS, formatDateTime, formatLocation } from '../../../shared/display'
import { toErrorMessage } from '../../../shared/http'
import { studentApi } from '../api/studentApi'
import type { WorkOrderListItem, WorkOrderStatus } from '../api/types'

const route = useRoute()
const router = useRouter()

type TabKey = 'ALL' | 'ACTIVE' | 'PENDING_ACCEPTANCE' | 'PENDING_SUPPLEMENT' | 'CLOSED'

const TABS: { key: TabKey; label: string }[] = [
  { key: 'ALL', label: '全部' },
  { key: 'ACTIVE', label: '处理中' },
  { key: 'PENDING_ACCEPTANCE', label: '待验收' },
  { key: 'PENDING_SUPPLEMENT', label: '待补充' },
  { key: 'CLOSED', label: '已关闭' },
]

const loading = ref(true)
const error = ref('')
const items = ref<WorkOrderListItem[]>([])
const total = ref(0)
const keyword = ref('')

const activeTab = computed<TabKey>(() => {
  const tab = route.query.tab
  return TABS.some((t) => t.key === tab) ? (tab as TabKey) : 'ALL'
})

function matchesTab(item: WorkOrderListItem, tab: TabKey): boolean {
  const effective = item.sharedStatus ?? item.status
  if (tab === 'ALL') return true
  if (tab === 'ACTIVE') return !['CLOSED', 'LINKED'].includes(effective)
  return effective === tab
}

const filtered = computed(() => {
  const key = keyword.value.trim().toLowerCase()
  return items.value.filter((item) => {
    if (!matchesTab(item, activeTab.value)) return false
    if (!key) return true
    const loc = formatLocation(item.location).toLowerCase()
    return item.orderNo.toLowerCase().includes(key) || loc.includes(key)
  })
})

const counts = computed<Record<TabKey, number>>(() => {
  const result = {} as Record<TabKey, number>
  for (const tab of TABS) result[tab.key] = items.value.filter((item) => matchesTab(item, tab.key)).length
  return result
})

function selectTab(tab: TabKey): void {
  void router.replace({ query: tab === 'ALL' ? {} : { tab } })
}

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const page = await studentApi.listWorkOrders({ page: 1, size: 100 })
    items.value = page.items
    total.value = page.total
  } catch (err) {
    error.value = toErrorMessage(err, '工单列表加载失败')
  } finally {
    loading.value = false
  }
}

watch(
  () => route.query.tab,
  () => undefined,
)

onMounted(load)

defineExpose({ reload: load })
</script>

<template>
  <div class="orders-page">
    <header class="orders-head">
      <div>
        <h1>我的报修</h1>
        <p>共 {{ total }} 张工单</p>
      </div>
      <div class="orders-head__tools">
        <label class="search">
          <AppIcon name="list" :size="15" />
          <span class="sr-only">搜索工单</span>
          <input v-model="keyword" type="search" placeholder="搜索工单号或地点" />
        </label>
        <RouterLink to="/repair" class="btn btn--primary btn--sm">
          <AppIcon name="plus" :size="15" :stroke-width="2.4" />
          <span>提交报修</span>
        </RouterLink>
      </div>
    </header>

    <div class="orders-tabs glass-card glass-card--sm">
      <div class="seg" role="tablist" aria-label="工单状态筛选">
        <button
          v-for="tab in TABS"
          :key="tab.key"
          type="button"
          role="tab"
          class="seg__item"
          :class="{ 'seg__item--active': activeTab === tab.key }"
          :aria-selected="activeTab === tab.key"
          @click="selectTab(tab.key)"
        >
          {{ tab.label }}
          <span class="seg__count">{{ loading ? '·' : counts[tab.key] }}</span>
        </button>
      </div>
    </div>

    <div v-if="loading" class="orders-list">
      <div v-for="n in 4" :key="n" class="skeleton orders-skeleton" />
    </div>

    <div v-else-if="error" class="glass-card glass-card--md">
      <EmptyState icon="alert" tone="danger" title="加载失败" :description="error">
        <button type="button" class="btn btn--ghost btn--sm" @click="load">
          <AppIcon name="refresh" :size="14" />
          <span>重试</span>
        </button>
      </EmptyState>
    </div>

    <div v-else-if="!filtered.length" class="glass-card glass-card--md">
      <EmptyState
        icon="inbox"
        :title="keyword ? '没有匹配的工单' : '暂无报修记录'"
        :description="keyword ? '换个关键词试试' : '提交报修后会显示在这里'"
      >
        <RouterLink v-if="!keyword" to="/repair" class="btn btn--primary btn--sm">
          <AppIcon name="plus" :size="14" :stroke-width="2.4" />
          <span>提交报修</span>
        </RouterLink>
        <button v-else type="button" class="btn btn--ghost btn--sm" @click="keyword = ''">清除搜索</button>
      </EmptyState>
    </div>

    <ul v-else class="orders-list">
      <li v-for="item in filtered" :key="item.orderNo">
        <RouterLink :to="`/orders/${item.orderNo}`" class="order-card glass-card glass-card--md glass-card--interactive">
          <div class="order-card__top">
            <span class="order-card__no mono">{{ item.orderNo }}</span>
            <StatusBadge :status="item.sharedStatus ?? item.status" :overdue="item.acceptanceOverdue" />
          </div>
          <div class="order-card__loc">
            <AppIcon name="map-pin" :size="15" />
            <span>{{ formatLocation(item.location) }}</span>
            <span class="order-card__type">{{ item.location.locationType === 'ROOM' ? '房间' : '公共区域' }}</span>
          </div>
          <div class="order-card__bottom">
            <span class="order-card__meta">
              <AppIcon name="clock" :size="14" />
              更新于 {{ formatDateTime(item.updatedAt) }}
            </span>
            <span v-if="item.sharedStatus" class="order-card__shared">
              共享进度：{{ STATUS_LABELS[item.sharedStatus] }}
            </span>
            <span class="order-card__go">
              查看
              <AppIcon name="chevron-right" :size="14" />
            </span>
          </div>
        </RouterLink>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.orders-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.orders-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 14px;
}

.orders-head h1 {
  font-size: clamp(22px, 2.6vw, 28px);
  font-weight: 800;
  letter-spacing: -0.01em;
}

.orders-head p {
  margin-top: 4px;
  font-size: 13px;
  color: var(--c-text-3);
}

.orders-head__tools {
  display: flex;
  align-items: center;
  gap: 10px;
}

.search {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 42px;
  padding: 0 14px;
  border-radius: 14px;
  border: 1px solid rgba(255, 255, 255, 0.9);
  background: rgba(255, 255, 255, 0.62);
  color: var(--c-text-3);
  transition:
    box-shadow 0.24s var(--ease),
    border-color 0.24s var(--ease),
    background 0.24s var(--ease);
}

.search:focus-within {
  border-color: rgba(59, 130, 246, 0.65);
  background: rgba(255, 255, 255, 0.92);
  box-shadow: 0 0 0 4px rgba(59, 130, 246, 0.14);
  color: var(--c-primary);
}

.search input {
  width: 190px;
  border: none;
  background: transparent;
  outline: none;
  font-size: 14px;
  color: var(--c-text);
}

.search input::placeholder {
  color: var(--c-text-3);
}

.orders-tabs {
  padding: 8px;
  overflow-x: auto;
}

.orders-tabs .seg {
  border: none;
  background: transparent;
  padding: 0;
  -webkit-backdrop-filter: none;
  backdrop-filter: none;
}

.orders-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.orders-skeleton {
  height: 118px;
  border-radius: var(--radius-lg);
}

.order-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  color: inherit;
}

.order-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.order-card__no {
  font-size: 14px;
  font-weight: 700;
  color: var(--c-text);
}

.order-card__loc {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 15px;
  font-weight: 700;
  color: var(--c-text);
}

.order-card__loc :deep(.app-icon) {
  color: var(--c-primary);
}

.order-card__type {
  margin-left: 2px;
  padding: 2px 8px;
  border-radius: 999px;
  background: rgba(37, 99, 235, 0.08);
  font-size: 11px;
  font-weight: 600;
  color: var(--c-primary-deep);
}

.order-card__bottom {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding-top: 12px;
  border-top: 1px dashed rgba(148, 178, 214, 0.34);
  font-size: 12px;
  color: var(--c-text-3);
}

.order-card__meta {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-variant-numeric: tabular-nums;
}

.order-card__shared {
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--c-info-soft);
  color: #3f5f82;
  font-weight: 600;
}

.order-card__go {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 2px;
  font-weight: 700;
  color: var(--c-primary);
}

@media (max-width: 768px) {
  .orders-head__tools {
    width: 100%;
  }

  .search {
    flex: 1;
  }

  .search input {
    width: 100%;
  }
}
</style>
