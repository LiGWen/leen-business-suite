<script setup lang="ts">
import { computed, ref } from 'vue'
import { ChevronRight } from 'lucide-vue-next'
import type { Snapshot } from '../../shared/domain'
import { number } from '../../shared/records'

const props = defineProps<{ materials: Snapshot['materials']; planning: boolean }>()
const emit = defineEmits<{ plan: []; filter: [code: string] }>()
const onlyShort = ref(false)
// 缺口由后端按库存和预留计算；切换视图只筛选，不重算需求。
const balances = computed(() =>
  props.planning && onlyShort.value ? props.materials.filter((item) => item.shortage > 0) : props.materials,
)
</script>
<template>
  <section class="panel materials">
    <div class="row">
      <h2>
        物料可用量
        <small>按编码汇总 · 件</small>
      </h2>
      <button v-if="!planning" class="link" @click="emit('plan')">
        查看需求与采购
        <ChevronRight />
      </button>
      <button
        v-else-if="materials.length"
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
              <button v-if="planning" class="link" @click="emit('filter', item.code)">{{ item.code }}</button>
              <b v-else>{{ item.code }}</b>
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
    <p v-else>{{ materials.length ? '当前清单没有缺料。' : '请先在产品版本草稿添加用料并发布。' }}</p>
    <p>仅统计有结构化清单的待排订单。可用 = 在库 − 已预留，未收料的采购不抵扣缺口。</p>
  </section>
</template>
