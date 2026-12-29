<script setup lang="ts">
import type { RequestApi } from '../../shared/api'
import PagedLedger from '../../shared/PagedLedger.vue'
import { number } from '../../shared/records'

type Customer = {
  id: number
  customer: string
  owner: string
  opportunities: number
  active: number
  followUps: number
  orders: number
  contractAmount: number
}
const props = defineProps<{ api: RequestApi; refreshOn: object }>()
function customers(keyword: string, page: number) {
  return props.api<{ records: Customer[]; more: boolean }>(
    `crm/customers?${new URLSearchParams({ keyword, page: String(page) })}`,
  )
}
</script>
<template>
  <PagedLedger
    title="客户档案"
    prompt="搜索客户名称"
    :refresh-on="refreshOn"
    :query="customers"
    v-slot="{ rows }"
  >
    <thead>
      <tr>
        <th>归属账号</th>
        <th>客户名称</th>
        <th>商机数</th>
        <th>跟进中</th>
        <th>跟进次数</th>
        <th>订单数</th>
        <th>合同总额（元）</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="row in rows" :key="row.id">
        <td>{{ row.owner }}</td>
        <td>
          <b>{{ row.customer }}</b>
        </td>
        <td>{{ row.opportunities }}</td>
        <td>{{ row.active }}</td>
        <td>{{ row.followUps }}</td>
        <td>{{ row.orders }}</td>
        <td>{{ number(row.contractAmount) }}</td>
      </tr>
    </tbody>
  </PagedLedger>
</template>
