<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Layers3, LogOut, RefreshCw, Plus, ChevronRight, Sparkles } from 'lucide-vue-next'
import ActionDialog from './ActionDialog.vue'
import DirectoryPanel from './DirectoryPanel.vue'
import FinancePanel from './FinancePanel.vue'
import LoginForm from './LoginForm.vue'
import MaterialPanel from './MaterialPanel.vue'
import RecordTable from './RecordTable.vue'
import { createApi } from './api'
import { actions, type FormValues } from './actions'
import { roles, kinds, operatorName, type User, type Row, type Snapshot } from './domain'
import { home, groups, metrics, modules } from './modules'
import { indexRecords, time, number } from './records'

const user = ref<User>()
const ready = ref(false)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const answer = ref('')
const key = ref('crm')
const dialog = ref<InstanceType<typeof ActionDialog>>()
const directory = ref<InstanceType<typeof DirectoryPanel>>()
const table = ref<InstanceType<typeof RecordTable>>()
const initial = (): Snapshot => ({ finance: null, records: [], metrics: {}, audit: [], materials: [] })
const data = ref<Snapshot>(initial())
const index = computed(() => indexRecords(data.value.records))
const visibleModules = computed(() => modules.filter((m) => user.value?.modules.includes(m.key)))
const area = computed(() => visibleModules.value.find((m) => m.key === key.value) ?? visibleModules.value[0])
const allowed = (name: string) => user.value?.actions.includes(name) ?? false
const pipeline = ['ordered', 'produced', 'passed', 'shipped', 'signed']

