import { computed, onMounted, onUnmounted, ref } from 'vue'
import type ActionDialog from './ActionDialog.vue'
import type DirectoryPanel from '../features/identity/DirectoryPanel.vue'
import type RecordTable from './RecordTable.vue'
import { ApiError, createApi } from '../shared/api'
import type { FormValues } from '../shared/feature'
import { kinds, type User, type Row, type Snapshot } from '../shared/domain'
import { actions, home, modules, groups } from './catalog'
import { indexRecords } from '../shared/records'

/** 会话、表格、弹窗使用同一份快照；退出时清空当前工作台数据。 */
export function useWorkbench() {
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
  const preferences = ref<import('../shared/domain').Preferences>()
  const visibleModules = computed(() => {
    let group = ''
    return modules
      .map((m, i) => {
        group = groups[m.key] ?? group
        const override = user.value?.navigation.find((n) => n.moduleKey === m.key)
        return {
          ...m,
          label: override?.label ?? m.label,
          category: override?.category ?? group,
          path: override?.routePath ?? '/' + m.key,
          order: override?.positionNo ?? (i + 1) * 10,
        }
      })
      .filter((m) => user.value?.modules.includes(m.key))
      .sort((a, b) => a.order - b.order)
  })
  const area = computed(
    () => visibleModules.value.find((m) => m.key === key.value) ?? visibleModules.value[0],
  )
  const allowed = (name: string) => user.value?.actions.includes(name) ?? false

  // 供应、库存和排程共用同一份快照；各模块只挑选当前环节需要处理的单据。
  const rows = computed(() =>
    data.value.records.filter(
      (row) => area.value.show.includes(row.kind) && (area.value.accepts?.(row) ?? true),
    ),
  )
  function switchTo(module: string) {
    const target = visibleModules.value.find((m) => m.key === module)
    if (!target) return
    key.value = module
    if (location.hash !== '#' + target.path) history.replaceState(null, '', '#' + target.path)
    notice.value = error.value = answer.value = ''
  }
  function followRoute() {
    const target = visibleModules.value.find((m) => '#' + m.path === location.hash)
    if (target) switchTo(target.key)
  }
  onUnmounted(() => window.removeEventListener('hashchange', followRoute))
  function clear() {
    user.value = undefined
    preferences.value = undefined
    data.value = initial()
    history.replaceState(null, '', location.pathname + location.search)
    key.value = 'crm'
    notice.value = error.value = answer.value = ''
  }
  const api = createApi(
    (failure) => {
      clear()
      // 子面板会随会话一同卸载，登录页也要能显示失效原因和请求编号。
      error.value = failure.message
    },
    () => user.value?.username,
  )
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
    const target =
      visibleModules.value.find((m) => '#' + m.path === location.hash) ??
      visibleModules.value.find((m) => m.key === (home[account.role] ?? 'crm')) ??
      visibleModules.value[0]
    if (!target) return
    switchTo(target.key)
    preferences.value = await api('preferences')
    data.value = await api<Snapshot>('state')
  }
  async function refreshSettings() {
    user.value = await api<User>('me')
    preferences.value = await api('preferences')
    switchTo(key.value)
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
    await run(async () => {
      const account = await api<User>('me').catch((e) => {
        // 首次打开没有会话是正常情况，不能吞掉登录后加载数据时的异常。
        if (!(e instanceof ApiError && e.status === 401)) throw e
        error.value = ''
      })
      if (account) await enter(account)
    })
    window.addEventListener('hashchange', followRoute)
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

  return {
    user,
    ready,
    busy,
    error,
    notice,
    answer,
    key,
    dialog,
    directory,
    table,
    data,
    index,
    visibleModules,
    area,
    allowed,
    rows,
    switchTo,
    api,
    preferences,
    refreshSettings,
    refresh: () =>
      run(async () => {
        await load()
        await refreshSettings()
      }),
    login,
    logout,
    open,
    save,
  }
}
