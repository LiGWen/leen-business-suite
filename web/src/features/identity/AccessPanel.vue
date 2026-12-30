<script setup lang="ts">
import { computed, ref } from 'vue'
import type { RequestApi } from '../../shared/api'
import type { Navigation } from '../../shared/domain'
import type { Action, Module } from '../../shared/feature'
import { time } from '../../shared/records'
import { useAdmin } from './useAdmin'

type Role = { code: string; label: string; scopeKey: string; enabled: boolean; version: number }
type State = {
  catalog: Record<string, string[]>
  roles: Role[]
  grants: { roleCode: string; permissionKey: string }[]
  users: { username: string; customAccess: boolean; version: number }[]
  bindings: { username: string; roleCode: string }[]
  menus: Navigation[]
  history: {
    actor: string
    targetKey: string
    previousValue: string
    currentValue: string
    changedAt: string
  }[]
}
const props = defineProps<{
  api: RequestApi
  modules: Module[]
  actions: Record<string, Action>
  tab: string
  refresh: () => Promise<void>
}>()
const data = ref<State>(),
  selected = ref(''),
  username = ref(''),
  moduleKey = ref('crm')
const blank = (): Role => ({ code: '', label: '', enabled: true, scopeKey: 'SELF', version: 0 })
const role = ref(blank()),
  permissions = ref<string[]>([]),
  assigned = ref<string[]>([]),
  custom = ref(true),
  menu = ref<Navigation>()
