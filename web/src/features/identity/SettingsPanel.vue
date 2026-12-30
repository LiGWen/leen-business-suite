<script setup lang="ts">
import { computed, ref } from 'vue'
import type { RequestApi } from '../../shared/api'
import { useAdmin } from './useAdmin'
type Item = {
  optionKey: string
  groupKey: string
  label: string
  enabled: boolean
  version: number
  positionNo: number
}
const props = defineProps<{ api: RequestApi; refresh: () => Promise<void> }>()
const items = ref<Item[]>([]),
  group = ref('param'),
  draft = ref<Item>(),
  code = ref('')
const visible = computed(() => items.value.filter((i) => i.groupKey === group.value))
const params: Record<string, string> = {
  title: '工作台标题',
  notice: '工作台通知',
  expenseLimit: '单笔费用上限（元，0 不限）',
}
const { busy, error, notice, run, reload } = useAdmin(async () => {
  items.value = await props.api('admin/settings')
  draft.value = undefined
})
function edit(row?: Item) {
  code.value = row?.optionKey.split(':')[1] ?? ''
  draft.value = row
    ? { ...row }
    : { optionKey: '', groupKey: group.value, label: '', enabled: true, version: 0, positionNo: 10 }
}
function save() {
  if (!draft.value) return
  const { groupKey, label, enabled, version, positionNo } = draft.value
  run(async () => {
    await props.api(
      'admin/settings',
      { groupKey, code: code.value, label, enabled, version, positionNo },
      'PUT',
    )
    await props.refresh()
  }, '配置已保存')
}
function refreshCache() {
  run(async () => {
    await props.api('admin/settings/refresh', {})
    await props.refresh()
  }, '已刷新参数与字典缓存')
}
</script>
<template>
  <h2>字典与系统参数</h2>
  <p class="tip">
    仅管理公开值，不要填写密码或密钥。「报销事由」会在办公协同的申请表中提供建议，历史单据不变。费用上限由服务端校验。
  </p>
  <div class="line">
    <label>
      配置分组
      <select name="optionGroup" v-model="group" @change="draft = undefined">
        <option value="param">系统参数</option>
        <option value="type">字典类型</option>
        <option
          v-for="type in items.filter((i) => i.groupKey === 'type')"
          :key="type.optionKey"
          :value="type.optionKey.slice(5)"
        >
          {{ type.label }} · {{ type.optionKey.slice(5) }}
        </option>
      </select>
    </label>
    <button v-if="group !== 'param'" data-new-option @click="edit()">
      新增{{ group === 'type' ? '类型' : '字典项' }}
    </button>
    <button :disabled="busy" @click="reload">重新加载</button>
    <button data-refresh-options :disabled="busy" @click="refreshCache">刷新缓存</button>
  </div>
  <p v-if="error" role="alert" class="error">{{ error }}</p>
  <p v-if="notice" role="status" class="note">{{ notice }}</p>
  <form v-if="draft" class="line block" @submit.prevent="save">
    <label>
      编码
      <input
        name="optionCode"
        v-model.trim="code"
        :disabled="draft.version > 0"
        pattern="[a-z][a-z0-9_]{1,31}"
        required
      />
    </label>
    <label class="wide">
      {{ group === 'param' ? params[code] : '名称' }}
      <input
        name="optionLabel"
        v-model.trim="draft.label"
        :required="draft.optionKey !== 'param:notice'"
        maxlength="120"
      />
    </label>
    <template v-if="group !== 'param'">
      <label>
        顺序
        <input type="number" min="0" max="9999" v-model.number="draft.positionNo" required />
      </label>
      <label class="check">
        <input type="checkbox" v-model="draft.enabled" />
        启用
      </label>
    </template>
    <button type="button" @click="draft = undefined">取消</button>
    <button class="primary" data-save-option :disabled="busy">保存配置</button>
  </form>
  <div v-for="row in visible" :key="row.optionKey" class="line block">
    <strong>{{ group === 'param' ? params[row.optionKey.slice(6)] : row.optionKey }}</strong>
    <span class="wide">{{ row.label || '（空）' }}</span>
    <span v-if="group !== 'param'">排序 {{ row.positionNo }} · {{ row.enabled ? '启用' : '停用' }}</span>
    <button :data-option="row.optionKey" :disabled="busy" @click="edit(row)">编辑</button>
  </div>
</template>
