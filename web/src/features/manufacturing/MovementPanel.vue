<script setup lang="ts">
import type { RequestApi } from '../../shared/api'
import PagedLedger from '../../shared/PagedLedger.vue'
import { number, time } from '../../shared/records'

const types = { RAW_IN: '原料收货', RAW_OUT: '工单领料', FINISHED_IN: '成品入库', FINISHED_OUT: '成品发货' }
type Movement = {
  sourceId: number
  type: keyof typeof types
  item: string
  delta: number
  actor: string | null
  at: string | null
}
const props = defineProps<{ api: RequestApi; refreshOn: object }>()
const emit = defineEmits<{ trace: [id: number] }>()
function movements(keyword: string, page: number) {
  return props.api<{ records: Movement[]; more: boolean }>(
    `wms/movements?${new URLSearchParams({ keyword, page: String(page) })}`,
  )
}
</script>
<template>
  <PagedLedger
    title="库存流水"
    prompt="搜索物料编码或产品"
    :refresh-on="refreshOn"
    :query="movements"
    v-slot="{ rows }"
  >
    <thead>
      <tr>
        <th>来源单据</th>
        <th>物料 / 产品</th>
        <th>收发类型</th>
        <th>变动数量</th>
        <th>经办账号</th>
        <th>业务时间</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="row in rows" :key="row.sourceId">
        <td>
          <button class="link" @click="emit('trace', row.sourceId)">#{{ row.sourceId }}</button>
        </td>
        <td>
          <b>{{ row.item }}</b>
        </td>
        <td>{{ types[row.type] }}</td>
        <td>
          <span class="badge" :class="{ warn: row.delta < 0 }">
            {{ row.delta > 0 ? '+' : '' }}{{ number(row.delta) }}
          </span>
        </td>
        <td>{{ row.actor ?? '未记录' }}</td>
        <td>{{ row.at ? time(row.at) : '未记录' }}</td>
      </tr>
    </tbody>
  </PagedLedger>
</template>
