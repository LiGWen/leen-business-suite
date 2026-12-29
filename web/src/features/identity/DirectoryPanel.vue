<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import type { RequestApi } from '../../shared/api'
import { roles } from '../../shared/domain'
import { time } from '../../shared/records'
import OperationPanel from './OperationPanel.vue'

type Department = { id: number; name: string }
type Member = { username: string; departmentId: number; role: string; enabled: boolean }
type Directory = {
  departments: Department[]
  users: Member[]
  logins: { username: string; event: string; at: string }[]
}
const props = defineProps<{ api: RequestApi }>()
const directory = ref<Directory>({ departments: [], users: [], logins: [] })
const assignments = Object.entries(roles).filter(([key]) => key !== 'admin')
const department = ref('')
const create = ref(false)
const draft = ref<Member>()
const password = ref('')
const busy = ref(false)
const error = ref('')
const notice = ref('')
const departments = computed(() => new Map(directory.value.departments.map((d) => [d.id, d.name])))

function closeEditor() {
  password.value = ''
  draft.value = undefined
  error.value = ''
}
function edit(user?: Member) {
  closeEditor()
  notice.value = ''
  create.value = !user
  // 在副本上编辑，取消或提交失败不会改变已保存的岗位。
  draft.value = user
    ? { ...user }
    : { username: '', departmentId: directory.value.departments[0].id, role: 'viewer', enabled: true }
}
async function refresh() {
  directory.value = await props.api<Directory>('admin/directory')
}
async function run(task: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  notice.value = error.value = ''
  try {
    await task()
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}
function addDepartment() {
  run(async () => {
    await props.api('admin/departments', { name: department.value })
    department.value = ''
    notice.value = '部门已创建'
    await refresh()
  })
}
function save() {
  const member = draft.value
  if (!member) return
  run(async () => {
    const { username, role, departmentId, enabled } = member
    if (create.value) {
      const request = props.api('admin/users', { username, role, departmentId, password: password.value })
      password.value = ''
      await request
    } else {
      await props.api(`admin/users/${encodeURIComponent(username)}`, { role, departmentId, enabled }, 'PUT')
    }
    closeEditor()
    notice.value = `账号 ${username} 已保存`
    await refresh()
  })
}
onMounted(() => run(refresh))
defineExpose({ reload: () => run(refresh) })
</script>
<template>
  <div class="directory">
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="notice" class="note" role="status">{{ notice }}</p>
    <section class="panel info">
      <h2>
        部门
        <small>{{ directory.departments.length }}</small>
      </h2>
      <form @submit.prevent="addDepartment" class="controls">
        <input
          required
          name="department"
          v-model.trim="department"
          placeholder="部门名称"
          aria-label="部门名称"
          maxlength="80"
        />
        <button data-add-department type="submit" :disabled="busy || !department">新增部门</button>
      </form>
      <p>
        <span class="badge" v-for="item in directory.departments" :key="item.id">{{ item.name }}</span>
      </p>
      <p>部门只标记组织归属；人事档案与登录账号分别管理。</p>
    </section>
    <section class="panel">
      <div class="toolbar">
        <h2>
          个人账号
          <small>{{ directory.users.length }}</small>
        </h2>
        <div class="spacer"></div>
        <button
          class="primary"
          data-new-user
          :disabled="busy || !directory.departments.length"
          @click="edit()"
        >
          新增账号
        </button>
      </div>
      <form v-if="draft" class="editor" @submit.prevent="save">
        <label>
          账号
          <input
            name="member"
            required
            v-model.trim="draft.username"
            pattern="[a-z][a-z0-9_.\-]{2,31}"
            :disabled="!create"
            maxlength="32"
            autocomplete="off"
          />
        </label>
        <label v-if="create">
          初始密码
          <input
            type="password"
            name="initial"
            required
            v-model="password"
            minlength="12"
            autocomplete="new-password"
          />
        </label>
        <label>
          部门
          <select name="departmentId" v-model.number="draft.departmentId">
            <option v-for="d in directory.departments" :value="d.id" :key="d.id">{{ d.name }}</option>
          </select>
        </label>
        <label>
          岗位
          <select name="role" v-model="draft.role">
            <option v-for="[key, label] in assignments" :key="key" :value="key">{{ label }}</option>
          </select>
        </label>
        <label v-if="!create">
          状态
          <select name="enabled" v-model="draft.enabled">
            <option :value="true">启用</option>
            <option :value="false">停用</option>
          </select>
        </label>
        <p>
          {{
            create
              ? '账号以小写字母开头，共 3–32 位。密码至少 12 个字符，最多 72 个 UTF-8 字节。'
              : '保存后账号需重新登录，历史经办人不变。'
          }}
        </p>
        <div class="controls">
          <button type="button" :disabled="busy" @click="closeEditor">取消</button>
          <button data-save-user type="submit" class="primary" :disabled="busy">保存账号</button>
        </div>
      </form>
      <div class="scroll" v-if="directory.users.length">
        <table>
          <thead>
            <tr>
              <th>账号</th>
              <th>部门</th>
              <th>岗位</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="member in directory.users" :key="member.username">
              <td>{{ member.username }}</td>
              <td>{{ departments.get(member.departmentId) }}</td>
              <td>{{ roles[member.role] }}</td>
              <td>{{ member.enabled ? '启用' : '停用' }}</td>
              <td>
                <button class="link" :data-edit-user="member.username" :disabled="busy" @click="edit(member)">
                  编辑
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p class="info">8 个内置岗位账号通过部署配置管理，不在此列表。新增个人账号请先建立部门。</p>
    </section>
    <OperationPanel :api="api" :refresh-on="directory" />
    <section class="panel">
      <div class="toolbar">
        <h2>
          登录与管理日志
          <small>最近 100 条</small>
        </h2>
      </div>
      <div class="scroll">
        <table>
          <thead>
            <tr>
              <th>账号</th>
              <th>事件</th>
              <th>时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(event, i) in directory.logins" :key="i">
              <td>{{ event.username }}</td>
              <td>{{ event.event }}</td>
              <td>{{ time(event.at) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>
<style scoped>
.directory {
  margin-top: 24px;
}
.directory > p {
  margin-bottom: 16px;
}
.info .controls {
  justify-content: flex-start;
  margin-top: 12px;
}
.badge {
  display: inline-block;
  margin: 3px 6px 0 0;
  overflow-wrap: anywhere;
}
.editor {
  display: flex;
  align-items: end;
  flex-wrap: wrap;
  gap: 12px;
  padding: 0 22px 22px;
  background: #f7f9fc;
}
.editor label {
  flex: 1;
  min-width: min(180px, 100%);
}
.editor p {
  flex-basis: 100%;
  font-size: 13px;
}
</style>
