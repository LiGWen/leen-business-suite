<script setup lang="ts">
import type { RequestApi } from '../../shared/api'
import PagedLedger from '../../shared/PagedLedger.vue'
import { time } from '../../shared/records'

type Entry = {
  requestId: string
  actor: string
  operation: string
  status: number
  durationMs: number
  at: string
}
const props = defineProps<{ api: RequestApi; refreshOn: object }>()
function search(keyword: string, page: number) {
  return props.api<{ records: Entry[]; more: boolean }>('admin/operations/search', { keyword, page })
}
</script>
<template>
  <PagedLedger
    title="操作日志"
    prompt="账号、操作或请求编号"
    :refresh-on="refreshOn"
    :query="search"
    v-slot="{ rows }"
  >
    <thead>
      <tr>
        <th>时间</th>
        <th>账号</th>
        <th>操作</th>
        <th>状态码</th>
        <th>耗时</th>
        <th>请求编号</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="entry in rows" :key="entry.requestId">
        <td>{{ time(entry.at) }}</td>
        <td>{{ entry.actor }}</td>
        <td>{{ entry.operation }}</td>
        <td :class="{ failed: entry.status >= 400 }">{{ entry.status }}</td>
        <td>{{ entry.durationMs }} ms</td>
        <td>
          <code>{{ entry.requestId }}</code>
        </td>
      </tr>
    </tbody>
  </PagedLedger>
</template>
<style scoped>
.failed {
  color: #a32a22;
  font-weight: 700;
}
code {
  user-select: all;
}
</style>
