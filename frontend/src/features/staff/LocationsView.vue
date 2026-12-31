<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { staffApi } from './workbench/staffApi'
import { toErrorMessage } from './workbench/api'
import EmptyState from '../../shared/components/EmptyState.vue'
import {
  LOCATION_TYPE_LABELS,
  type BuildingOption,
  type CreateLocationRequest,
  type EditLocationRequest,
  type LocationResponse,
  type LocationType,
} from './workbench/types'

const loading = ref(false)
const buildings = ref<BuildingOption[]>([])
const buildingId = ref<string>('')
const locations = ref<LocationResponse[]>([])
const typeFilter = ref<'ALL' | LocationType>('ALL')

const dialogVisible = ref(false)
const editing = ref<LocationResponse | null>(null)
const form = reactive({
  locationNumber: '',
  locationType: 'ROOM' as LocationType,
})
const errors = reactive({ locationNumber: '' })
const submitting = ref(false)
let locationRequestSeq = 0

const filtered = computed(() =>
  typeFilter.value === 'ALL'
    ? locations.value
    : locations.value.filter((item) => item.locationType === typeFilter.value),
)

const enabledCount = computed(() => locations.value.filter((item) => item.enabled).length)
const disabledCount = computed(() => locations.value.length - enabledCount.value)

async function loadBuildings() {
  try {
    buildings.value = await staffApi.listBuildings()
    if (!buildingId.value && buildings.value.length) {
      buildingId.value = buildings.value[0].buildingId
    }
    await loadLocations()
  } catch (error) {
    ElMessage.error(toErrorMessage(error, '楼栋加载失败'))
  }
}

async function loadLocations() {
  if (!buildingId.value) {
    locations.value = []
    return
  }
  const requestSeq = ++locationRequestSeq
  const requestedBuildingId = buildingId.value
  locations.value = []
  loading.value = true
  try {
    const items = await staffApi.listLocations(requestedBuildingId)
    if (requestSeq !== locationRequestSeq || buildingId.value !== requestedBuildingId) return
    locations.value = items
  } catch (error) {
    if (requestSeq === locationRequestSeq) ElMessage.error(toErrorMessage(error, '地点加载失败'))
  } finally {
    if (requestSeq === locationRequestSeq) loading.value = false
  }
}

function openCreate() {
  editing.value = null
  form.locationNumber = ''
  form.locationType = 'ROOM'
  errors.locationNumber = ''
  dialogVisible.value = true
}

function openEdit(row: LocationResponse) {
  editing.value = row
  form.locationNumber = row.locationNumber
  form.locationType = row.locationType
  errors.locationNumber = ''
  dialogVisible.value = true
}

async function submit() {
  errors.locationNumber = form.locationNumber.trim() ? '' : '请填写地点编号'
  if (errors.locationNumber) return
  submitting.value = true
  try {
    if (editing.value) {
      const payload: EditLocationRequest = {
        locationNumber: form.locationNumber.trim(),
        locationType: form.locationType,
      }
      const updated = await staffApi.editLocation(buildingId.value, editing.value.locationId, payload)
      ElMessage.success(`已保存：${updated.locationNumber}（${LOCATION_TYPE_LABELS[updated.locationType]}）`)
    } else {
      const payload: CreateLocationRequest = {
        locationNumber: form.locationNumber.trim(),
        locationType: form.locationType,
      }
      const created = await staffApi.createLocation(buildingId.value, payload)
      ElMessage.success(`已新增：${created.locationNumber}（${LOCATION_TYPE_LABELS[created.locationType]}）`)
    }
    dialogVisible.value = false
    await loadLocations()
  } catch (error) {
    errors.locationNumber = toErrorMessage(error, '保存失败')
  } finally {
    submitting.value = false
  }
}

async function toggleEnabled(row: LocationResponse) {
  const action = row.enabled ? '停用' : '启用'
  try {
    await ElMessageBox.confirm(
      row.enabled
        ? `停用后该地点不再出现在新报修的选项中，历史工单仍显示登记时的地点。确定停用「${row.locationNumber}」吗？`
        : `启用后「${row.locationNumber}」会重新出现在新报修的地点选项中。`,
      `${action}地点`,
      { type: 'warning', confirmButtonText: `确认${action}`, cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    // 契约只允许 enabled: false 作为停用信号，启用需走其他变更或后端支持
    if (row.enabled) {
      const updated = await staffApi.editLocation(buildingId.value, row.locationId, { enabled: false })
      ElMessage.success(`已停用：${updated.locationNumber}`)
    } else {
      ElMessage.warning('当前契约仅支持停用；重新启用需后端补充接口，请先通过新增地点登记。')
      return
    }
    await loadLocations()
  } catch (error) {
    ElMessage.error(toErrorMessage(error, `${action}失败`))
  }
}

function handleBuildingChange() {
  // 切换楼栋时关闭旧楼栋的编辑状态，避免把旧地点保存到新楼栋下
  dialogVisible.value = false
  editing.value = null
  void loadLocations()
}

onMounted(loadBuildings)
</script>

<template>
  <div class="wb-page">
    <header class="wb-page__header">
      <div>
        <h1 class="wb-page__title">地点维护</h1>
        <p class="wb-page__subtitle">维护所管楼栋的房间与公共区域，供新报修选择</p>
      </div>
      <div class="wb-toolbar">
        <el-button type="primary" @click="openCreate">新增地点</el-button>
      </div>
    </header>

    <section class="wb-card">
      <div class="wb-toolbar">
        <el-select v-model="buildingId" placeholder="选择楼栋" style="width: 180px" @change="handleBuildingChange">
          <el-option v-for="building in buildings" :key="building.buildingId" :label="building.name" :value="building.buildingId" />
        </el-select>
        <el-radio-group v-model="typeFilter" size="small">
          <el-radio-button value="ALL">全部</el-radio-button>
          <el-radio-button value="ROOM">房间</el-radio-button>
          <el-radio-button value="PUBLIC_AREA">公共区域</el-radio-button>
        </el-radio-group>
        <span class="wb-toolbar__spacer" />
        <span class="wb-hint">启用 {{ enabledCount }} · 停用 {{ disabledCount }}</span>
        <el-button @click="loadLocations">刷新</el-button>
      </div>
    </section>

    <section class="wb-card">
      <el-table v-loading="loading" :data="filtered" row-key="locationId">
        <template #empty>
          <EmptyState icon="inbox" title="暂无地点" description="该楼栋暂时没有可维护的地点" />
        </template>
        <el-table-column prop="locationNumber" label="编号" min-width="180" />
        <el-table-column label="类型" width="120">
          <template #default="{ row }">{{ LOCATION_TYPE_LABELS[row.locationType as LocationType] }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'" size="small">
              {{ row.enabled ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link :type="row.enabled ? 'danger' : 'primary'" @click="toggleEnabled(row)">
              {{ row.enabled ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑地点' : '新增地点'" width="480px">
      <el-form label-width="90px" @submit.prevent>
        <el-form-item label="楼栋">
          <span>{{ buildings.find((item) => item.buildingId === buildingId)?.name ?? '—' }}</span>
        </el-form-item>
        <el-form-item label="编号" :error="errors.locationNumber">
          <el-input v-model="form.locationNumber" maxlength="64" placeholder="例如：702 或 1 层公共卫生间" />
        </el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="form.locationType">
            <el-radio value="ROOM">房间</el-radio>
            <el-radio value="PUBLIC_AREA">公共区域</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <p class="wb-hint" style="margin: 0">
        同一楼栋同类型的编号必须唯一。停用地点不再出现在新报修选项中，历史工单仍显示登记时的地点。
      </p>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
