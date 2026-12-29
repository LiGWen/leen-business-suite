<script setup lang="ts">
import { ref } from 'vue'
import type { Finance } from '../../shared/domain'

defineProps<{ books: Finance }>()
const emit = defineEmits<{ trace: [id: number] }>()
const tabs = ['订单成本', '业务分录', '科目发生额']
const selected = ref(0)
const money = (amount: number) =>
  amount.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
</script>
<template>
  <section class="stats finance-stats">
    <article
      v-for="(value, title) in {
        销售应收: books.receivable,
        采购应付: books.payable,
        收付净额: books.cashChange,
        原料库存金额: books.rawValue,
      }"
      :key="title"
    >
      <span>{{ title }} · 元</span>
      <strong>{{ money(value) }}</strong>
    </article>
  </section>
  <section class="panel materials">
    <div class="row">
      <h2>
        经营核算
        <small>累计 · 人民币元</small>
      </h2>
      <div class="controls">
        <button
          v-for="(tab, i) in tabs"
          :key="tab"
          :aria-pressed="i === selected"
          :class="{ primary: i === selected }"
          @click="selected = i"
        >
          {{ tab }}
        </button>
      </div>
    </div>
    <div class="scroll">
      <table v-if="selected === 0">
        <thead>
          <tr>
            <th>销售订单</th>
            <th>合同额</th>
            <th>领料</th>
            <th>加工费</th>
            <th>已录成本</th>
            <th>估算毛利</th>
            <th>已回款</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="o in books.orders" :key="o.id">
            <td>
              <button class="link" @click="emit('trace', o.id)">订单 #{{ o.id }}</button>
            </td>
            <td>{{ money(o.contract) }}</td>
            <td>{{ money(o.material) }}</td>
            <td>{{ money(o.processing) }}</td>
            <td>{{ money(o.total) }}</td>
            <td :class="o.gross === null ? '' : o.gross < 0 ? 'short' : 'ok'">
              {{ o.gross === null ? '—' : money(o.gross) }}
            </td>
            <td>{{ money(o.collected) }}</td>
          </tr>
        </tbody>
      </table>
      <table v-else-if="selected === 1">
        <thead>
          <tr>
            <th>来源</th>
            <th>摘要</th>
            <th>借方</th>
            <th>贷方</th>
            <th>金额</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="e in books.entries" :key="`${e.source}-${e.memo}`">
            <td>
              <button class="link" @click="emit('trace', e.source)">单据 #{{ e.source }}</button>
            </td>
            <td>{{ e.memo }}</td>
            <td>{{ e.debit }}</td>
            <td>{{ e.credit }}</td>
            <td>{{ money(e.amount) }}</td>
          </tr>
        </tbody>
      </table>
      <table v-else>
        <thead>
          <tr>
            <th>科目</th>
            <th>借方累计</th>
            <th>贷方累计</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="a in books.accounts" :key="a.name">
            <td>{{ a.name }}</td>
            <td>{{ money(a.debit) }}</td>
            <td>{{ money(a.credit) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="selected === 0">
      仅已结单且已录成本的订单显示估算毛利。未录费用不计入，回款不改变毛利。点击编号追溯原单。
    </p>
    <p v-else>从到货、收料、领料、加工费、结单和收付款记录推导，仅供管理核对，不是法定总账。</p>
  </section>
</template>
<style scoped>
.finance-stats {
  flex-wrap: wrap;
}
.finance-stats article {
  min-width: min(190px, 100%);
}
.finance-stats strong {
  font-size: 24px;
  overflow-wrap: anywhere;
}
</style>
