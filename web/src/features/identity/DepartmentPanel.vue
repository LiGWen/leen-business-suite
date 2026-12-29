<script setup lang="ts">
import { computed, ref } from 'vue'
import type { RequestApi } from '../../shared/api'
import { time } from '../../shared/records'

export type Department = {
  id: number
  name: string
  version: number
  createdBy: string | null
  createdAt: string | null
  updatedBy: string | null
  updatedAt: string | null
}
const props = defineProps<{
  api: RequestApi
  active: Department[]
  archived: Department[]
  busy: boolean
  run: (task: () => Promise<void>) => Promise<void>
  saved: (message: string) => Promise<void>
}>()
const history = ref(false)
const rows = computed(() => (history.value ? props.archived : props.active))
const name = ref('')
const editing = ref<Department>()

function edit(item?: Department) {
  // 保留打开编辑时的版本；后台刷新列表不能把旧草稿悄悄升级到新版本。
  editing.value = item
  name.value = item?.name ?? ''
}
function save() {
  const current = editing.value
  props.run(async () => {
    if (current) {
      await props.api(
        `admin/departments/${current.id}`,
        { name: name.value, version: current.version },
        'PUT',
      )
    } else {
      await props.api('admin/departments', { name: name.value })
    }
    edit()
    await props.saved(current ? '部门已更名' : '部门已创建')
  })
}
function changeState(item: Department) {
  const restore = history.value
  props.run(async () => {
    await props.api(`admin/departments/${item.id}/${restore ? 'restore' : 'archive'}`, {
      version: item.version,
    })
    history.value = !restore
    await props.saved(restore ? '部门已恢复' : '部门已归档')
  })
}
</script>
<template>
  <section class="panel" aria-label="部门管理">
    <div class="toolbar">
      <h2>
        部门
        <small>在用 {{ active.length }} · 已归档 {{ archived.length }}</small>
      </h2>
      <div class="spacer"></div>
      <button :disabled="busy || !!editing" @click="history = !history">
        {{ history ? '返回在用部门' : '查看已归档' }}
      </button>
    </div>
    <form v-if="!history" @submit.prevent="save" class="controls">
      <input
        required
        name="department"
        v-model.trim="name"
        :disabled="busy"
        placeholder="部门名称"
        aria-label="部门名称"
        maxlength="80"
      />
      <button data-add-department type="submit" :disabled="busy || !name || name === editing?.name">
        {{ editing ? '保存更名' : '新增部门' }}
      </button>
      <button v-if="editing" type="button" :disabled="busy" @click="edit()">取消</button>
    </form>
    <p v-if="editing">
      正在修改「{{ editing.name }}」第 {{ editing.version }} 版。保存后该部门账号需重新登录。
    </p>
    <p v-else-if="history">已归档部门保留名称和编号，恢复后才能分配账号。</p>
    <p v-else>仅可归档空部门，请先转移全部账号（含停用账号）。</p>
    <div v-if="rows.length" class="scroll">
      <table>
        <thead>
          <tr>
            <th>编号</th>
            <th>部门</th>
            <th>版本</th>
            <th>创建人 / 时间</th>
            <th>最近修改人 / 时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in rows" :key="item.id">
            <td>#{{ item.id }}</td>
            <td>{{ item.name }}</td>
            <td>{{ item.version }}</td>
            <td>
              {{ item.createdBy ?? '未记录' }}
              <small v-if="item.createdAt">{{ time(item.createdAt) }}</small>
            </td>
            <td>
              {{ item.updatedBy ?? '未记录' }}
              <small v-if="item.updatedAt">{{ time(item.updatedAt) }}</small>
            </td>
            <td>
              <button v-if="!history" class="link" :disabled="busy || !!editing" @click="edit(item)">
                更名
              </button>
              <button class="link" :disabled="busy || !!editing" @click="changeState(item)">
                {{ history ? '恢复' : '归档' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-else>暂无{{ history ? '已归档' : '在用' }}部门。</p>
  </section>
</template>
<style scoped>
.controls,
p {
  padding: 0 22px 14px;
  justify-content: flex-start;
}
p {
  font-size: 13px;
  color: #52697f;
}
</style>
