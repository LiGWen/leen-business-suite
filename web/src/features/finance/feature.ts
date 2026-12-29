import { Wallet, ReceiptText } from 'lucide-vue-next'
import type { Feature } from '../../shared/feature'

export const finance: Feature = {
  modules: [
    {
      key: 'erp',
      label: '资源与结算',
      icon: Wallet,
      show: ['order', 'purchase', 'receipt', 'payment'],
      cards: ['receipts', 'payments', 'closed'],
      hint: '已结单订单可登记收款，已到货采购可登记付款。余额按原单独立核算，仅作内部台账。',
      empty: '请先成交订单或新建采购单。',
    },
    {
      key: 'fin',
      label: '成本与财务',
      icon: ReceiptText,
      show: ['work', 'processing'],
      cards: [],
      hint: '请在完工后、销售结单前登记工单加工费。原料按领用时移动加权平均计价，收付款请到资源与结算。',
    },
  ],
  actions: {
    collect: {
      visible: (row, index) => index.due(row) > 0,
      max: (row, index) => index.due(row),
      name: '登记收款',
      area: 'erp',
      kind: 'order',
      status: '已结单',
      fields: { amount: '本次收款（元）', detail: '回款凭据编号' },
    },
    pay: {
      visible: (row, index) => index.due(row) > 0,
      max: (row, index) => index.due(row),
      name: '登记付款',
      area: 'erp',
      kind: 'purchase',
      status: '已到货',
      fields: { amount: '本次付款（元）', detail: '付款凭据编号' },
    },
    processing: {
      visible: (row, index) => index.find(row.parentId)?.status === '已排产' && !index.processed.has(row.id),
      name: '登记加工费',
      area: 'fin',
      kind: 'work',
      status: '已完工',
      fields: { amount: '本工单加工费合计（元）', detail: '费用依据' },
      help: '每张工单仅可登记一次，提交后不能修改。按已发生未支付的加工费核算，不计入采购应付。',
    },
  },
}