const member = computed(() => data.value?.users.find((a) => a.username === username.value))
const scopes: Record<string, string> = {
  SELF: '仅本人',
  DEPARTMENT: '本部门',
  TREE: '本部门及下级',
  ALL: '全部数据',
}
const pages = computed(() => props.modules.filter((m) => data.value?.catalog[m.key]))
const { busy, error, notice, run, reload } = useAdmin(async () => {
  data.value = await props.api<State>('admin/access')
  if (!member.value) username.value = data.value.users[0]?.username ?? ''
  edit()
  chooseUser()
  chooseMenu()
})
function edit() {
  const saved = data.value?.roles.find((r) => r.code === selected.value)
  role.value = saved ? { ...saved } : blank()
  permissions.value =
    data.value?.grants.filter((g) => g.roleCode === selected.value).map((g) => g.permissionKey) ?? []
}
function chooseUser() {
  assigned.value =
    data.value?.bindings.filter((b) => b.username === username.value).map((b) => b.roleCode) ?? []
  custom.value = member.value?.customAccess ?? false
}
function chooseMenu() {
  const key = moduleKey.value,
    saved = data.value?.menus.find((m) => m.moduleKey === key)
  menu.value = saved
    ? { ...saved }
    : {
        moduleKey: key,
        label: pages.value.find((m) => m.key === key)?.label ?? key,
        category: '业务管理',
        routePath: '/' + key,
        positionNo: 10,
        version: 0,
      }
}
function toggle(key: string, enabled: boolean) {
  if (enabled) permissions.value.push('menu:' + key)
  else permissions.value = permissions.value.filter((k) => !data.value?.catalog[key].includes(k))
}
function clearCustomerButtons() {
  permissions.value = permissions.value.filter((p) => !p.startsWith('button:'))
}
function canGrant(resource: string) {
  if (resource.startsWith('button:') && !permissions.value.includes('ledger:customers')) return false
  return true
}
function title(resource: string) {
  const name = resource.split(':')[1]
  return (
    props.actions[name]?.name ??
    (
      {
        customers: '客户档案',
        movements: '库存流水',
        memoAdd: '新增备注',
        memoEdit: '修改备注',
        memoDelete: '删除备注',
        exportCustomers: '导出客户（当前页）',
      } as Record<string, string>
    )[name] ??
    name
  )
}
function saveRole() {
  run(async () => {
    await props.api('admin/access/roles', { ...role.value, permissions: permissions.value }, 'PUT')
    selected.value = role.value.code
  }, '角色已保存，关联账号须重新登录')
}
function assign() {
  run(async () => {
    await props.api(
      'admin/access/users/' + encodeURIComponent(username.value),
      {
        customAccess: custom.value,
        roles: custom.value ? assigned.value : [],
        version: member.value?.version,
      },
      'PUT',
    )
  }, '用户授权已保存，旧会话已失效')
}
function saveMenu() {
  run(async () => {
    await props.api('admin/access/menus', menu.value, 'PUT')
    await props.refresh()
  }, '菜单已更新')
}
</script>
<template>
  <div class="line">
    <button :disabled="busy" @click="reload">重新加载</button>
    <span v-if="error" class="error" role="alert">{{ error }}</span>
    <span v-if="notice" class="note" role="status">{{ notice }}</span>
  </div>
  <template v-if="data">
    <form v-if="tab === 'roles'" @submit.prevent="saveRole">
      <h2>业务角色与操作权限</h2>
      <div class="line">
        <label>
          编辑角色
          <select v-model="selected" @change="edit">
            <option value="">＋ 新增角色</option>
            <option v-for="r in data.roles" :key="r.code" :value="r.code">{{ r.label }}</option>
          </select>
        </label>
        <label>
          角色编码
          <input
            name="roleCode"
            required
            v-model.trim="role.code"
            :disabled="!!selected"
            pattern="[a-z][a-z0-9_]{1,31}"
            placeholder="sales_team"
          />
        </label>
        <label>
          角色名称
          <input name="roleLabel" required v-model.trim="role.label" maxlength="60" />
        </label>
        <label>
          数据范围
          <select name="scope" v-model="role.scopeKey">
            <option v-for="(text, code) in scopes" :key="code" :value="code">{{ text }}</option>
          </select>
        </label>
        <label class="check">
          <input type="checkbox" v-model="role.enabled" />
          启用
        </label>
        <button class="primary" data-save-role :disabled="busy || !permissions.length">保存角色</button>
      </div>
      <p class="tip">
        先选择菜单，再选择按钮和台账。共享单据按类型合并可见范围；同岗不代表可代办。初审仍需经理岗位，终审和系统管理不开放授权。
      </p>
      <div v-for="m in pages" :key="m.key" class="block">
        <label class="check">
          <input
            type="checkbox"
            :data-grant="'menu:' + m.key"
            :checked="permissions.includes('menu:' + m.key)"
            @change="toggle(m.key, ($event.target as HTMLInputElement).checked)"
          />
          <strong>{{ m.label }}</strong>
        </label>
        <label v-for="code in data.catalog[m.key].slice(1)" :key="code" class="check">
          <input
            type="checkbox"
            v-model="permissions"
            :value="code"
            :data-grant="code"
            :disabled="!permissions.includes('menu:' + m.key) || !canGrant(code)"
            @change="
              code === 'ledger:customers' &&
              !($event.target as HTMLInputElement).checked &&
              clearCustomerButtons()
            "
          />
          {{ title(code) }}
        </label>
      </div>
    </form>
    <form v-else-if="tab === 'assign'" @submit.prevent="assign">
      <h2>用户多角色授权</h2>
      <p v-if="!member">请先在「部门与账号」创建个人账号。</p>
      <template v-else>
        <div class="line">
          <label>
            个人账号
            <select name="roleUser" v-model="username" @change="chooseUser">
              <option v-for="u in data.users" :key="u.username">{{ u.username }}</option>
            </select>
          </label>
          <label>
            授权模式
            <select name="customAccess" v-model="custom">
              <option :value="false">基础岗位</option>
              <option :value="true">自定义角色</option>
            </select>
          </label>
        </div>
        <p class="tip">
          自定义角色替换基础岗位权限。取消全部勾选即撤除业务访问。恢复基础岗位将清除全部自定义绑定。
        </p>
        <div v-if="custom" class="block">
          <label v-for="r in data.roles" :key="r.code" class="check">
            <input type="checkbox" v-model="assigned" :data-role="r.code" :value="r.code" />
            {{ r.label }} · {{ scopes[r.scopeKey] }}{{ r.enabled ? '' : '（已停用）' }}
          </label>
        </div>
        <button class="primary" data-save-assignment :disabled="busy">保存授权</button>
      </template>
    </form>
    <form v-else-if="tab === 'menus' && menu" @submit.prevent="saveMenu">
      <h2>业务菜单与内部路由</h2>
      <p class="tip">
        按序号从小到大显示，同一目录请使用相邻序号。内部路径以 / 开始，只指向注册页面。角色决定是否可见。
      </p>
      <div class="line">
        <label>
          注册页面
          <select v-model="moduleKey" @change="chooseMenu">
            <option v-for="m in pages" :key="m.key" :value="m.key">{{ m.label }}</option>
          </select>
        </label>
        <label>
          上级目录
          <input v-model.trim="menu.category" required maxlength="40" />
        </label>
        <label>
          显示名称
          <input v-model.trim="menu.label" required maxlength="40" />
        </label>
        <label>
          内部路径
          <input v-model.trim="menu.routePath" required maxlength="48" />
        </label>
        <label>
          排序
          <input type="number" min="0" max="9999" v-model.number="menu.positionNo" required />
        </label>
        <button class="primary" :disabled="busy">保存菜单</button>
      </div>
    </form>
    <template v-else-if="tab === 'history'">
      <h2>权限变更 · 最近 100 条</h2>
      <p v-if="!data.history.length">还没有授权记录。</p>
      <div v-for="(row, i) in data.history" :key="i" class="block history">
        <time>{{ time(row.changedAt) }}</time>
        · {{ row.actor }} ·
        <strong>{{ row.targetKey }}</strong>
        <br />
        变更前：{{ row.previousValue }}
        <br />
        变更后：{{ row.currentValue }}
      </div>
    </template>
  </template>
</template>