// 供应、库存和排程共用同一份快照；各模块只挑选当前环节需要处理的单据。
const rows = computed(() =>
  data.value.records.filter((row) => {
    if (key.value === 'wms' && row.kind === 'work') return row.status === '待领料'
    if (key.value === 'mrp' && row.kind === 'component') return row.status === '已启用'
    return area.value.show.includes(row.kind)
  }),
)
function switchTo(module: string) {
  key.value = module
  notice.value = error.value = answer.value = ''
}
function clear() {
  user.value = undefined
  data.value = initial()
  switchTo('crm')
}
const api = createApi(clear)
async function run(task: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  error.value = notice.value = ''
  try {
    await task()
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}
async function load() {
  if (directory.value) return directory.value.reload()
  data.value = await api<Snapshot>('state')
}
async function enter(account: User) {
  user.value = account
  switchTo(home[account.role] ?? 'crm')
  await load()
}
function login(username: string, password: string) {
  run(async () => enter(await api<User>('login', { username, password })))
}
function logout() {
  run(async () => {
    await api('logout', {})
    clear()
  })
}
onMounted(async () => {
  await run(async () => enter(await api<User>('me')))
  if (!user.value && error.value === '请重新登录') error.value = ''
  ready.value = true
})
function open(name: string, row?: Row) {
  if (busy.value) return
  error.value = notice.value = ''
  dialog.value?.open(name, row)
}
function save(name: string, id: number | undefined, form: FormValues) {
  run(async () => {
    // 问答不会写单据，不刷新用户正在查看的列表。
    if (name === 'ask' || name === 'support') {
      const result = await api<{ answer: string; mode: string }>(name, form)
      const local = name === 'support' ? '本地检索' : '本地统计'
      answer.value = (result.mode === 'local' ? local : 'Spring AI') + ' · ' + result.answer
      dialog.value?.close()
      return
    }
    const row = await api<Row>('actions', { action: name, id, ...form })
    dialog.value?.close()
    table.value?.filter()
    answer.value = ''
    notice.value = `${actions[name].name}成功 · ${kinds[row.kind]} #${row.id} ${row.status}`
    // 一次操作可能同时改变上游状态、下游单据及累计指标，统一重新取数。
    await load()
  })
}
</script>
<template>
  <div v-if="!ready" class="loading">正在连接工作台…</div>
  <LoginForm v-else-if="!user" :busy="busy" :error="error" @login="login" />
  <div v-else class="shell">
    <aside>
      <div class="brand">
        <Layers3 />
        Leen 智造
      </div>
      <nav aria-label="业务模块">
        <template v-for="m in visibleModules" :key="m.key">
          <small v-if="groups[m.key]">{{ groups[m.key] }}</small>
          <button
            :data-module="m.key"
            :aria-current="m.key === key ? 'page' : undefined"
            @click="switchTo(m.key)"
          >
            <component :is="m.icon" />
            {{ m.label }}
            <b>{{ m.key.toUpperCase() }}</b>
          </button>
        </template>
      </nav>
      <div class="foot">LEEN SUITE　/　0.5</div>
    </aside>
    <main>
      <header>
        工作台
        <ChevronRight />
        {{ area.label }}
        <div class="spacer"></div>
        <button class="icon" title="刷新数据" aria-label="刷新数据" :disabled="busy" @click="run(load)">
          <RefreshCw />
        </button>
        <strong>
          {{ user.department ? user.department + ' · ' : '' }}{{ roles[user.role] }} · {{ user.username }}
        </strong>
        <button class="icon" aria-label="退出登录" title="退出登录" :disabled="busy" @click="logout">
          <LogOut />
        </button>
      </header>
      <div class="body">
        <div class="heading">
          <div>
            <small>{{ key.toUpperCase() }}　/　{{ area.label }}</small>
            <h1>{{ area.label }}</h1>
            <p>{{ area.hint }}</p>
          </div>
          <div class="controls">
            <template v-if="key === 'ai'">
              <button v-if="allowed('article')" data-action="article" @click="open('article')">
                撰写知识
              </button>
              <button v-if="allowed('ticket')" data-action="ticket" @click="open('ticket')">转人工</button>
            </template>
            <button
              v-if="area.create && allowed(area.create)"
              :data-action="area.create"
              class="primary"
              @click="open(area.create)"
            >
              <Sparkles v-if="['bi', 'ai'].includes(key)" />
              <Plus v-else />
              {{ actions[area.create].name }}
            </button>
          </div>
        </div>
        <p v-if="error && !dialog?.isOpen()" role="alert" class="error">{{ error }}</p>
        <p v-if="notice" role="status" class="note">{{ notice }}</p>
        <p v-if="answer" class="note" role="status">{{ answer }}</p>
        <DirectoryPanel v-if="key === 'iam' && user.modules.includes('iam')" ref="directory" :api="api" />
        <template v-else>
          <FinancePanel
            v-if="key === 'fin' && data.finance"
            :books="data.finance"
            @trace="open('trace', index.find($event))"
          />
          <section v-else-if="key !== 'fin'" class="stats">
            <article v-for="k in area.cards" :key="k">
              <span>{{ metrics[k] }}</span>
              <strong>{{ number(data.metrics[k] ?? 0) }}</strong>
            </article>
            <article v-if="area.cards.length < 3">
              <span>本模块记录</span>
              <strong>{{ rows.length }}</strong>
            </article>
            <article v-if="key === 'hrm'">
              <span>在职员工</span>
              <strong>{{ rows.filter((row) => row.status === '在职').length }}</strong>
            </article>
          </section>
          <MaterialPanel
            v-if="key === 'mrp' || (['aps', 'wms', 'erp'].includes(key) && data.materials.length)"
            :key="key"
            :materials="data.materials"
            :planning="key === 'mrp'"
            @plan="switchTo('mrp')"
            @filter="table?.filter($event)"
          />
          <section v-if="key === 'bi'" class="panel chart">
            <h2>
              订单履约
              <small>累计件数</small>
            </h2>
            <div v-for="k in pipeline" :key="k">
              <span>{{ metrics[k] }}</span>
              <div class="track">
                <div
                  :style="{
                    width: `${(100 * data.metrics[k]) / Math.max(1, data.metrics.ordered, data.metrics.produced)}%`,
                  }"
                ></div>
              </div>
              <b>{{ data.metrics[k] }}</b>
            </div>
            <p>
              未发货 {{ data.metrics.ordered - data.metrics.shipped }} 件 · 待检
              {{ data.metrics.produced - data.metrics.passed - data.metrics.rejected }} 件 · 不合格
              {{ data.metrics.rejected }} 件
            </p>
          </section>
          <RecordTable
            ref="table"
            :key="key"
            :user="user"
            :area="area"
            :rows="rows"
            :index="index"
            @open="open"
          />
          <template v-if="key === 'bip'">
            <section class="panel info">
              <h2>岗位与组织分工</h2>
              <p>
                销售负责商机；生产负责工单与设备；质检和仓储分别放行和发货。行政采购维护人事、采购。双审由经理初审、管理员复核，任何人都不能自审。访客只读。
              </p>
            </section>
            <section class="panel info">
              <h2>操作日志 · 最近 100 条可见记录</h2>
              <p v-for="(ev, i) in data.audit" :key="i">
                {{ time(ev.at) }}　{{ operatorName(ev.actor) }}　{{ actions[ev.action]?.name }}　#{{
                  ev.recordId
                }}
              </p>
            </section>
          </template>
        </template>
      </div>
    </main>
    <ActionDialog
      ref="dialog"
      :data="data"
      :index="index"
      :busy="busy"
      :error="error"
      @submit="save"
      @dismiss="error = ''"
    />
  </div>
</template>
