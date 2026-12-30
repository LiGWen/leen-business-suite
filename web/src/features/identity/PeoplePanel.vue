<script setup lang="ts">
import { computed, ref } from 'vue'
import type { RequestApi } from '../../shared/api'
import { useAdmin } from './useAdmin'

type Unit = { id: number; name: string; version: number; parentId: number | null }
type Person = {
  username: string
  displayName: string | null
  contact: string | null
  positionCode: string | null
  version: number
}
type Post = { code: string; label: string; enabled: boolean }
const props = defineProps<{ api: RequestApi }>()
const units = ref<Unit[]>([]),
  users = ref<Person[]>([]),
  positions = ref<Post[]>([])
const selected = ref<number>(),
  parent = ref<number | null>(null),
  username = ref(''),
  code = ref('')
const person = ref<Person>(),
  position = ref<Post>({ code: '', label: '', enabled: true }),
  password = ref('')
const unit = computed(() => units.value.find((u) => u.id === selected.value))
// 后端禁止循环。按上级构造树形顺序，窄屏下也能辨认层级。
const tree = computed(() => {
  const rows: { unit: Unit; depth: number }[] = []
  function visit(id: number | null, depth: number) {
    for (const u of units.value)
      if (u.parentId === id) {
        rows.push({ unit: u, depth })
        visit(u.id, depth + 1)
      }
  }
  visit(null, 0)
  return rows
})
const { busy, error, notice, run, reload } = useAdmin(async () => {
  const directory = await props.api<{ departments: Unit[] }>('admin/directory')
  const data = await props.api<{ users: Person[]; positions: Post[] }>('admin/profiles')
  units.value = directory.departments
  users.value = data.users
  positions.value = data.positions
  if (!unit.value) selected.value = units.value[0]?.id
  parent.value = unit.value?.parentId ?? null
  if (!username.value) username.value = users.value[0]?.username ?? ''
  choosePerson()
  choosePost()
})
function chooseUnit(row: Unit) {
  selected.value = row.id
  parent.value = row.parentId
}
function choosePerson() {
  password.value = ''
  const u = users.value.find((x) => x.username === username.value)
  person.value = u ? { ...u, contact: u.contact ?? '' } : undefined
}
function choosePost() {
  const p = positions.value.find((x) => x.code === code.value)
  position.value = p ? { ...p } : { code: '', label: '', enabled: true }
}
function move() {
  run(async () => {
    await props.api(
      `admin/departments/${selected.value}/parent`,
      { version: unit.value?.version, parentId: parent.value },
      'PUT',
    )
  }, '部门层级已更新')
}
function savePost() {
  run(async () => {
    await props.api('admin/positions', position.value, 'PUT')
    code.value = position.value.code
  }, '岗位已保存')
}
function savePerson() {
  const u = person.value
  if (!u) return
  const { displayName, contact, positionCode, version } = u
  run(async () => {
    await props.api(
      `admin/users/${u.username}/profile`,
      { displayName, contact, positionCode, version },
      'PUT',
    )
  }, '个人资料已更新')
}
function reset() {
  if (!confirm(`确定重置 ${username.value} 的密码并撤销旧会话？`)) return
  run(async () => {
    const request = props.api(
      `admin/users/${username.value}/password`,
      { password: password.value, version: person.value?.version },
      'PUT',
    )
    password.value = ''
    await request
  }, '密码已重置，旧会话已失效')
}
</script>
<template>
  <div class="line">
    <button @click="reload" :disabled="busy">重新加载</button>
    <span v-if="notice" role="status" class="note">{{ notice }}</span>
    <span v-if="error" role="alert" class="error">{{ error }}</span>
  </div>
  <div class="org">
    <section>
      <h2>部门树</h2>
      <p v-if="!tree.length">请先创建部门。</p>
      <div v-for="row in tree" :key="row.unit.id" :style="{ marginLeft: row.depth * 16 + 'px' }">
        <button
          :class="{ primary: selected === row.unit.id }"
          :data-unit="row.unit.name"
          @click="chooseUnit(row.unit)"
        >
          {{ row.depth ? '└ ' : '' }}{{ row.unit.name }}
        </button>
      </div>
      <form v-if="unit" class="block" @submit.prevent="move">
        <label>
          {{ unit.name }} 的上级部门
          <select v-model="parent" name="parent">
            <option :value="null">根节点</option>
            <option v-for="u in units.filter((x) => x.id !== selected)" :key="u.id" :value="u.id">
              {{ u.name }}
            </option>
          </select>
        </label>
        <button data-move :disabled="busy || parent === unit.parentId">调整上级</button>
      </form>
    </section>
    <div>
      <h2>组织岗位</h2>
      <p class="tip">岗位描述人员职责，业务权限单独分配。停用前须解除所有关联。</p>
      <form class="line" @submit.prevent="savePost">
        <label>
          编辑岗位
          <select v-model="code" @change="choosePost">
            <option value="">＋ 新增岗位</option>
            <option v-for="p in positions" :key="p.code" :value="p.code">{{ p.label }}</option>
          </select>
        </label>
        <label>
          岗位编码
          <input
            name="postCode"
            required
            :disabled="!!code"
            pattern="[a-z][a-z0-9_]{1,31}"
            v-model.trim="position.code"
          />
        </label>
        <label>
          岗位名称
          <input name="postLabel" required maxlength="60" v-model.trim="position.label" />
        </label>
        <label class="check">
          <input type="checkbox" v-model="position.enabled" />
          启用
        </label>
        <button class="primary" data-save-post :disabled="busy">保存岗位</button>
      </form>
      <div class="block">
        <h2>人员资料与密码</h2>
        <p v-if="!person">请先创建个人账号。</p>
        <template v-else>
          <form class="line" @submit.prevent="savePerson">
            <label>
              个人账号
              <select name="profileUser" v-model="username" @change="choosePerson">
                <option v-for="u in users" :key="u.username">{{ u.username }}</option>
              </select>
            </label>
            <label>
              姓名
              <input name="displayName" required maxlength="60" v-model.trim="person.displayName" />
            </label>
            <label>
              工作联系方式
              <input maxlength="100" v-model.trim="person.contact" />
            </label>
            <label>
              岗位
              <select name="personPost" v-model="person.positionCode">
                <option :value="null">未分配</option>
                <option v-for="p in positions.filter((p) => p.enabled)" :key="p.code" :value="p.code">
                  {{ p.label }}
                </option>
              </select>
            </label>
            <button class="primary" data-save-profile :disabled="busy">保存资料</button>
          </form>
          <form class="line block" @submit.prevent="reset">
            <label>
              新密码 · 至少 12 字符
              <input type="password" required autocomplete="new-password" minlength="12" v-model="password" />
            </label>
            <button :disabled="busy">重置密码</button>
          </form>
        </template>
      </div>
    </div>
  </div>
</template>
<style scoped>
.org {
  display: grid;
  grid-template-columns: minmax(200px, 26%) 1fr;
  gap: 28px;
}
.org section {
  overflow: auto;
}
.org section button {
  margin: 5px 0;
}
@media (max-width: 850px) {
  .org {
    grid-template-columns: 1fr;
  }
}
</style>
