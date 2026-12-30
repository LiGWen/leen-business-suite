<script setup lang="ts">
import { metrics } from '../../shared/metrics'

defineProps<{ values: Record<string, number>; restricted?: boolean }>()
const pipeline = ['ordered', 'produced', 'passed', 'shipped', 'signed']
</script>
<template>
  <section class="panel chart">
    <h2>
      订单履约
      <small>授权范围内的累计件数</small>
    </h2>
    <div v-for="k in pipeline" :key="k">
      <span>{{ metrics[k] }}</span>
      <div class="track">
        <div
          :style="{
            width: `${(100 * values[k]) / Math.max(1, values.ordered, values.produced)}%`,
          }"
        ></div>
      </div>
      <b>{{ values[k] }}</b>
    </div>
    <p v-if="!restricted">
      未发货 {{ values.ordered - values.shipped }} 件 · 待检
      {{ values.produced - values.passed - values.rejected }} 件 · 不合格 {{ values.rejected }} 件
    </p>
  </section>
</template>
