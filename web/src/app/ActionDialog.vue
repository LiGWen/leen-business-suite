<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { X } from 'lucide-vue-next'
import type { FormValues } from '../shared/feature'
import { actions } from './catalog'
import { kinds, operatorName, type Row, type Snapshot } from '../shared/domain'
import { number, quantity, time, type RecordIndex } from '../shared/records'

const props = defineProps<{
  data: Snapshot
  index: RecordIndex
  busy: boolean
  error: string
  expenses: string[]
}>()
const emit = defineEmits<{ submit: [name: string, id: number | undefined, form: FormValues]; dismiss: [] }>()
const dialog = ref<HTMLDialogElement>()
const active = ref('')
const current = ref<Row>()
const form = ref<FormValues>({})
const config = computed(() => actions[active.value])
const children = computed(() =>
  props.data.records.filter(
    (row) => row.kind === 'product' && row.status === '已发布' && row.title !== current.value?.title,
  ),
)
const lines = computed(() =>
  props.data.records.filter(
    (row) => row.parentId === current.value?.id && ['allocation', 'component', 'assembly'].includes(row.kind),
  ),
)

// 父单可能因权限不可见。只沿已下发的单据向上追溯，不额外请求不可见数据。
const lineage = computed(() => {
  const path: Row[] = []
  let row = current.value
  while (row && path.length < 12) {
    path.unshift(row)
    row = props.index.find(row.parentId)
  }
  return path
})

// 不同操作的上限含义不同：质检按整批，报工和发货按剩余件数，收付按未结金额。
const upperLimit = computed(() => {
  const row = current.value
  if (!row) return undefined
  return config.value?.max?.(row, props.index)
})
function open(name: string, row?: Row) {
  active.value = name
  current.value = row
  form.value = {}
  if (name === 'buyMaterial' && row) {
    const shortage = props.data.materials.find((item) => item.code === row.title)?.shortage
    if (shortage) form.value.qty = shortage
  }
  // 等表单挂载后再打开，让浏览器将焦点移入本次操作的弹窗。
  void nextTick(() => dialog.value?.showModal())
}
function close() {
  dialog.value?.close()
  current.value = undefined
  form.value = {}
  emit('dismiss')
}
defineExpose({ open, close, isOpen: () => dialog.value?.open })
</script>
<template>
  <dialog ref="dialog" aria-labelledby="dialog-title" @cancel.prevent="!busy && close()">
    <div class="row">
      <h2 id="dialog-title">{{ config?.name || '单据追溯' }}</h2>
      <button class="icon" aria-label="关闭" :disabled="busy" @click="close"><X /></button>
    </div>
    <template v-if="active === 'trace'">
      <div v-for="row in lineage" :key="row.id" class="trace">
        <strong>{{ kinds[row.kind] }} #{{ row.id }} · {{ row.title }}</strong>
        <p>{{ row.detail }} · {{ row.status }} · {{ quantity(row) }}</p>
        <small>{{ time(row.createdAt) }} · {{ operatorName(row.owner) }}</small>
      </div>
    </template>
    <form v-else-if="config" @submit.prevent="emit('submit', active, current?.id, form)">
      <p v-if="current">
        #{{ current.id }} {{ current.title }} · {{ current.status }}
        <br />
        {{ current.detail }}
        <span v-if="current.qty">· {{ quantity(current) }}</span>
        <span v-if="current.amount">· ¥ {{ number(current.amount) }}</span>
        <span v-if="['collect', 'pay'].includes(active)">· 未结 ¥ {{ number(index.due(current)) }}</span>
      </p>
      <p v-if="config.help">{{ config.help }}</p>
      <template v-if="active === 'issue' || active === 'publish'">
        <p v-for="line in lines" :key="line.id">{{ line.title }} · {{ quantity(line) }}</p>
      </template>
      <p v-if="current && ['report', 'ship'].includes(active)">
        剩余可操作 {{ index.remaining(current) }} 件
      </p>
      <label v-for="(text, field) in config.fields" :key="field">
        {{ text }}
        <select v-if="active === 'assembly' && field === 'title'" name="title" required v-model="form.title">
          <option disabled value="">请选择已发布的子件</option>
          <option v-for="child in children" :key="child.id" :value="String(child.id)">
            #{{ child.id }} · {{ child.title }} · V{{ child.qty }}
          </option>
        </select>
        <input
          v-else-if="field === 'title' && active === 'apply'"
          name="title"
          required
          maxlength="120"
          list="expense-options"
          v-model.trim="form.title"
        />
        <input
          v-else-if="field === 'qty' || field === 'amount'"
          type="number"
          :step="field === 'qty' ? 1 : 0.01"
          :min="field === 'amount' ? 0.01 : ['inspect', 'sample'].includes(active) ? 0 : 1"
          :max="upperLimit"
          required
          :name="field"
          v-model.number="form[field]"
        />
        <input
          v-else
          :name="field"
          :maxlength="field === 'title' || active === 'lead' ? 120 : 290"
          :required="!(active === 'inspect' && field === 'detail' && form.qty === current?.qty)"
          v-model.trim="form[field]"
        />
      </label>
      <datalist id="expense-options">
        <option v-for="label in expenses" :key="label" :value="label" />
      </datalist>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <div class="end">
        <button type="button" :disabled="busy" @click="close">取消</button>
        <button type="submit" data-submit class="primary" :disabled="busy">
          {{ busy ? '处理中…' : '确认' + config.name }}
        </button>
      </div>
    </form>
  </dialog>
</template>
