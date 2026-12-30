<script setup lang="ts">
import { Layers3, LogOut, RefreshCw, Plus, ChevronRight, Sparkles } from 'lucide-vue-next'
import ActionDialog from './ActionDialog.vue'
import RecordTable from './RecordTable.vue'
import CustomerPanel from '../features/crm/CustomerPanel.vue'
import MovementPanel from '../features/manufacturing/MovementPanel.vue'
import DirectoryPanel from '../features/identity/DirectoryPanel.vue'
import LoginForm from '../features/identity/LoginForm.vue'
import FinancePanel from '../features/finance/FinancePanel.vue'
import MaterialPanel from '../features/manufacturing/MaterialPanel.vue'
import FulfillmentChart from '../features/reporting/FulfillmentChart.vue'
import AuditPanel from '../features/operations/AuditPanel.vue'
import { roles } from '../shared/domain'
import { metrics } from '../shared/metrics'
import { number } from '../shared/records'
import { actions, groups } from './catalog'
import { version } from '../../package.json'
import { useWorkbench } from './useWorkbench'

const {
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
  refresh,
  login,
  logout,
  open,
  save,
} = useWorkbench()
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
      <div class="foot">LEEN SUITE　/　{{ version }}</div>
    </aside>
    <main>
      <header>
        工作台
        <ChevronRight />
        {{ area.label }}
        <div class="spacer"></div>
        <button class="icon" title="刷新数据" aria-label="刷新数据" :disabled="busy" @click="refresh">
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
          <CustomerPanel
            v-if="key === 'crm' && user.ledgers.includes('customers')"
            :api="api"
            :refresh-on="data"
          />
          <MovementPanel
            v-if="key === 'wms' && user.ledgers.includes('movements')"
            :api="api"
            :refresh-on="data"
            @trace="open('trace', index.find($event))"
          />
          <MaterialPanel
            v-if="key === 'mrp' || (['aps', 'wms', 'erp'].includes(key) && data.materials.length)"
            :key="key"
            :materials="data.materials"
            :planning="key === 'mrp'"
            @plan="switchTo('mrp')"
            @filter="table?.filter($event)"
          />
          <FulfillmentChart v-if="key === 'bi'" :values="data.metrics" />
          <RecordTable
            ref="table"
            :key="key"
            :user="user"
            :area="area"
            :rows="rows"
            :index="index"
            @open="open"
          />
          <AuditPanel v-if="key === 'bip'" :events="data.audit" :actions="actions" />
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
