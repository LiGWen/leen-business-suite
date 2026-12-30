<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Search, FileStack } from 'lucide-vue-next'
import { actions, rowActions } from './catalog'
import { kinds, operatorName, type Row, type User } from '../shared/domain'
import type { Module } from '../shared/feature'
import { number, quantity, time, type RecordIndex } from '../shared/records'

const props = defineProps<{
  user: User
  area: Module
  rows: Row[]
  grants?: Record<number, string[]> | null
  index: RecordIndex
}>()
const emit = defineEmits<{ open: [name: string, row: Row] }>()
const pageSize = 12
const page = ref(1)
const status = ref('')
const search = ref('')
const statuses = computed(() => new Set(props.rows.map((row) => row.status)))
const filtered = computed(() => {
  const query = search.value.trim().toLowerCase()
  return props.rows.filter((row) => {
    if (status.value && status.value !== row.status) return false
    return `${row.id} ${row.title} ${row.detail} ${kinds[row.kind]}`.toLowerCase().includes(query)
  })
})
// 先分页再计算当前页按钮，避免每行在模板内重复判断两次。
const view = computed(() =>
  filtered.value.slice((page.value - 1) * pageSize, page.value * pageSize).map((row) => ({
    row,
    options: rowActions(props.user, props.area.key, row, props.index).filter(
      (name) => !props.user.customAccess || props.grants?.[row.id]?.includes(name),
    ),
  })),
)
const pages = computed(() => Math.ceil(filtered.value.length / pageSize))
watch([search, status, () => props.rows], () => {
  page.value = 1
})
function filter(query = '') {
  search.value = query
  status.value = ''
  page.value = 1
}
function showBalance(row: Row) {
  if (props.area.key !== 'erp') return false
  if (row.kind === 'purchase') return row.status === '已到货'
  return row.kind === 'order' && row.status === '已结单' && props.user.actions.includes('collect')
}
defineExpose({ filter })
</script>
<template>
  <section class="panel">
    <div class="toolbar">
      <h2>
        {{ area.key === 'bi' ? '单据追溯' : area.key === 'bip' ? '审批中心' : '业务记录' }}
        <small>{{ filtered.length }}</small>
      </h2>
      <div class="spacer"></div>
      <div class="search">
        <Search />
        <input aria-label="搜索记录" v-model="search" placeholder="搜索编号、名称或说明" />
      </div>
      <select aria-label="状态筛选" v-model="status">
        <option value="">全部状态</option>
        <option v-for="name in statuses" :key="name">{{ name }}</option>
      </select>
    </div>
    <div class="scroll" v-if="view.length">
      <table>
        <thead>
          <tr>
            <th>单据 / 来源</th>
            <th>名称与说明</th>
            <th>数量 / 金额</th>
            <th>状态</th>
            <th>经办人</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="{ row, options } in view" :key="row.id">
            <td>
              <button class="link" @click="emit('open', 'trace', row)">
                {{ kinds[row.kind] }} #{{ row.id }}
              </button>
              <small v-if="row.parentId">来自 #{{ row.parentId }}</small>
            </td>
            <td>
              <b>{{ row.title }}</b>
              <span class="detail">{{ row.detail }}</span>
            </td>
            <td>
              {{ quantity(row) }}
              <small v-if="row.amount">¥ {{ number(row.amount) }}</small>
              <template v-if="area.key === 'oms'">
                <small>
                  已发 {{ index.progress.get(row.id)?.shipped ?? 0 }} · 签收
                  {{ index.progress.get(row.id)?.signed ?? 0 }}
                </small>
                <progress
                  :max="row.qty"
                  :value="index.progress.get(row.id)?.signed ?? 0"
                  aria-label="签收进度"
                ></progress>
              </template>
              <small v-if="showBalance(row)">未结 ¥ {{ number(index.due(row)) }}</small>
              <small v-if="row.status === '生产中' || row.status === '已入库'">
                剩余 {{ index.remaining(row) }}
              </small>
            </td>
            <td>
              <span
                class="badge"
                :class="{
                  warn: /^待|隔离中|跟进中/.test(row.status),
                  dim: /离职|流失|报废|驳回/.test(row.status),
                }"
              >
                {{ row.status }}
              </span>
            </td>
            <td>
              {{ operatorName(row.owner) }}
              <small>{{ time(row.createdAt).split(' ')[0] }}</small>
            </td>
            <td>
              <button
                v-for="name in options"
                :key="name"
                :data-action="name"
                :data-id="row.id"
                class="link"
                @click="emit('open', name, row)"
              >
                {{ actions[name].name }}
              </button>
              <button v-if="!options.length" class="link muted" @click="emit('open', 'trace', row)">
                详情
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <div class="blank" v-else>
      <FileStack />
      <h3>暂无匹配记录</h3>
      <p>
        {{ search || status ? '请调整筛选条件。' : area.empty || '使用有权限的岗位账号新增第一条记录。' }}
      </p>
    </div>
    <footer v-if="pages > 1">
      <button :disabled="page <= 1" @click="page--">上一页</button>
      {{ page }} / {{ pages }}
      <button :disabled="page >= pages" @click="page++">下一页</button>
    </footer>
  </section>
</template>
