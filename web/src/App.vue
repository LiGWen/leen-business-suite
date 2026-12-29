<script setup lang="ts">
import FinancePanel from './FinancePanel.vue'
import { computed, ref, onMounted, nextTick } from 'vue'
import {
  Layers3,
  ArrowRight,
  LogOut,
  RefreshCw,
  Plus,
  Search,
  X,
  FileStack,
  ChevronRight,
  Sparkles,
} from 'lucide-vue-next'
import {
  roles,
  kinds,
  modules,
  groups,
  metrics,
  cards,
  actions,
  empty,
  type User,
  type Row,
  type Snapshot,
  type Field,
} from './domain'
const user = ref<User>(),
  username = ref('admin'),
  password = ref(''),
  busy = ref(false),
  error = ref(''),
  notice = ref(''),
  ready = ref(false)
const initial = (): Snapshot => ({ finance: null, records: [], metrics: {}, audit: [], materials: [] })
const data = ref<Snapshot>(initial()),
  key = ref('crm'),
  search = ref(''),
  status = ref(''),
  answer = ref(''),
  page = ref(1)
const onlyShort = ref(false)
const balances = computed(() =>
  key.value === 'mrp' && onlyShort.value
    ? data.value.materials.filter((m) => m.shortage > 0)
    : data.value.materials,
)
const visibleModules = computed(() => modules.filter((m) => m.key !== 'fin' || data.value.finance))
const children = computed(() => data.value.records.filter((r) => r.kind === 'product' && r.status === '已发布' && r.title !== current.value?.title))
const area = computed(() => modules.find((m) => m.key === key.value)!)
const rows = computed(() =>
  data.value.records.filter((r) => {
    if (key.value === 'wms' && r.kind === 'work') return r.status === '待领料'
    if (key.value === 'mrp' && r.kind === 'component') return r.status === '已启用'
    return area.value.show.includes(r.kind)
  }),
)
const filtered = computed(() =>
  rows.value.filter(
    (r) =>
      (!status.value || r.status === status.value) &&
      `${r.id} ${r.title} ${r.detail} ${kinds[r.kind]}`
        .toLowerCase()
        .includes(search.value.trim().toLowerCase()),
  ),
)
const view = computed(() => filtered.value.slice((page.value - 1) * 12, page.value * 12))
const modal = ref<HTMLDialogElement>(),
  active = ref(''),
  current = ref<Row>(),
  form = ref<Partial<Record<Field, string | number>>>({})
const config = computed(() => actions[active.value])
const time = (iso: string) => new Date(iso).toLocaleString('zh-CN', { hour12: false })
const number = (n: number) => n.toLocaleString('zh-CN')
const find = (id: number | null) => data.value.records.find((r) => r.id === id)
function remaining(r: Row) {
  const child = r.kind === 'work' ? 'batch' : 'shipment'
  return (
    r.qty -
    data.value.records.filter((x) => x.parentId === r.id && x.kind === child).reduce((a, x) => a + x.qty, 0)
  )
}
const progress = computed(() => {
  const index = new Map(data.value.records.map((r) => [r.id, r]))
  const totals = new Map<number, { shipped: number; signed: number }>()
  for (const row of index.values()) {
    if (row.kind !== 'shipment' && !(row.kind === 'freight' && row.status === '已签收')) continue
    let parent: Row | undefined = row
    while (parent?.parentId && parent.kind !== 'order') parent = index.get(parent.parentId)
    if (parent?.kind !== 'order') continue
    const current = totals.get(parent.id) ?? { shipped: 0, signed: 0 }
    current[row.kind === 'shipment' ? 'shipped' : 'signed'] += row.qty
    totals.set(parent.id, current)
  }
  return totals
})
function due(row: Row) {
  const paid = data.value.records
    .filter((r) => r.parentId === row.id && ['payment', 'receipt'].includes(r.kind))
    .reduce((sum, r) => sum + Math.round(r.amount * 100), 0)
  return (Math.round(row.amount * 100) - paid) / 100
}
function quantity(r: Row) {
  if (r.kind === 'assembly') return number(r.qty) + ' 套/成品'
  if (r.kind === 'component') return number(r.qty) + ' 件/成品'
  if (r.kind === 'product') return 'V' + r.qty
  if (r.kind === 'device') return '上限 ' + number(r.qty)
  if (r.kind === 'line') return number(r.qty) + ' 件/天'
  if (r.kind === 'reading') return '读数 ' + number(r.qty)
  return r.qty ? number(r.qty) : r.amount ? '' : '—'
}
const allowed = (name: string) =>
  user.value?.role === 'admin' ||
  actions[name].role === user.value?.role ||
  actions[name].role === 'all' ||
  (actions[name].role === 'staff' && user.value?.role !== 'viewer')
