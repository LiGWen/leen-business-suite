<script setup lang="ts">
import { ref } from 'vue'
import type { RequestApi } from '../../shared/api'
import type { Action, Module } from '../../shared/feature'
import AccessPanel from './AccessPanel.vue'
import PeoplePanel from './PeoplePanel.vue'
import SettingsPanel from './SettingsPanel.vue'
const props = defineProps<{
  api: RequestApi
  modules: Module[]
  actions: Record<string, Action>
  refresh: () => Promise<void>
}>()
const tabs = {
  directory: '部门与账号',
  people: '人员与岗位',
  roles: '角色与按钮',
  assign: '用户授权',
  menus: '菜单与路由',
  history: '权限审计',
  settings: '字典与参数',
}
const tab = ref<keyof typeof tabs>('directory')
</script>
<template>
  <div class="admin-tabs" role="group" aria-label="管理功能">
    <button
      v-for="(name, code) in tabs"
      :key="code"
      :data-admin="code"
      :aria-pressed="tab === code"
      :class="{ primary: tab === code }"
      @click="tab = code"
    >
      {{ name }}
    </button>
  </div>
  <slot v-if="tab === 'directory'" />
  <div v-else class="admin-content panel" :key="tab">
    <PeoplePanel v-if="tab === 'people'" :api="api" />
    <SettingsPanel v-else-if="tab === 'settings'" :api="api" :refresh="refresh" />
    <AccessPanel v-else v-bind="props" :tab="tab" />
  </div>
</template>
<style>
.admin-tabs,
.admin-content .line {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
  margin: 0 0 16px;
}
.admin-content {
  padding: 20px;
  overflow: auto;
}
.admin-content h2 {
  margin: 0 0 15px;
}
.admin-content .line {
  align-items: flex-end;
}
.admin-content label {
  display: grid;
  gap: 6px;
  font-size: 13px;
  color: #39556c;
}
.admin-content label.check {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin: 6px 12px 6px 0;
  cursor: pointer;
}
.admin-content .check input {
  width: 16px;
  height: 16px;
  accent-color: #087c74;
  margin: 0;
}
.admin-content .block {
  padding: 15px 0;
  border-top: 1px solid #dce6ed;
}
.admin-content .tip {
  font-size: 13px;
  line-height: 1.7;
  color: #547082;
  margin: 6px 0 14px;
}
.admin-content .wide {
  flex: 1;
  min-width: 180px;
}
.admin-content select,
.admin-content input {
  max-width: 100%;
}
.admin-content .history {
  font-size: 13px;
  line-height: 1.8;
  overflow-wrap: anywhere;
}
.admin-content .history time {
  color: #567187;
}
</style>
