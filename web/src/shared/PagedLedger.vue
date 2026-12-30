<script setup lang="ts" generic="T">
import type { PageResult } from './api'
import { ref, shallowRef, watch } from 'vue'

/** 业务模块负责字段和查询地址，公共组件只管理翻页、搜索及异步请求状态。 */
const props = defineProps<{
  title: string
  prompt: string
  refreshOn: object
  query: (keyword: string, page: number) => Promise<PageResult<T>>
}>()
const draft = ref('')
const keyword = ref('')
const page = ref(1)
const rows = shallowRef<T[]>([])
const more = ref(false)
const busy = ref(false)
const error = ref('')
let version = 0

async function load(target: number) {
  // 保存单据会触发新一轮查询，旧请求即使最后返回也不能覆盖最新数据。
  const current = ++version
  busy.value = true
  error.value = ''
  try {
    const result = await props.query(keyword.value, target)
    if (version !== current) return
    rows.value = result.records
    page.value = result.page
    more.value = result.more
  } catch (e) {
    if (version === current) error.value = (e as Error).message
  } finally {
    if (version === current) busy.value = false
  }
}
function search() {
  keyword.value = draft.value.trim()
  load(1)
}
function reset() {
  draft.value = ''
  search()
}
watch(
  () => props.refreshOn,
  () => load(1),
  { immediate: true },
)
</script>
<template>
  <section class="panel ledger" :aria-label="title" :aria-busy="busy">
    <form class="toolbar" @submit.prevent="search">
      <h2>{{ title }}</h2>
      <div class="spacer"></div>
      <input type="search" :aria-label="prompt" :placeholder="prompt" v-model="draft" maxlength="120" />
      <slot name="tools" :rows="rows" :keyword="keyword" :page="page" :busy="busy" />
      <button :disabled="busy">查询</button>
      <button type="button" :disabled="busy" @click="reset">重置</button>
    </form>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <div class="scroll" v-else-if="rows.length">
      <table :aria-label="title">
        <slot :rows="rows" :reload="() => load(page)" />
      </table>
    </div>
    <p v-else class="info" role="status">{{ busy ? '正在查询…' : '暂无匹配记录' }}</p>
    <footer v-if="!error && (page > 1 || more)">
      <button :disabled="busy || page === 1" @click="load(page - 1)">上一页</button>
      第 {{ page }} 页
      <button :disabled="busy || !more" @click="load(page + 1)">下一页</button>
    </footer>
  </section>
</template>
<style scoped>
.scroll {
  max-height: 285px;
}
.scroll :deep(th) {
  position: sticky;
  top: 0;
}
.info {
  margin: 0;
  padding: 0 22px 18px;
}
</style>
