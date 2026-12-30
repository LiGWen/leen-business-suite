<script setup lang="ts">
import { ref, shallowRef } from 'vue'
import type { PageResult, RequestApi } from '../../shared/api'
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
  memo: string
  memoVersion: number
  buttons: string[]
}
const props = defineProps<{ api: RequestApi; refreshOn: object }>()
const editing = shallowRef<Customer>(),
  text = ref(''),
  error = ref(''),
  busy = ref(false)
function customers(keyword: string, page: number) {
  return props.api<PageResult<Customer>>('crm/customers/search', { keyword, page })
}
function edit(row: Customer) {
  editing.value = row
  text.value = row.memo
  error.value = ''
}
async function change(row: Customer, remove: boolean, reload: () => Promise<void>) {
  if (busy.value || (remove && !confirm(`删除「${row.customer}」的备注？客户和订单会保留。`))) return
  busy.value = true
  error.value = ''
  const operation = remove ? 'memoDelete' : row.memo ? 'memoEdit' : 'memoAdd'
  try {
    await props.api(
      `crm/customers/${row.id}/memo`,
      { operation, text: remove ? '' : text.value, version: row.memoVersion },
      'PUT',
    )
    editing.value = undefined
    await reload()
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}
// CSV 文本列统一转义；可能被表格软件当作公式的值强制按文本打开。
function cell(value: string | number) {
  const raw = String(value)
  return '"' + (/^\s*[=+@\-]/.test(raw) ? "'" : '') + raw.replaceAll('"', '""') + '"'
}
async function download(keyword: string, page: number) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    const rows = await props.api<Customer[]>('crm/customers/export', { keyword, page })
    const lines = [
      ['归属账号', '客户名称', '商机数', '跟进中', '跟进次数', '订单数', '合同总额（元）', '备注'],
      ...rows.map((r) => [
        r.owner,
        r.customer,
        r.opportunities,
        r.active,
        r.followUps,
        r.orders,
        r.contractAmount,
        r.memo,
      ]),
    ]
    const file = new Blob(['\ufeff' + lines.map((line) => line.map(cell).join(',')).join('\r\n')], {
      type: 'text/csv;charset=utf-8',
    })
    const a = document.createElement('a')
    a.href = URL.createObjectURL(file)
    a.download = `客户档案-${page}.csv`
    a.click()
    setTimeout(() => URL.revokeObjectURL(a.href), 1000)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <p v-if="error" role="alert" class="error">{{ error }}</p>
  <PagedLedger title="客户档案" prompt="搜索客户名称" :refresh-on="refreshOn" :query="customers">
    <template #tools="{ rows, keyword, page, busy: loading }">
      <button
        type="button"
        v-if="rows.some((r) => r.buttons.includes('exportCustomers'))"
        :disabled="busy || loading"
        data-export-customers
        @click="download(keyword, page)"
      >
        导出本页授权行
      </button>
    </template>
    <template #default="{ rows, reload }">
      <thead>
        <tr>
          <th>归属账号</th>
          <th>客户名称</th>
          <th>商机数</th>
          <th>跟进中</th>
          <th>跟进次数</th>
          <th>订单数</th>
          <th>合同总额（元）</th>
          <th>备注</th>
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
          <td>
            <form v-if="editing === row" @submit.prevent="change(row, false, reload)">
              <input name="memo" aria-label="客户备注" v-model.trim="text" required maxlength="160" />
              <button class="link" :disabled="busy">保存备注</button>
              <button type="button" class="link" @click="editing = undefined">取消</button>
            </form>
            <template v-else>
              {{ row.memo }}
              <button
                class="link"
                v-if="row.buttons.includes(row.memo ? 'memoEdit' : 'memoAdd')"
                :disabled="busy"
                @click="edit(row)"
              >
                {{ row.memo ? '修改备注' : '新增备注' }}
              </button>
              <button
                class="link"
                v-if="row.memo && row.buttons.includes('memoDelete')"
                :disabled="busy"
                @click="change(row, true, reload)"
              >
                删除备注
              </button>
            </template>
          </td>
        </tr>
      </tbody>
    </template>
  </PagedLedger>
</template>