function rowActions(r: Row) {
  return Object.keys(actions).filter((name) => {
    const a = actions[name]
    return (
      a.area === key.value &&
      a.status === r.status &&
      (!a.kind || a.kind === r.kind) &&
      allowed(name) &&
      !(r.status === '待初审' && user.value?.role !== 'manager') &&
      !(['collect', 'pay'].includes(name) && due(r) <= 0) &&
      !(name === 'processing' && (find(r.parentId)?.status !== '已排产' || data.value.records.some((v) => v.parentId === r.id && v.kind === 'processing'))) &&
      !(name === 'closeOrder' && progress.value.get(r.id)?.signed !== r.qty) &&
      !(a.area === 'bip' && user.value?.username === r.owner)
    )
  })
}
function clear() {
  data.value = initial()
  user.value = undefined
  answer.value = ''
  notice.value = ''
  modal.value?.close()
}
async function api<T>(route: string, body?: unknown): Promise<T> {
  const r = await fetch(
    '/api/' + route,
    body === undefined
      ? {}
      : {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', 'X-Leen': '1' },
          body: JSON.stringify(body),
        },
  )
  if (r.status === 401) clear()
  const json = await r.json().catch(() => ({}))
  if (!r.ok) throw Error(json.message || (r.status === 401 ? '请重新登录' : '请求失败，请刷新后重试'))
  return json
}
async function run(fn: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    await fn()
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}
async function load() {
  data.value = await api<Snapshot>('state')
  page.value = 1
}
function filterMaterial(code: string) {
  search.value = code
  status.value = ''
  page.value = 1
}
function switchTo(k: string) {
  onlyShort.value = false
  key.value = k
  search.value = ''
  status.value = ''
  page.value = 1
  notice.value = ''
  error.value = ''
  answer.value = ''
}
function login() {
  run(async () => {
    user.value = await api<User>('login', { username: username.value, password: password.value })
    password.value = ''
    switchTo(
      (
        {
          factory: 'mes',
          warehouse: 'wms',
          quality: 'qms',
          manager: 'bip',
          office: 'srm',
          viewer: 'bi',
        } as Record<string, string>
      )[user.value.role] || 'crm',
    )
    await load()
  })
}
function logout() {
  run(async () => {
    await api('logout', {})
    clear()
  })
}
onMounted(async () => {
  await run(async () => {
    user.value = await api<User>('me')
    await load()
  })
  if (!user.value && error.value === '请重新登录') error.value = ''
  ready.value = true
})
async function open(name: string, r?: Row) {
  active.value = name
  current.value = r
  form.value = {}
  if (name === 'buyMaterial' && r) {
    const shortage = data.value.materials.find((m) => m.code === r.title)?.shortage
    if (shortage) form.value.qty = shortage
  }
  error.value = ''
  notice.value = ''
  await nextTick()
  modal.value?.showModal()
}
function close() {
  modal.value?.close()
  error.value = ''
}
function save() {
  run(async () => {
    if (['ask', 'support'].includes(active.value)) {
      const result = await api<{ answer: string; mode: string }>(active.value, form.value)
      const local = active.value === 'support' ? '本地检索' : '本地统计'
      answer.value = (result.mode === 'local' ? local : 'Spring AI') + ' · ' + result.answer
      close()
      return
    }
    const row = await api<Row>('actions', { action: active.value, id: current.value?.id, ...form.value })
    close()
    search.value = ''
    status.value = ''
    answer.value = ''
    notice.value = `${config.value.name}成功 · ${kinds[row.kind]} #${row.id} ${row.status}`
    await load()
  })
}
const lineage = computed(() => {
  let r = current.value
  const out: Row[] = []
  while (r && out.length < 12) {
    out.unshift(r)
    r = find(r.parentId)
  }
  return out
})
const pipeline = ['ordered', 'produced', 'passed', 'shipped', 'signed']
</script>
<template>
  <div v-if="!ready" class="loading">正在连接工作台…</div>
  <div v-else-if="!user" class="login">
    <section>
      <div class="brand"><Layers3 /> Leen 智造</div>
      <small>OPERATIONS SUITE</small>
      <h1>从第一笔订单，<br />到最后一次交付。</h1>
      <p>客户 · 生产 · 质量 · 仓储 · 经营分析</p>
    </section>
    <form @submit.prevent="login">
      <h2>登录工作台</h2>
      <p>使用部署时设置的岗位账号和密码。</p>
      <label
        >账号<input
          name="username"
          autocomplete="username"
          required
          v-model.trim="username"
          list="accounts"
        /><datalist id="accounts">
          <option v-for="(label, id) in roles" :key="id" :value="id">{{ label }}</option>
        </datalist></label
      >
      <label
        >密码<input
          name="password"
          type="password"
          autocomplete="current-password"
          required
          v-model="password"
      /></label>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <button class="primary" type="submit" :disabled="busy">进入工作台 <ArrowRight /></button>
    </form>
  </div>
  <div v-else class="shell">
    <aside>
      <div class="brand"><Layers3 /> Leen 智造</div>
      <nav aria-label="业务模块">
        <template v-for="m in visibleModules" :key="m.key">
          <small v-if="groups[m.key]">{{ groups[m.key] }}</small>
          <button
            :data-module="m.key"
            :aria-current="m.key === key ? 'page' : undefined"
            @click="switchTo(m.key)"
          >
            <component :is="m.icon" />{{ m.label }}<b>{{ m.key.toUpperCase() }}</b>
          </button></template
        >
      </nav>
      <div class="foot">LEEN SUITE　/　0.4</div>
    </aside>
    <main>
      <header>
        工作台 <ChevronRight /> {{ area.label }}
        <div class="spacer"></div>
        <button class="icon" title="刷新数据" aria-label="刷新数据" :disabled="busy" @click="run(load)">
          <RefreshCw /></button
        ><strong>{{ roles[user.role] }} · {{ user.username }}</strong
        ><button class="icon" aria-label="退出登录" title="退出登录" @click="logout"><LogOut /></button>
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
              <Sparkles v-if="['bi', 'ai'].includes(key)" /><Plus v-else />{{ actions[area.create].name }}
            </button>
          </div>
        </div>
        <p v-if="error && !modal?.open" role="alert" class="error">{{ error }}</p>
        <p v-if="notice" role="status" class="note">{{ notice }}</p>
        <p v-if="answer" class="note" role="status">{{ answer }}</p>
        <FinancePanel v-if="key === 'fin' && data.finance" :books="data.finance" @trace="open('trace', find($event))" />
        <section v-else-if="key !== 'fin'" class="stats">
          <article v-for="k in cards[key]" :key="k">
            <span>{{ metrics[k] }}</span
            ><strong>{{ number(data.metrics[k] ?? 0) }}</strong>
          </article>
          <article v-if="cards[key].length < 3">
            <span>本模块记录</span><strong>{{ rows.length }}</strong>
          </article>
          <article v-if="key === 'hrm'">
            <span>在职员工</span><strong>{{ rows.filter((r) => r.status === '在职').length }}</strong>
          </article>
        </section>
        <section
          v-if="['mrp', 'aps', 'wms', 'erp'].includes(key) && (key === 'mrp' || data.materials.length)"
          class="panel materials"
        >
          <div class="row">
            <h2>物料可用量 <small>按编码汇总 · 件</small></h2>
            <button v-if="key !== 'mrp'" class="link" @click="switchTo('mrp')">
              查看需求与采购 <ChevronRight />
            </button>
            <button
              v-else-if="data.materials.length"
              class="link"
              :aria-pressed="onlyShort"
              @click="onlyShort = !onlyShort"
            >
              {{ onlyShort ? '显示全部' : '只看缺料' }}
            </button>
          </div>
          <div class="scroll" v-if="balances.length">
            <table>
              <thead>
                <tr>
                  <th>物料编码</th>
                  <th>待排需求</th>
                  <th>在库</th>
                  <th>预留</th>
                  <th>可用</th>
                  <th>缺口</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in balances" :key="item.code">
                  <td>
                    <button
                      v-if="key === 'mrp'"
                      class="link"
                      @click="filterMaterial(item.code)"
                    >
                      {{ item.code }}</button
                    ><b v-else>{{ item.code }}</b>
                  </td>
                  <td>{{ number(item.demand) }}</td>
                  <td>{{ number(item.onHand) }}</td>
                  <td>{{ number(item.reserved) }}</td>
                  <td>{{ number(item.available) }}</td>
                  <td :class="item.shortage ? 'short' : 'ok'">
                    {{ item.shortage ? number(item.shortage) : '无缺口' }}
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else>
            {{ data.materials.length ? '当前清单没有缺料。' : '请先在产品版本草稿添加用料并发布。' }}
          </p>
          <p>仅统计有结构化清单的待排订单。可用 = 在库 − 已预留，未收料的采购不抵扣缺口。</p>
        </section>
        <section v-if="key === 'bi'" class="panel chart">
          <h2>订单履约 <small>累计件数</small></h2>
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
        <section class="panel">
          <div class="toolbar">
            <h2>
              {{ key === 'bi' ? '单据追溯' : key === 'bip' ? '审批中心' : '业务记录' }}
              <small>{{ filtered.length }}</small>
            </h2>
            <div class="spacer"></div>
            <div class="search">
              <Search /><input
                aria-label="搜索记录"
                v-model="search"
                @input="page = 1"
                placeholder="搜索编号、名称或说明"
              />
            </div>
            <select aria-label="状态筛选" v-model="status" @change="page = 1">
              <option value="">全部状态</option>
              <option v-for="s in new Set(rows.map((r) => r.status))" :key="s">{{ s }}</option>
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
                <tr v-for="r in view" :key="r.id">
                  <td>
                    <button class="link" @click="open('trace', r)">{{ kinds[r.kind] }} #{{ r.id }}</button
                    ><small v-if="r.parentId">来自 #{{ r.parentId }}</small>
                  </td>
                  <td>
                    <b>{{ r.title }}</b
                    ><span class="detail">{{ r.detail }}</span>
                  </td>
                  <td>
                    {{ quantity(r) }}<small v-if="r.amount">¥ {{ number(r.amount) }}</small>
                    <template v-if="key === 'oms'">
                      <small
                        >已发 {{ progress.get(r.id)?.shipped ?? 0 }} · 签收
                        {{ progress.get(r.id)?.signed ?? 0 }}</small
                      >
                      <progress
                        :max="r.qty"
                        :value="progress.get(r.id)?.signed ?? 0"
                        aria-label="签收进度"
                      ></progress>
                    </template>
                    <small
                      v-if="
                        key === 'erp' &&
                        ((r.status === '已到货' && r.kind === 'purchase') ||
                          (r.status === '已结单' && allowed('collect')))
                      "
                      >未结 ¥ {{ number(due(r)) }}</small
                    >
                    <small v-if="r.status === '生产中' || r.status === '已入库'"
                      >剩余 {{ remaining(r) }}</small
                    >
                  </td>
                  <td>
                    <span
                      class="badge"
                      :class="{
                        warn: /^待|隔离中|跟进中/.test(r.status),
                        dim: /离职|流失|报废|驳回/.test(r.status),
                      }"
                      >{{ r.status }}</span
                    >
                  </td>
                  <td>
                    {{ roles[r.owner] }}<small>{{ time(r.createdAt).split(' ')[0] }}</small>
                  </td>
                  <td>
                    <button
                      v-for="a in rowActions(r)"
                      :key="a"
                      :data-action="a"
                      :data-id="r.id"
                      class="link"
                      @click="open(a, r)"
                    >
                      {{ actions[a].name }}</button
                    ><button v-if="!rowActions(r).length" class="link muted" @click="open('trace', r)">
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
              {{
                search || status ? '请调整筛选条件。' : empty[key] || '使用有权限的岗位账号新增第一条记录。'
              }}
            </p>
          </div>
          <footer v-if="filtered.length > 12">
            <button :disabled="page <= 1" @click="page--">上一页</button>{{ page }} /
            {{ Math.ceil(filtered.length / 12)
            }}<button :disabled="page * 12 >= filtered.length" @click="page++">下一页</button>
          </footer>
        </section>
        <template v-if="key === 'bip'"
          ><section class="panel info">
            <h2>岗位与组织分工</h2>
            <p>
              销售负责商机；生产负责工单与设备；质检和仓储分别放行和发货。行政采购维护人事、采购。双审由经理初审、管理员复核，任何人都不能自审。访客只读。
            </p>
          </section>
          <section class="panel info">
            <h2>操作日志 · 最近 100 条可见记录</h2>
            <p v-for="(ev, i) in data.audit" :key="i">
              {{ time(ev.at) }}　{{ roles[ev.actor] }}　{{ actions[ev.action]?.name }}　#{{ ev.recordId }}
            </p>
          </section></template
        >
      </div>
    </main>
    <dialog ref="modal" aria-labelledby="dialog-title" @cancel="error = ''">
      <div class="row">
        <h2 id="dialog-title">{{ config?.name || '单据追溯' }}</h2>
        <button class="icon" aria-label="关闭" @click="close"><X /></button>
      </div>
      <template v-if="active === 'trace'"
        ><div v-for="r in lineage" :key="r.id" class="trace">
          <strong>{{ kinds[r.kind] }} #{{ r.id }} · {{ r.title }}</strong>
          <p>{{ r.detail }} · {{ r.status }} · {{ quantity(r) }}</p>
          <small>{{ time(r.createdAt) }} · {{ roles[r.owner] }}</small>
        </div></template
      >
      <form v-else-if="config" @submit.prevent="save">
        <p v-if="current">
          #{{ current.id }} {{ current.title }} · {{ current.status }}<br />{{ current.detail }}
          <span v-if="current.qty"> · {{ quantity(current) }}</span>
          <span v-if="current.amount"> · ¥ {{ number(current.amount) }}</span>
          <span v-if="['collect', 'pay'].includes(active)"> · 未结 ¥ {{ number(due(current)) }}</span>
        </p>
        <p v-if="config.help">{{ config.help }}</p>
        <template v-if="active === 'issue' || active === 'publish'">
          <p
            v-for="line in data.records.filter(
              (r) => r.parentId === current?.id && ['allocation', 'component', 'assembly'].includes(r.kind),
            )"
            :key="line.id"
          >
            {{ line.title }} · {{ quantity(line) }}
          </p>
        </template>
        <p v-if="current && ['report', 'ship'].includes(active)">剩余可操作 {{ remaining(current) }} 件</p>
        <label v-for="(text, k) in config.fields" :key="k"
          >{{ text }}
          <select v-if="active === 'assembly' && k === 'title'" name="title" required v-model="form.title">
            <option disabled value="">请选择已发布的子件</option>
            <option v-for="child in children" :key="child.id" :value="String(child.id)">
              #{{ child.id }} · {{ child.title }} · V{{ child.qty }}
            </option>
          </select>
          <input
            v-else-if="k === 'qty' || k === 'amount'"
            type="number"
            :step="k === 'qty' ? 1 : 0.01"
            :min="k === 'amount' ? 0.01 : ['inspect', 'sample'].includes(active) ? 0 : 1"
            :max="
              current && !['component', 'assembly', 'processing', 'buyMaterial'].includes(active)
                ? active === 'inspect'
                  ? current.qty
                  : ['collect', 'pay'].includes(active)
                    ? due(current)
                    : active === 'sample'
                      ? 2147483647
                      : remaining(current)
                : undefined
            "
            required
            :name="k"
            v-model.number="form[k as Field]"
          />
          <input
            v-else
            :name="k"
            :maxlength="k === 'title' ? 120 : active === 'lead' ? 120 : 290"
            :required="!(active === 'inspect' && k === 'detail' && form.qty === current?.qty)"
            v-model.trim="form[k as Field]"
          />
        </label>
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <div class="end">
          <button type="button" @click="close">取消</button
          ><button type="submit" data-submit class="primary" :disabled="busy">
            {{ busy ? '处理中…' : '确认' + config.name }}
          </button>
        </div>
      </form>
    </dialog>
  </div>
</template>
