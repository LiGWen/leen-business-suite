import { ClipboardList, Truck } from 'lucide-vue-next'
import type { Feature } from '../../shared/feature'

export const fulfillment: Feature = {
  modules: [
    {
      key: 'oms',
      label: '订单管理',
      icon: ClipboardList,
      show: ['order'],
      cards: ['ordered', 'shortfall', 'signed'],
      hint: '对照订购、出库与签收数量。全部签收后由销售结单，再到资源与结算登记回款。',
      empty: '请先在客户关系中成交订单。',
    },
    {
      key: 'tms',
      label: '运输管理',
      icon: Truck,
      show: ['shipment', 'freight'],
      cards: ['shipped', 'inTransit', 'signed'],
      hint: '按仓库发货单派车，登记承运商和运单号，收到回执后确认签收。',
      empty: '仓储管理发货后才能派车。',
    },
  ],
  actions: {
    dispatch: {
      name: '派车',
      area: 'tms',
      kind: 'shipment',
      status: '已发货',
      fields: { title: '承运商', detail: '运单编号' },
    },
    sign: {
      name: '确认签收',
      area: 'tms',
      kind: 'freight',
      status: '运输中',
      fields: { detail: '签收回执编号' },
    },
    closeOrder: {
      visible: (row, index) => index.progress.get(row.id)?.signed === row.qty,
      name: '确认结单',
      area: 'oms',
      kind: 'order',
      status: '已排产',
      help: '须全部签收。请先与经理核对加工费，结单后不能补登加工费，可登记收款。',
    },
  },
}
