<script setup lang="ts">
import { operatorName, type Snapshot } from '../../shared/domain'
import type { Action } from '../../shared/feature'
import { time } from '../../shared/records'

defineProps<{ events: Snapshot['audit']; actions: Record<string, Action> }>()
</script>
<template>
  <section class="panel info">
    <h2>岗位与组织分工</h2>
    <p>
      销售负责商机；生产负责工单与设备；质检和仓储分别放行和发货。行政采购维护人事、采购。双审由经理初审、管理员复核，任何人都不能自审。访客只读。
    </p>
  </section>
  <section class="panel info">
    <h2>操作日志 · 最近 100 条可见记录</h2>
    <p v-for="(ev, i) in events" :key="i">
      {{ time(ev.at) }}　{{ operatorName(ev.actor) }}　{{ actions[ev.action]?.name }}　#{{ ev.recordId }}
    </p>
  </section>
</template>
